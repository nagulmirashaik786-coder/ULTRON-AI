package com.ultron.ai

/** Pure SRT formatting helpers, kept independent of Android storage APIs. */
object StudioSubtitleFormatter {
    fun singleCue(caption: String, startMs: Int, endMs: Int): String {
        require(caption.isNotBlank()) { "Enter caption text first." }
        require(startMs >= 0 && endMs > startMs) { "Choose a valid subtitle time range." }
        return "1\n${timestamp(startMs)} --> ${timestamp(endMs)}\n${caption.trim()}\n"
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
