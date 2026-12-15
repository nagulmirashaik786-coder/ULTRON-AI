package com.ultron.ai

import java.net.URI

/**
 * Accept only ordinary web URLs for user-initiated direct downloads.
 * This does not attempt to extract streams from websites or defeat access controls.
 */
object MediaUrlRules {
    private const val MAX_URL_LENGTH = 8192

    fun extractFirstUrl(sharedText: String?): String? {
        if (sharedText.isNullOrBlank()) return null
        return Regex("""https?://[^\\s]+""", RegexOption.IGNORE_CASE)
            .find(sharedText)?.value
            ?.trimEnd('.', ',', ';', ')', ']', '}', '"')
            ?.takeIf { it.isNotBlank() && it.length <= MAX_URL_LENGTH }
    }

    fun validate(rawUrl: String): URI {
        val clean = rawUrl.trim()
        require(clean.isNotEmpty()) { "Paste a media URL first." }
        require(clean.length <= MAX_URL_LENGTH) { "The URL is too long. Use a direct media link under 8 KB." }
        require(clean.none { it.isISOControl() }) { "The URL contains unsupported control characters." }
        val parsed = try {
            URI(clean)
        } catch (_: Exception) {
            throw IllegalArgumentException("That URL is not valid.")
        }
        require(parsed.scheme.equals("https", true) || parsed.scheme.equals("http", true)) {
            "Only HTTP and HTTPS download links are supported."
        }
        require(!parsed.host.isNullOrBlank() && parsed.userInfo == null) {
            "The URL must have a valid host and must not contain embedded credentials."
        }
        require(parsed.port == -1 || parsed.port in 1..65535) {
            "The URL contains an invalid network port."
        }
        return parsed
    }
}
