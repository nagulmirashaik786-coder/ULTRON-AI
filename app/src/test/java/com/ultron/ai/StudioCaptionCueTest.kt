package com.ultron.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TimedStudioCaptionCueTest {
    @Test
    fun parsesMultipleTimestampedCues() {
        val cues = TimedStudioCaptionCue.parseSrt(
            "1\n00:00:00,000 --> 00:00:01,250\nHello\n\n2\n00:00:01,250 --> 00:00:03,000\nSecond line",
            3000
        )
        assertEquals(2, cues.size)
        assertEquals(0, cues[0].startMs)
        assertEquals(1250, cues[0].endMs)
        assertEquals("Second line", cues[1].text)
    }

    @Test
    fun rejectsOverlappingCues() {
        assertThrows(IllegalArgumentException::class.java) {
            TimedStudioCaptionCue.parseSrt(
                "1\n00:00:00,000 --> 00:00:02,000\nA\n\n2\n00:00:01,000 --> 00:00:03,000\nB",
                4000
            )
        }
    }

    @Test
    fun rejectsCueBeyondTrimmedDuration() {
        assertThrows(IllegalArgumentException::class.java) {
            TimedStudioCaptionCue.parseSrt("1\n00:00:02,000 --> 00:00:04,000\nToo late", 3000)
        }
    }
}
