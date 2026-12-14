package com.ultron.ai

import java.net.URI

/**
 * Accept only ordinary web URLs for user-initiated direct downloads.
 * This does not attempt to extract streams from websites or defeat access controls.
 */
object MediaUrlRules {
    fun extractFirstUrl(sharedText: String?): String? {
        if (sharedText.isNullOrBlank()) return null
        return Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)
            .find(sharedText)?.value
            ?.trimEnd('.', ',', ';', ')', ']', '}', '"')
            ?.takeIf { it.isNotBlank() }
    }

    fun validate(rawUrl: String): URI {
        val clean = rawUrl.trim()
        require(clean.isNotEmpty()) { "Paste a media URL first." }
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
        return parsed
    }
}
