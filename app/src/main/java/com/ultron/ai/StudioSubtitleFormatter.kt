package com.ultron.ai

data class StudioCaptionCue(val text: String, val startMs: Int, val endMs: Int)

/** Pure SRT formatting helpers, kept independent of Android storage APIs. */
object StudioSubtitleFormatter {
    fun singleCue(caption: String, startMs: Int, endMs: Int): String =
        formatCues(listOf(StudioCaptionCue(caption, startMs, endMs)))

    /** Formats multiple captions in chronological order and rejects invalid or overlapping ranges. */
    fun formatCues(cues: List<StudioCaptionCue>): String {
        require(cues.isNotEmpty()) { "Add at least one caption." }
        val ordered = cues.sortedBy { it.startMs }
        ordered.forEach { cue ->
            require(cue.text.isNotBlank()) { "Caption text cannot be blank." }
            require(cue.startMs >= 0 && cue.endMs > cue.startMs) { "Choose a valid caption time range." }
        }
        ordered.zipWithNext().forEach { (current, next) ->
            require(current.endMs <= next.startMs) { "Caption time ranges cannot overlap." }
        }
        return ordered.mapIndexed { index, cue ->
            "${index + 1}\n${timestamp(cue.startMs)} --> ${timestamp(cue.endMs)}\n${cue.text.trim()}\n"
        }.joinToString("\n")
    }

    fun timestamp(milliseconds: Int): String {
        val safe = milliseconds.coerceAtLeast(0)
        val hours = safe / 3_600_000
        val minutes = (safe % 3_600_000) / 60_000
        val seconds = (safe % 60_000) / 1_000
        val millis = safe % 1_000
        return "%02d:%02d:%02d,%03d".format(hours, minutes, seconds, millis)
    }
}
