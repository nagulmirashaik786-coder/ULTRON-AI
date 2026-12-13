package com.ultron.ai

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ultron.studio.CaptionWord
import com.ultron.studio.VoiceoverResult
import kotlin.math.roundToLong
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object UltronVoice {
    const val OFFICIAL_VOICE_ID = "ad2kkdXwJyixqq7Ihim7"
    private const val PREFS = "ultron_voice"
    private const val KEY_ALIAS = "ultron_elevenlabs_key_v1"
    private val main = Handler(Looper.getMainLooper())

    private val playerLock = Any()
    private var activePlayer: MediaPlayer? = null
    private var speechGeneration = 0

    /** Stop current playback and invalidate any voice request still downloading. */
    fun stop() {
        val old = synchronized(playerLock) {
            speechGeneration += 1
            val current = activePlayer
            activePlayer = null
            current
        }
        try { old?.stop() } catch (_: Exception) {}
        try { old?.release() } catch (_: Exception) {}
    }

    fun saveConfig(context: Context, apiKey: String, voiceId: String) {
        val cleanKey = apiKey.trim()
        val cleanVoiceId = voiceId.trim()
        require(cleanKey.isNotBlank() || readKey(context).isNotBlank()) {
            "ElevenLabs API key is not saved yet. Enter it once; ULTRON will remember it securely on this phone."
        }
        require(cleanVoiceId.isNotBlank()) { "Enter your ElevenLabs voice ID." }
        require(!cleanKey.startsWith("gsk_", ignoreCase = true)) {
            "This is a Groq API key. Groq is for ULTRON chat; voice generation requires a separate ElevenLabs API key."
        }
        require(!cleanKey.contains(" ")) { "The ElevenLabs API key must not contain spaces." }

        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("voice_id", cleanVoiceId)
        if (cleanKey.isNotBlank()) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(cleanKey.toByteArray(Charsets.UTF_8))
            val packed = cipher.iv + encrypted
            editor.putString("api_key", Base64.encodeToString(packed, Base64.NO_WRAP))
        }
        val saved = editor.commit()
        check(saved) { "Android could not write the encrypted voice settings. Check device storage and try again." }
        check(readKey(context).isNotBlank()) { "Voice key was written but could not be verified after saving." }
    }

    fun hasSavedKey(context: Context): Boolean = readKey(context).isNotBlank()

    /** Generates Studio audio and uses ElevenLabs character alignment to create real word timings. */
    suspend fun synthesizeWithAlignment(context: Context, text: String): VoiceoverResult {
        require(text.isNotBlank()) { "Voice-over text cannot be blank." }
        require(text.length <= 5000) { "Eleven v3 supports up to 5,000 characters per generation." }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val voiceId = prefs.getString("voice_id", OFFICIAL_VOICE_ID).orEmpty()
        val key = readKey(context)
        require(voiceId.isNotBlank()) { "ElevenLabs voice ID is not configured." }
        require(key.isNotBlank()) { "ElevenLabs key is not saved. Configure it once in AI Settings." }

        return withContext(Dispatchers.IO) {
            val connection = URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId/with-timestamps")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("xi-api-key", key)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                val body = JSONObject()
                    .put("text", text)
                    .put("model_id", "eleven_v3")
                    .put("voice_settings", JSONObject()
                        .put("stability", 0.48)
                        .put("similarity_boost", 0.82)
                        .put("style", 0.30)
                        .put("use_speaker_boost", true))
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code !in 200..299) {
                    val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("ElevenLabs HTTP $code: ${detail.take(220)}")
                }
                val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val audio = Base64.decode(response.getString("audio_base64"), Base64.DEFAULT)
                val alignment = response.optJSONObject("alignment")
                    ?: throw IllegalStateException("ElevenLabs returned no character alignment.")
                val characters = alignment.optJSONArray("characters")
                    ?: throw IllegalStateException("ElevenLabs alignment contains no characters.")
                val starts = alignment.optJSONArray("character_start_times_seconds")
                    ?: throw IllegalStateException("ElevenLabs alignment contains no start times.")
                val ends = alignment.optJSONArray("character_end_times_seconds")
                    ?: throw IllegalStateException("ElevenLabs alignment contains no end times.")
                val captions = mutableListOf<CaptionWord>()
                val word = StringBuilder()
                var wordStart: Long? = null
                var wordEnd = 0L
                fun flushWord() {
                    if (word.isNotEmpty()) {
                        captions += CaptionWord(word.toString(), wordStart ?: wordEnd, wordEnd)
                        word.clear()
                        wordStart = null
                    }
                }
                val count = minOf(characters.length(), starts.length(), ends.length())
                for (index in 0 until count) {
                    val character = characters.optString(index)
                    val start = (starts.optDouble(index) * 1000.0).roundToLong()
                    val end = (ends.optDouble(index) * 1000.0).roundToLong()
                    if (character.isBlank()) {
                        flushWord()
                    } else {
                        if (wordStart == null) wordStart = start
                        word.append(character)
                        wordEnd = end.coerceAtLeast(start)
                    }
                }
                flushWord()
                check(captions.isNotEmpty()) { "ElevenLabs returned empty word-level alignment." }

                val outputDir = File(context.filesDir, "studio/audio")
                check(outputDir.exists() || outputDir.mkdirs()) { "Could not create Studio audio directory." }
                val output = File.createTempFile("ultron_studio_voice_", ".mp3", outputDir)
                try {
                    output.writeBytes(audio)
                    check(output.length() > 0L) { "ElevenLabs returned an empty audio file." }
                    VoiceoverResult(output.absolutePath, captions)
                } catch (failure: Exception) {
                    output.delete()
                    throw failure
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    /** Creates a durable local Studio voice-over file without starting playback. */
    suspend fun synthesizeToFile(context: Context, text: String): String {
        require(text.isNotBlank()) { "Voice-over text cannot be blank." }
        require(text.length <= 5000) { "Eleven v3 supports up to 5,000 characters per generation." }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val voiceId = prefs.getString("voice_id", OFFICIAL_VOICE_ID).orEmpty()
        val key = readKey(context)
        require(voiceId.isNotBlank()) { "ElevenLabs voice ID is not configured." }
        require(key.isNotBlank()) { "ElevenLabs key is not saved. Configure it once in AI Settings." }

        return withContext(Dispatchers.IO) {
            val connection = URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 60000
                connection.doOutput = true
                connection.setRequestProperty("xi-api-key", key)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "audio/mpeg")
                val body = JSONObject()
                    .put("text", text)
                    .put("model_id", "eleven_v3")
                    .put("voice_settings", JSONObject()
                        .put("stability", 0.48)
                        .put("similarity_boost", 0.82)
                        .put("style", 0.30)
                        .put("use_speaker_boost", true))
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code !in 200..299) {
                    val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("ElevenLabs HTTP $code: ${detail.take(220)}")
                }
                val outputDir = File(context.filesDir, "studio/audio")
                check(outputDir.exists() || outputDir.mkdirs()) { "Could not create Studio audio directory." }
                val output = File.createTempFile("ultron_studio_voice_", ".mp3", outputDir)
                try {
                    connection.inputStream.use { input -> output.outputStream().use { input.copyTo(it) } }
                    check(output.length() > 0L) { "ElevenLabs returned an empty audio file." }
                    output.absolutePath
                } catch (failure: Exception) {
                    output.delete()
                    throw failure
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    fun speak(context: Context, text: String, onError: (String) -> Unit = {}) {
        stop()
        val generation = synchronized(playerLock) { speechGeneration }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val voiceId = prefs.getString("voice_id", OFFICIAL_VOICE_ID).orEmpty()
        val key = readKey(context)
        if (voiceId.isBlank() || key.isBlank()) {
            main.post { onError(if (key.isBlank()) "ElevenLabs key missing. Open AI Settings and save your ElevenLabs API key." else "ULTRON voice ID is empty.") }
            return
        }
        Thread {
            var audioFile: File? = null
            try {
                val connection = URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                    .openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15000
                    connection.readTimeout = 45000
                    connection.doOutput = true
                    connection.setRequestProperty("xi-api-key", key)
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("Accept", "audio/mpeg")
                    val body = JSONObject()
                        .put("text", text.take(3000))
                        .put("model_id", "eleven_v3")
                        .put("voice_settings", JSONObject()
                            .put("stability", 0.48)
                            .put("similarity_boost", 0.82)
                            .put("style", 0.30)
                            .put("use_speaker_boost", true))
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        throw IllegalStateException("ElevenLabs HTTP $code: ${detail.take(220)}")
                    }
                    audioFile = File.createTempFile("ultron_voice_", ".mp3", context.cacheDir)
                    connection.inputStream.use { input ->
                        audioFile!!.outputStream().use { input.copyTo(it) }
                    }
                } finally { connection.disconnect() }
                val file = audioFile!!
                main.post {
                    if (synchronized(playerLock) { generation != speechGeneration }) {
                        file.delete()
                        return@post
                    }
                    try {
                        val player = MediaPlayer()
                        player.setDataSource(file.absolutePath)
                        synchronized(playerLock) { activePlayer = player }
                        player.setOnPreparedListener { prepared ->
                            if (synchronized(playerLock) { generation == speechGeneration && activePlayer === prepared }) {
                                prepared.start()
                            } else {
                                try { prepared.release() } catch (_: Exception) {}
                                file.delete()
                            }
                        }
                        player.setOnCompletionListener { completed ->
                            synchronized(playerLock) { if (activePlayer === completed) activePlayer = null }
                            completed.release()
                            file.delete()
                        }
                        player.setOnErrorListener { mp, _, extra ->
                            synchronized(playerLock) { if (activePlayer === mp) activePlayer = null }
                            mp.release()
                            file.delete()
                            if (synchronized(playerLock) { generation == speechGeneration }) {
                                onError("ULTRON audio playback failed (error $extra).")
                            }
                            true
                        }
                        player.prepareAsync()
                    } catch (e: Exception) {
                        file.delete()
                        onError("ULTRON audio playback failed: ${e.message ?: "unknown error"}")
                    }
                }
            } catch (e: Exception) {
                audioFile?.delete()
                val message = e.message ?: "Unknown ElevenLabs error"
                main.post { onError("ElevenLabs voice request failed: ${message.take(220)}") }
            }
        }.start()
    }

    private fun secretKey(): SecretKey {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun readKey(context: Context): String {
        return try {
            val blob = Base64.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("api_key", "").orEmpty(), Base64.NO_WRAP)
            if (blob.size <= 12) "" else {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secretKey(),
                    GCMParameterSpec(128, blob.copyOfRange(0, 12)))
                String(cipher.doFinal(blob.copyOfRange(12, blob.size)), Charsets.UTF_8)
            }
        } catch (_: Exception) { "" }
    }
}
