package com.ultron.ai

import org.junit.Assert.assertThrows
import org.junit.Test

class ProviderConfigRulesTest {
    @Test
    fun acceptsValidGroqConfiguration() {
        ProviderConfigRules.validate(
            "https://api.groq.com/openai/v1/chat/completions",
            "openai/gpt-oss-120b",
            "gsk_test_key",
            false
        )
    }

    @Test
    fun rejectsInsecureHttpEndpoint() {
        assertThrows(IllegalArgumentException::class.java) {
            ProviderConfigRules.validate("http://api.example.com/chat", "model", "key", false)
        }
    }

    @Test
    fun rejectsEndpointWithEmbeddedCredentials() {
        assertThrows(IllegalArgumentException::class.java) {
            ProviderConfigRules.validate("https://user:pass@example.com/chat", "model", "key", false)
        }
    }

    @Test
    fun requiresKeyWhenNoKeyIsSaved() {
        assertThrows(IllegalArgumentException::class.java) {
            ProviderConfigRules.validate("https://api.example.com/chat", "model", "", false)
        }
    }

    @Test
    fun checksGroqKeyOnlyForExactGroqHostname() {
        // A hostname that merely contains the Groq domain text is not the Groq API.
        ProviderConfigRules.validate(
            "https://api.groq.com.attacker.example/chat",
            "model",
            "custom-provider-key",
            false
        )
    }

    @Test
    fun rejectsNonGroqKeyForExactGroqHostname() {
        assertThrows(IllegalArgumentException::class.java) {
            ProviderConfigRules.validate(
                "https://api.groq.com/openai/v1/chat/completions",
                "model",
                "not-a-groq-key",
                false
            )
        }
    }

    @Test
    fun permitsExistingSavedKeyWhenKeyFieldIsBlank() {
        ProviderConfigRules.validate("https://api.example.com/chat", "model", "", true)
    }
}
