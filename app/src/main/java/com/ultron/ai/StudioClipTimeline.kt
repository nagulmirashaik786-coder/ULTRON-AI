package com.ultron.ai

/** Pure timeline rules for a user-ordered multi-clip edit queue. */
data class StudioClipEntry(val id: String, val durationMs: Long)
data class StudioClipTrim(val id: String, val startMs: Long, val endMs: Long)
data class StudioClipSelection(val uri: android.net.Uri, val startMs: Long, val endMs: Long, val sourceDurationMs: Long)

object StudioClipTimeline {
    fun validate(entries: List<StudioClipEntry>): Long {
        require(entries.isNotEmpty()) { "Add at least one video clip." }
        require(entries.all { it.id.isNotBlank() }) { "Every clip must have an identifier." }
        require(entries.all { it.durationMs > 0L }) { "Every clip must have a positive duration." }
        require(entries.map { it.id }.distinct().size == entries.size) { "A clip cannot appear twice in the same timeline." }
        return entries.fold(0L) { total, clip -> addDuration(total, clip.durationMs) }
    }

    fun validateTrim(durationMs: Long, startMs: Long, endMs: Long): Long {
        require(durationMs > 0L) { "Clip duration must be positive." }
        require(startMs >= 0L && endMs <= durationMs && endMs > startMs) {
            "Choose a valid trim range for every clip."
        }
        return endMs - startMs
    }

    fun trimmedDuration(clips: List<StudioClipTrim>): Long {
        require(clips.isNotEmpty()) { "Add at least one video clip." }
        require(clips.all { it.id.isNotBlank() }) { "Every clip must have an identifier." }
        require(clips.map { it.id }.distinct().size == clips.size) { "A clip cannot appear twice in the same timeline." }
        return clips.fold(0L) { total, clip ->
            addDuration(total, validateTrim(clip.endMs, clip.startMs, clip.endMs))
        }
    }

    fun trimmedStartTimes(clips: List<StudioClipTrim>): List<Long> {
        trimmedDuration(clips)
        var cursor = 0L
        return clips.map { clip ->
            val start = cursor
            cursor = addDuration(cursor, validateTrim(clip.endMs, clip.startMs, clip.endMs))
            start
        }
    }

    fun startTimes(entries: List<StudioClipEntry>): List<Long> {
        validate(entries)
        var cursor = 0L
        return entries.map { clip ->
            val start = cursor
            cursor = addDuration(cursor, clip.durationMs)
            start
        }
    }

    private fun addDuration(total: Long, duration: Long): Long {
        require(duration >= 0L && Long.MAX_VALUE - total >= duration) { "The combined timeline is too long." }
        return total + duration
    }
}
