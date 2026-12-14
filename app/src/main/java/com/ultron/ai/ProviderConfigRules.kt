package com.ultron.ai

import java.net.URI

/**
 * Validation shared by provider settings and local JVM tests.
 * This validates configuration only; it does not contact the provider.
 */
object ProviderConfigRules {
    fun validate(endpoint: String, model: String, apiKey: String, hasSavedKey: Boolean) {
        val cleanEndpoint = endpoint.trim()
        val cleanModel = model.trim()
        val cleanKey = apiKey.trim()

        val uri = try {
            URI(cleanEndpoint)
        } catch (_: Exception) {
            throw IllegalArgumentException("Enter a valid HTTPS API endpoint.")
        }

        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Use a secure HTTPS API endpoint."
        }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null) {
            "Enter a valid HTTPS endpoint without embedded credentials or a URL fragment."
        }
        require(cleanModel.isNotBlank()) { "Enter a model name." }
        require(cleanKey.isNotEmpty() || hasSavedKey) {
            "Enter your API key once. ULTRON will encrypt and remember it on this phone."
        }

        // Match the actual hostname, not a substring that an unrelated host can spoof.
        if (uri.host.equals("api.groq.com", ignoreCase = true) && cleanKey.isNotEmpty()) {
            require(cleanKey.startsWith("gsk_")) {
                "The Groq endpoint requires a Groq API key beginning with gsk_."
            }
        }
    }
}
