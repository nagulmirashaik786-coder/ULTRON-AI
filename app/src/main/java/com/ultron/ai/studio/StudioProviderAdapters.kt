package com.ultron.ai.studio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.ultron.studio.CaptionWord
import com.ultron.studio.VoiceoverResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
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

    override fun estimateCostMinor(topic: String, format: VideoFormat, durationSeconds: Int): Long = 0L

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

/**
 * Uses the phone's installed Android speech engine. No ElevenLabs request or API charge.
 * The selected Android voice/language must be installed on the device.
 */
class LocalAndroidStudioTtsProvider(private val context: Context) : TtsProvider {
    override suspend fun synthesize(text: String): VoiceoverResult {
        require(text.isNotBlank()) { "Voice-over text cannot be blank." }
        val outputDir = File(context.filesDir, "studio/audio")
        check(outputDir.exists() || outputDir.mkdirs()) { "Could not create local Studio audio directory." }
        val output = File.createTempFile("ultron_local_voice_", ".wav", outputDir)
        try {
            withTimeout(120_000L) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        lateinit var engine: TextToSpeech
                        var initialized = false
                        val utteranceId = UUID.randomUUID().toString()
                        engine = TextToSpeech(context.applicationContext) { status ->
                            if (status != TextToSpeech.SUCCESS) {
                                if (continuation.isActive) continuation.resumeWith(
                                    Result.failure(IllegalStateException("Android Text-to-Speech could not start. Check the phone's speech engine."))
                                )
                                engine.shutdown()
                                return@TextToSpeech
                            }
                            initialized = true
                            val languageStatus = engine.setLanguage(Locale("en", "IN"))
                            if (languageStatus == TextToSpeech.LANG_MISSING_DATA ||
                                languageStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                                if (continuation.isActive) continuation.resumeWith(
                                    Result.failure(IllegalStateException("Install English (India) voice data in Android Text-to-Speech settings."))
                                )
                                engine.shutdown()
                                return@TextToSpeech
                            }
                            val preferredVoice = engine.voices
                                ?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                                ?.maxByOrNull { voice -> (if (voice.locale.country == "IN") 1000 else 0) + voice.quality }
                            if (preferredVoice != null) engine.voice = preferredVoice
                            engine.setPitch(0.96f)
                            engine.setSpeechRate(0.98f)
                            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(id: String?) = Unit
                                override fun onDone(id: String?) {
                                    if (id == utteranceId && continuation.isActive) continuation.resume(Unit)
                                    engine.shutdown()
                                }
                                @Deprecated("Deprecated in Java")
                                override fun onError(id: String?) {
                                    if (id == utteranceId && continuation.isActive) continuation.resumeWith(
                                        Result.failure(IllegalStateException("Android Text-to-Speech failed while creating audio."))
                                    )
                                    engine.shutdown()
                                }
                                override fun onError(id: String?, errorCode: Int) = onError(id)
                            })
                            val result = engine.synthesizeToFile(text, Bundle(), output, utteranceId)
                            if (result != TextToSpeech.SUCCESS && continuation.isActive) {
                                continuation.resumeWith(Result.failure(IllegalStateException("Android speech engine rejected the audio request.")))
                                engine.shutdown()
                            }
                        }
                        continuation.invokeOnCancellation {
                            if (initialized) engine.stop()
                            engine.shutdown()
                        }
                    }
                }
            }
            check(output.exists() && output.length() > 0L) { "Android Text-to-Speech created an empty audio file." }
            val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val durationMs = (words.size * 400L).coerceAtLeast(1000L)
            val captions = words.mapIndexed { index, word ->
                val start = durationMs * index / words.size
                val end = durationMs * (index + 1) / words.size
                CaptionWord(word, start, end)
            }
            return VoiceoverResult(output.absolutePath, captions)
        } catch (failure: Exception) {
            output.delete()
            throw failure
        }
    }

    override fun estimateCostMinor(text: String): Long = 0L
}
