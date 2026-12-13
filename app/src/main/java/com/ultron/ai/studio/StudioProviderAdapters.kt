package com.ultron.ai.studio

import android.content.Context
import com.ultron.ai.HybridBrain
import com.ultron.ai.UltronVoice
import com.ultron.studio.LlmProvider
import com.ultron.studio.ScriptDraft
import com.ultron.studio.TtsProvider
import com.ultron.studio.VideoFormat

class GroqStudioLlmProvider(private val context: Context) : LlmProvider {
    override suspend fun createScript(topic: String, format: VideoFormat, durationSeconds: Int): ScriptDraft {
        val config = HybridBrain.config(context)
        check(config.hasKey) { "Groq API key is not configured on this device." }
        val formatDescription = if (format == VideoFormat.SHORT) "vertical 9:16 YouTube Short" else "landscape 16:9 YouTube video"
        val prompt = """
            Create an original, fact-conscious $durationSeconds-second $formatDescription about: $topic.
            Begin with exactly three alternative opening hooks. Each hook must contain no more than six spoken words.
            Format this section exactly:
            HOOK OPTIONS:
            1. ...
            2. ...
            3. ...
            Then output these sections in order:
            TITLE:
            VOICEOVER:
            VISUAL PLAN:
            Provide 6–10 original shot descriptions. Do not use or imitate other creators' footage.
            ON-SCREEN TEXT:
            CTA:
            Use natural creator-friendly speech in the language ULTRON is configured to use.
            Never invent statistics, quotations, sources or factual claims. Mark claims requiring verification with [VERIFY].
            Keep only narration in VOICEOVER; do not include shot directions in the spoken narration.
        """.trimIndent()
        val response = HybridBrain.askForStudioScript(context, prompt)
        return parseScriptDraft(response)
    }

    override fun estimateCostMinor(topic: String, format: VideoFormat, durationSeconds: Int): Long = 1L

    private fun parseScriptDraft(raw: String): ScriptDraft {
        val hookSection = raw.substringAfter("HOOK OPTIONS:", "").substringBefore("TITLE:")
        val hooks = Regex("(?m)^\\s*[1-3][.)]\\s*(.+)$")
            .findAll(hookSection)
            .map { it.groupValues[1].trim() }
            .toList()
        val voiceover = raw.substringAfter("VOICEOVER:", "").substringBefore("VISUAL PLAN:").trim()
        check(hooks.size == 3) { "Groq did not return exactly three hook options. Please regenerate the script." }
        check(voiceover.isNotBlank()) { "Groq did not return a VOICEOVER section. Please regenerate the script." }
        return ScriptDraft(body = voiceover, hookOptions = hooks)
    }
}

class ElevenLabsStudioTtsProvider(private val context: Context) : TtsProvider {
    override suspend fun synthesize(text: String) = UltronVoice.synthesizeWithAlignment(context, text)

    override fun estimateCostMinor(text: String): Long = (text.length * 8L + 999L) / 1000L
}
