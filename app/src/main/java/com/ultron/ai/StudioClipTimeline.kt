package com.ultron.ai

/** Pure timeline rules for a user-ordered multi-clip edit queue. */
data class StudioClipEntry(val id: String, val durationMs: Long)

object StudioClipTimeline {
    fun validate(entries: List<StudioClipEntry>): Long {
        require(entries.isNotEmpty()) { "Add at least one video clip." }
        require(entries.all { it.id.isNotBlank() }) { "Every clip must have an identifier." }
        require(entries.all { it.durationMs > 0L }) { "Every clip must have a positive duration." }
        require(entries.map { it.id }.distinct().size == entries.size) { "A clip cannot appear twice in the same timeline." }
        return entries.fold(0L) { total, clip ->
            require(Long.MAX_VALUE - total >= clip.durationMs) { "The combined timeline is too long." }
            total + clip.durationMs
        }
    }

    fun startTimes(entries: List<StudioClipEntry>): List<Long> {
        validate(entries)
        var cursor = 0L
        return entries.map { clip ->
            val start = cursor
            cursor += clip.durationMs
            start
        }
    }
}
