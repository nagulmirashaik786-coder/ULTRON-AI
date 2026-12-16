package com.ultron.ai

/** Timeline calculations for placing narration on a trimmed video export. */
object VoiceOverTimelineRules {
    fun clampOffsetMs(requestedOffsetMs: Int, exportDurationMs: Int): Int =
        requestedOffsetMs.coerceIn(0, exportDurationMs.coerceAtLeast(0))

    fun gapDurationUs(offsetMs: Int): Long {
        require(offsetMs >= 0) { "Voice-over offset cannot be negative." }
        return offsetMs.toLong() * 1_000L
    }

    fun availableVoiceDurationMs(exportDurationMs: Int, offsetMs: Int, sourceVoiceDurationMs: Long): Long {
        require(exportDurationMs > 0) { "Export duration must be positive." }
        require(offsetMs in 0 until exportDurationMs) { "Voice-over must start before the export ends." }
        require(sourceVoiceDurationMs > 0) { "Voice-over duration must be positive." }
        return minOf(sourceVoiceDurationMs, (exportDurationMs - offsetMs).toLong())
    }
}
