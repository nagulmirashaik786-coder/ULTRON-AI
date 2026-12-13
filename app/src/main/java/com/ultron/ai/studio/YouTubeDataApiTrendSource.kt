package com.ultron.ai.studio

import com.ultron.studio.TrendChannelProfile
import com.ultron.studio.TrendSource
import com.ultron.studio.TrendTopic
import com.ultron.studio.TrendVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Official YouTube Data API v3 only. Public autocomplete suggestions are not exposed by
 * the official Data API, so niche/language discovery uses search.list instead of scraping.
 */
class YouTubeDataApiTrendSource(
    private val apiKey: String,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val saturationThreshold: Int = 15
) : TrendSource {
    override suspend fun discoverIndia(profile: TrendChannelProfile): List<TrendTopic> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext emptyList()
            try {
                val language = profile.languageCode.substringBefore('-').lowercase(Locale.ROOT)
                val popular = fetchMostPopularIndia(profile.languageCode)
                val recent = searchRecentNiche(profile.niche, language)
                val all = (popular + recent).distinctBy { it.videoId }
                    .filter { isRelevant(it, profile.niche) }
                val recentOnly = recent.filter { isRelevant(it, profile.niche) }
                all.map { candidate ->
                    val similar = recentOnly.filter { other ->
                        other.videoId != candidate.videoId && similarity(candidate.title, other.title) >= 0.45
                    }
                    TrendTopic(
                        title = candidate.title,
                        languageCode = profile.languageCode,
                        sourceVideos = (similar + candidate).distinctBy { it.videoId }.take(12),
                        recentSimilarVideoCount = similar.size,
                        saturationThreshold = saturationThreshold
                    )
                }.sortedWith(compareBy<TrendTopic> { it.isSaturated }.thenByDescending { topic ->
                    topic.sourceVideos.maxOfOrNull { it.viewCount ?: 0L } ?: 0L
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }

    private fun fetchMostPopularIndia(requestedLanguage: String): List<TrendVideo> {
        val json = get(
            "videos",
            mapOf(
                "part" to "snippet,statistics",
                "chart" to "mostPopular",
                "regionCode" to "IN",
                "maxResults" to "50",
                "hl" to requestedLanguage.substringBefore('-').lowercase(Locale.ROOT)
            )
        )
        return parseVideos(json, requestedLanguage)
    }

    private fun searchRecentNiche(niche: String, language: String): List<TrendVideo> {
        val publishedAfter = Instant.ofEpochMilli(nowEpochMillis())
            .minus(7, ChronoUnit.DAYS).toString()
        val json = get(
            "search",
            mapOf(
                "part" to "snippet",
                "type" to "video",
                "order" to "date",
                "regionCode" to "IN",
                "relevanceLanguage" to language,
                "publishedAfter" to publishedAfter,
                "maxResults" to "50",
                "q" to niche
            )
        )
        val items = json.optJSONArray("items") ?: return emptyList()
        val candidates = (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optJSONObject("id")?.optString("videoId").orEmpty()
            val snippet = item.optJSONObject("snippet") ?: return@mapNotNull null
            if (id.isBlank()) return@mapNotNull null
            parseVideo(id, snippet, null)
        }
        val ids = candidates.map { it.videoId }.take(50)
        if (ids.isEmpty()) return candidates
        val statistics = get(
            "videos",
            mapOf("part" to "statistics,snippet", "id" to ids.joinToString(","))
        )
        val counts = mutableMapOf<String, Long?>()
        val statsItems = statistics.optJSONArray("items")
        if (statsItems != null) {
            for (index in 0 until statsItems.length()) {
                val item = statsItems.optJSONObject(index) ?: continue
                counts[item.optString("id")] = item.optJSONObject("statistics")?.optString("viewCount")?.toLongOrNull()
            }
        }
        return candidates.map { it.copy(viewCount = counts[it.videoId]) }
    }

    private fun parseVideos(json: JSONObject, fallbackLanguage: String): List<TrendVideo> {
        val items = json.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            val snippet = item.optJSONObject("snippet") ?: return@mapNotNull null
            val views = item.optJSONObject("statistics")?.optString("viewCount")?.toLongOrNull()
            parseVideo(id, snippet, views)
        }
    }

    private fun parseVideo(id: String, snippet: JSONObject, views: Long?): TrendVideo? {
        val title = snippet.optString("title").takeIf(String::isNotBlank) ?: return null
        val published = runCatching { Instant.parse(snippet.optString("publishedAt")).toEpochMilli() }
            .getOrDefault(0L)
        val language = snippet.optString("defaultLanguage")
            .ifBlank { snippet.optString("defaultAudioLanguage") }
        val tags = snippet.optJSONArray("tags")?.let { array ->
            (0 until array.length()).map { array.optString(it) }
        }.orEmpty()
        return TrendVideo(
            videoId = id,
            title = title,
            channelTitle = snippet.optString("channelTitle"),
            publishedAtEpochMillis = published,
            viewCount = views,
            languageCode = language,
            description = snippet.optString("description"),
            tags = tags
        )
    }

    private fun isRelevant(video: TrendVideo, niche: String): Boolean {
        val terms = tokens(niche)
        if (terms.isEmpty()) return true
        val searchable = (video.title + " " + video.description + " " + video.tags.joinToString(" "))
            .lowercase(Locale.ROOT)
        return terms.any(searchable::contains)
    }

    private fun similarity(left: String, right: String): Double {
        val a = tokens(left).toSet()
        val b = tokens(right).toSet()
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size.toDouble()
    }

    private fun tokens(value: String): List<String> =
        value.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }

    private fun get(resource: String, parameters: Map<String, String>): JSONObject {
        val query = (parameters + ("key" to apiKey)).entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = URL("https://www.googleapis.com/youtube/v3/$resource?$query")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("YouTube Data API HTTP $code: ${detail.take(180)}")
            }
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
