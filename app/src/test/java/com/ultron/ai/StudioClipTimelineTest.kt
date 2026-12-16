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

    @Test fun validatesIndividualClipTrimRanges() {
        assertEquals(700L, StudioClipTimeline.validateTrim(2000L, 300L, 1000L))
        assertThrows(IllegalArgumentException::class.java) { StudioClipTimeline.validateTrim(0L, 0L, 100L) }
        assertThrows(IllegalArgumentException::class.java) { StudioClipTimeline.validateTrim(2000L, -1L, 1000L) }
        assertThrows(IllegalArgumentException::class.java) { StudioClipTimeline.validateTrim(2000L, 1500L, 1000L) }
        assertThrows(IllegalArgumentException::class.java) { StudioClipTimeline.validateTrim(2000L, 0L, 2500L) }
    }

    @Test fun calculatesTimelinePositionsAfterIndividualTrims() {
        val clips = listOf(
            StudioClipTrim("a", 100L, 900L),
            StudioClipTrim("b", 500L, 1500L),
            StudioClipTrim("c", 0L, 300L)
        )
        assertEquals(2100L, StudioClipTimeline.trimmedDuration(clips))
        assertEquals(listOf(0L, 800L, 1800L), StudioClipTimeline.trimmedStartTimes(clips))
    }

    @Test fun rejectsTrimEndBeyondOriginalSourceDuration() {
        assertThrows(IllegalArgumentException::class.java) {
            StudioClipTimeline.validateTrim(1_000L, 200L, 1_500L)
        }
    }

    @Test fun rejectsTrimmedTimelineDurationOverflow() {
        assertThrows(IllegalArgumentException::class.java) {
            StudioClipTimeline.trimmedDuration(
                listOf(
                    StudioClipTrim("a", 0L, Long.MAX_VALUE),
                    StudioClipTrim("b", 0L, 1L)
                )
            )
        }
    }

    @Test fun rejectsDuplicateClipsInTrimmedTimeline() {
        val clip = StudioClipTrim("same", 0L, 1000L)
        assertThrows(IllegalArgumentException::class.java) {
            StudioClipTimeline.trimmedDuration(listOf(clip, clip))
        }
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
