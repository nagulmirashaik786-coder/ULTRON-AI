package com.ultron.studio

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TrendRadarTest {
    @Test
    fun topicIsFlaggedSaturatedAtConfiguredThreshold() {
        val saturated = TrendTopic("Budget smartphones", "en", emptyList(), recentSimilarVideoCount = 15)
        val notSaturated = TrendTopic("Budget smartphones", "en", emptyList(), recentSimilarVideoCount = 14)
        assertTrue(saturated.isSaturated)
        assertFalse(notSaturated.isSaturated)
    }

    @Test
    fun channelProfileRequiresNicheAndLanguage() {
        assertFailsWith<IllegalArgumentException> { TrendChannelProfile("channel", "", "en") }
        assertFailsWith<IllegalArgumentException> { TrendChannelProfile("channel", "technology", "") }
    }

    @Test
    fun saturationThresholdMustBePositive() {
        assertFailsWith<IllegalArgumentException> {
            TrendTopic("Topic", "te", emptyList(), recentSimilarVideoCount = 1, saturationThreshold = 0)
        }
    }
}
