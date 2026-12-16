package com.ultron.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VoiceOverTimelineRulesTest {
    @Test fun clampsOffsetToExportDuration() {
        assertEquals(0, VoiceOverTimelineRules.clampOffsetMs(-500, 10_000))
        assertEquals(4_500, VoiceOverTimelineRules.clampOffsetMs(4_500, 10_000))
        assertEquals(10_000, VoiceOverTimelineRules.clampOffsetMs(12_000, 10_000))
    }

    @Test fun convertsMillisecondsToMedia3Microseconds() {
        assertEquals(0L, VoiceOverTimelineRules.gapDurationUs(0))
        assertEquals(1_500_000L, VoiceOverTimelineRules.gapDurationUs(1_500))
    }

    @Test fun limitsNarrationToRemainingVideoDuration() {
        assertEquals(3_000L, VoiceOverTimelineRules.availableVoiceDurationMs(10_000, 2_000, 3_000))
        assertEquals(8_000L, VoiceOverTimelineRules.availableVoiceDurationMs(10_000, 2_000, 20_000))
    }

    @Test fun rejectsVoiceStartAtOrAfterExportEnd() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceOverTimelineRules.availableVoiceDurationMs(10_000, 10_000, 1_000)
        }
    }

    @Test fun rejectsNegativeVoiceOffset() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceOverTimelineRules.gapDurationUs(-1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceOverTimelineRules.availableVoiceDurationMs(10_000, -1, 1_000)
        }
    }

    @Test fun rejectsZeroOrNegativeExportAndVoiceDurations() {
        assertThrows(IllegalArgumentException::class.java) {
            VoiceOverTimelineRules.availableVoiceDurationMs(0, 0, 1_000)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceOverTimelineRules.availableVoiceDurationMs(10_000, 0, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VoiceOverTimelineRules.availableVoiceDurationMs(10_000, 0, -1)
        }
    }

    @Test fun supportsVoiceThatExactlyFillsRemainingTimeline() {
        assertEquals(8_000L, VoiceOverTimelineRules.availableVoiceDurationMs(10_000, 2_000, 8_000))
    }
}
