package com.ultron.ai

/** Pure validation for user-configured ElevenLabs voice identifiers. */
object UltronVoiceRules {
    private val voiceIdPattern = Regex("^[A-Za-z0-9_-]{1,128}$")

    fun isValidVoiceId(value: String): Boolean = voiceIdPattern.matches(value.trim())
}
