package com.ultron.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UltronVoiceRulesTest {
    @Test fun acceptsNormalProviderVoiceIds() {
        assertTrue(UltronVoiceRules.isValidVoiceId("ad2kkdXwJyixqq7Ihim7"))
        assertTrue(UltronVoiceRules.isValidVoiceId("voice_ID-123"))
    }

    @Test fun rejectsBlankAndWhitespaceIds() {
        assertFalse(UltronVoiceRules.isValidVoiceId(""))
        assertFalse(UltronVoiceRules.isValidVoiceId("voice id"))
    }

    @Test fun rejectsPathAndQueryInjection() {
        assertFalse(UltronVoiceRules.isValidVoiceId("../other"))
        assertFalse(UltronVoiceRules.isValidVoiceId("voice?id=123"))
        assertFalse(UltronVoiceRules.isValidVoiceId("voice/../../account"))
    }

    @Test fun rejectsOverlongIds() {
        assertFalse(UltronVoiceRules.isValidVoiceId("a".repeat(129)))
    }
}
