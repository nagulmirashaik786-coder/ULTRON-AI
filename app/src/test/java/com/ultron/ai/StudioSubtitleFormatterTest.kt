package com.ultron.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StudioSubtitleFormatterTest {
    @Test fun formatsMillisecondsAndHoursCorrectly() {
        assertEquals("00:00:01,234", StudioSubtitleFormatter.timestamp(1234))
        assertEquals("01:02:03,004", StudioSubtitleFormatter.timestamp(3_723_004))
    }

    @Test fun createsSingleCueAndTrimsCaptionWhitespace() {
        assertEquals(
            "1\n00:00:02,000 --> 00:00:05,500\nHello ULTRON\n",
            StudioSubtitleFormatter.singleCue("  Hello ULTRON  ", 2000, 5500)
        )
    }

    @Test fun formatsMultipleCuesInChronologicalOrder() {
        val result = StudioSubtitleFormatter.formatCues(
            listOf(
                StudioCaptionCue("Second", 5000, 7000),
                StudioCaptionCue("First", 1000, 3000)
            )
        )
        assertEquals(
            "1\n00:00:01,000 --> 00:00:03,000\nFirst\n\n" +
                "2\n00:00:05,000 --> 00:00:07,000\nSecond\n",
            result
        )
    }

    @Test fun rejectsEmptyBlankInvalidAndOverlappingCues() {
        assertThrows(IllegalArgumentException::class.java) { StudioSubtitleFormatter.formatCues(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { StudioSubtitleFormatter.singleCue("  ", 0, 1000) }
        assertThrows(IllegalArgumentException::class.java) { StudioSubtitleFormatter.singleCue("Caption", 1000, 1000) }
        assertThrows(IllegalArgumentException::class.java) { StudioSubtitleFormatter.singleCue("Caption", -1, 1000) }
        assertThrows(IllegalArgumentException::class.java) {
            StudioSubtitleFormatter.formatCues(
                listOf(StudioCaptionCue("One", 0, 2000), StudioCaptionCue("Two", 1500, 3000))
            )
        }
    }
}
