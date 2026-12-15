package com.ultron.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StudioClipTimelineTest {
    @Test fun calculatesOrderedStartTimesAndTotalDuration() {
        val clips = listOf(StudioClipEntry("a", 1200), StudioClipEntry("b", 2500), StudioClipEntry("c", 800))
        assertEquals(4500L, StudioClipTimeline.validate(clips))
        assertEquals(listOf(0L, 1200L, 3700L), StudioClipTimeline.startTimes(clips))
    }

    @Test fun rejectsEmptyDuplicateAndInvalidClips() {
        assertThrows(IllegalArgumentException::class.java) { StudioClipTimeline.validate(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) {
            StudioClipTimeline.validate(listOf(StudioClipEntry("a", 100), StudioClipEntry("a", 200)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            StudioClipTimeline.validate(listOf(StudioClipEntry("a", 0)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            StudioClipTimeline.validate(listOf(StudioClipEntry(" ", 100)))
        }
    }
}
