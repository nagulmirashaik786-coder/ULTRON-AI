package com.ultron.ai.studio

import android.content.Context
import com.ultron.studio.VisualAsset
import com.ultron.studio.VisualProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Fetches still images from Wikimedia Commons and only accepts CC0/Public Domain files.
 * Broad fallback terms prevent a full natural-language video prompt from becoming a
 * zero-result Commons search. License and author metadata travel with every asset.
 */
class WikimediaCommonsVisualProvider(private val context: Context) : VisualProvider {
    override suspend fun fetch(topic: String): List<VisualAsset> = withContext(Dispatchers.IO) {
        require(topic.isNotBlank()) { "A topic is required to search for visual assets." }

        val searchTerms = buildSearchTerms(topic)
        val outputDir = File(context.filesDir, "studio/visuals")
        check(outputDir.exists() || outputDir.mkdirs()) { "Could not create Studio visuals directory." }

        val assets = mutableListOf<VisualAsset>()
        val seenPages = mutableSetOf<String>()
        for (term in searchTerms) {
            val query = URLEncoder.encode("filetype:bitmap $term", "UTF-8")
            val endpoint = "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
                "&gsrsearch=$query&gsrnamespace=6&gsrlimit=20&prop=imageinfo" +
                "&iiprop=url%7Cextmetadata&iiurlwidth=1080&format=json"
            val response = requestJson(endpoint)
            val pages = response.optJSONObject("query")?.optJSONObject("pages") ?: continue
            val keys = pages.keys()
            while (keys.hasNext() && assets.size < MAX_ASSETS) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val title = page.optString("title")
                if (title.isBlank() || !seenPages.add(title)) continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val metadata = info.optJSONObject("extmetadata") ?: continue
                val license = clean(metadata.optJSONObject("LicenseShortName")?.optString("value").orEmpty())
                val isAllowed = license.contains("CC0", ignoreCase = true) ||
                    license.contains("Public domain", ignoreCase = true)
                if (!isAllowed) continue

                val imageUrl = info.optString("thumburl").ifBlank { info.optString("url") }
                if (!imageUrl.startsWith("https://")) continue
                val artist = clean(metadata.optJSONObject("Artist")?.optString("value").orEmpty())
                    .ifBlank { "No creator attribution listed" }
                val file = runCatching { downloadImage(imageUrl, outputDir) }.getOrNull() ?: continue
                val pageName = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
                assets += VisualAsset(
                    localPath = file.absolutePath,
                    sourcePageUrl = "https://commons.wikimedia.org/wiki/$pageName",
                    licenseName = license,
                    attribution = artist
                )
            }
            if (assets.size >= MAX_ASSETS) break
        }

        if (assets.isEmpty()) {
            throw IllegalStateException(
                "No usable CC0/Public Domain images found. Wikimedia searches tried: ${searchTerms.joinToString()}. " +
                    "Try a shorter subject such as 'road bicycle' or 'motorcycle'."
            )
        }
        assets
    }

    private fun buildSearchTerms(topic: String): List<String> {
        // URLs are reference links, not visual subjects. Strip them before tokenizing.
        // Instagram currently does not expose reliable public reel media through this provider.
        val withoutUrls = topic
            .replace(Regex("(?i)https?://\\S+|www\\.\\S+"), " ")
            .replace(Regex("(?i)\\binstagram\\s+com\\b"), " ")
        val normalized = withoutUrls.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val stopWords = setOf(
            // Generic UI/sample commands and common typing mistakes are not visual subjects.
            "create", "make", "generate", "genrate", "genarate", "generte", "video", "sample", "demo", "test", "example", "beautiful", "best", "wonderful",
            "explaining", "explain", "about", "your", "you", "the", "a", "an", "of",
            "for", "with", "please", "minute", "minutes", "short", "youtube", "show",
            "inspire", "inspired", "inspiration", "same", "like", "this", "that", "reel",
            "instagram", "http", "https", "www", "com", "by", "it", "me", "from"
        )
        val words = normalized.split(" ").filter { it.isNotBlank() && it !in stopWords }
        val subject = words.joinToString(" ").trim()
        require(subject.isNotBlank() || words.isEmpty()) {
            "Please enter the actual video subject, not just 'generate sample'. Example: 'cinematic motorcycle edit', 'space documentary', or 'healthy breakfast recipe'."
        }
        require(subject.isNotBlank()) {
            "I could not identify a visual subject. Describe what the video should show, for example 'cinematic motorcycle edit'."
        }

        val candidates = linkedSetOf<String>()
        candidates += subject
        when {
            words.any { it in setOf("motorcycle", "motorbike", "sportbike", "biker") } -> {
                candidates += "motorcycle"
                candidates += "sport motorcycle"
                candidates += "motorbike"
            }
            words.any { it in setOf("bicycle", "cycling", "cyclist") } || "road bike" in subject -> {
                candidates += "bicycle"
                candidates += "road bicycle"
                candidates += "road cycling"
            }
            "bike" in words -> {
                candidates += "bicycle"
                candidates += "road bicycle"
                candidates += "motorcycle"
            }
        }
        return candidates.filter { it.isNotBlank() }.distinct().take(MAX_SEARCH_TERMS)
    }

    private fun requestJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Wikimedia API HTTP $code.")
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadImage(url: String, directory: File): File {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 30000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Image download HTTP $code.")
            val type = connection.contentType.orEmpty()
            if (!type.startsWith("image/")) throw IllegalStateException("Commons result was not an image.")
            if (connection.contentLengthLong > MAX_IMAGE_BYTES) throw IllegalStateException("Image exceeds the local size limit.")
            val file = File.createTempFile("commons_", ".img", directory)
            try {
                var total = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(file).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_IMAGE_BYTES) throw IllegalStateException("Image exceeds the local size limit.")
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (total == 0L) throw IllegalStateException("Downloaded image was empty.")
                file
            } catch (failure: Exception) {
                file.delete()
                throw failure
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun clean(value: String): String =
        value.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()

    private companion object {
        const val MAX_ASSETS = 6
        const val MAX_SEARCH_TERMS = 4
        const val MAX_IMAGE_BYTES = 10L * 1024L * 1024L
        const val USER_AGENT = "ULTRON-AI/1.0 (Android creator tool; Wikimedia Commons API client)"
    }
}
