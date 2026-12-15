package com.ultron.ai

data class TimedStudioCaptionCue(val startMs: Int, val endMs: Int, val text: String) {
    companion object {
        private val timestamp = Regex("""(\d{2}):(\d{2}):(\d{2}),(\d{3})""")

        fun parseSrt(input: String, videoDurationMs: Int): List<TimedStudioCaptionCue> {
            require(videoDurationMs > 0) { "Video duration must be positive." }
            val normalized = input.replace("\r\n", "\n").replace('\r', '\n').trim()
            if (normalized.isEmpty()) return emptyList()
            val blocks = normalized.split(Regex("""\n\s*\n"""))
            val cues = blocks.mapNotNull { block ->
                val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                val timeLineIndex = lines.indexOfFirst { it.contains("-->") }
                if (timeLineIndex < 0) return@mapNotNull null
                val parts = lines[timeLineIndex].split("-->").map { it.trim() }
                require(parts.size == 2) { "Invalid SRT time range." }
                val start = parseTimestamp(parts[0])
                val end = parseTimestamp(parts[1])
                val text = lines.drop(timeLineIndex + 1).joinToString("\n").take(300)
                require(end > start) { "Caption end time must be after its start time." }
                require(text.isNotBlank()) { "Caption text cannot be empty." }
                require(end <= videoDurationMs) { "A caption extends beyond the selected video duration." }
                TimedStudioCaptionCue(start, end, text)
            }.sortedBy { it.startMs }
            require(cues.size <= 200) { "A maximum of 200 caption cues is supported." }
            cues.zipWithNext().forEach { (a, b) ->
                require(a.endMs <= b.startMs) { "Caption time ranges must not overlap." }
            }
            return cues
        }

        private fun parseTimestamp(value: String): Int {
            val match = timestamp.matchEntire(value)
                ?: throw IllegalArgumentException("Use SRT timestamps like 00:00:02,500.")
            val (hours, minutes, seconds, millis) = match.destructured
            val h = hours.toInt()
            val m = minutes.toInt()
            val s = seconds.toInt()
            require(m < 60 && s < 60) { "Invalid SRT timestamp." }
            return (((h * 60L + m) * 60L + s) * 1000L + millis.toInt())
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }
}
