package com.ultron.ai

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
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
    private var activeConnection: HttpURLConnection? = null
    private var activeRequestThread: Thread? = null
    private var speechGeneration = 0

    /** Stop playback and cancel any request that is still downloading audio. */
    fun stop() {
        val stopped = synchronized(playerLock) {
            speechGeneration += 1
            val current = Triple(activePlayer, activeConnection, activeRequestThread)
            activePlayer = null
            activeConnection = null
            activeRequestThread = null
            current
        }
        try { stopped.first?.stop() } catch (_: Exception) {}
        try { stopped.first?.release() } catch (_: Exception) {}
        try { stopped.second?.disconnect() } catch (_: Exception) {}
        try { stopped.third?.interrupt() } catch (_: Exception) {}
    }

    fun saveConfig(context: Context, apiKey: String, voiceId: String) {
        val cleanKey = apiKey.trim()
        val cleanVoiceId = voiceId.trim()
        require(cleanKey.isNotBlank() || readKey(context).isNotBlank()) {
            "ElevenLabs API key is not saved yet. Enter it once; ULTRON will remember it securely on this phone."
        }
        require(UltronVoiceRules.isValidVoiceId(cleanVoiceId)) { "Enter a valid ElevenLabs voice ID (letters, numbers, _ or -, up to 128 characters)." }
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

    fun speak(context: Context, text: String, onError: (String) -> Unit = {}) {
        stop()
        val cleanText = text.trim().take(3000)
        if (cleanText.isBlank()) {
            main.post { onError("There is no text to speak.") }
            return
        }
        val generation = synchronized(playerLock) { speechGeneration }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val voiceId = prefs.getString("voice_id", OFFICIAL_VOICE_ID).orEmpty()
        val key = readKey(context)
        if (!UltronVoiceRules.isValidVoiceId(voiceId) || key.isBlank()) {
            main.post { onError(if (key.isBlank()) "ElevenLabs key missing. Open AI Settings and save your ElevenLabs API key." else "ULTRON voice ID is invalid. Re-enter it in AI Settings.") }
            return
        }

        val worker = Thread({
            var audioFile: File? = null
            try {
                val connection = URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                    .openConnection() as HttpURLConnection
                val isCurrent = synchronized(playerLock) {
                    if (generation == speechGeneration) {
                        activeConnection = connection
                        true
                    } else false
                }
                if (!isCurrent) {
                    connection.disconnect()
                    return@Thread
                }

                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15000
                    connection.readTimeout = 45000
                    connection.doOutput = true
                    connection.setRequestProperty("xi-api-key", key)
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("Accept", "audio/mpeg")
                    val body = JSONObject()
                        .put("text", cleanText)
                        .put("model_id", "eleven_v3")
                        .put("voice_settings", JSONObject()
                            .put("stability", 0.48)
                            .put("similarity_boost", 0.82)
                            .put("style", 0.30)
                            .put("use_speaker_boost", true))
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    if (Thread.currentThread().isInterrupted) return@Thread
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        throw IllegalStateException("ElevenLabs HTTP $code: ${detail.take(220)}")
                    }
                    audioFile = File.createTempFile("ultron_voice_", ".mp3", context.cacheDir)
                    connection.inputStream.use { input ->
                        audioFile!!.outputStream().use { input.copyTo(it) }
                    }
                } finally {
                    connection.disconnect()
                    synchronized(playerLock) {
                        if (activeConnection === connection) activeConnection = null
                    }
                }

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
                val stillCurrent = synchronized(playerLock) { generation == speechGeneration }
                if (stillCurrent) {
                    val message = e.message ?: "Unknown ElevenLabs error"
                    main.post {
                        if (synchronized(playerLock) { generation == speechGeneration }) {
                            onError("ElevenLabs voice request failed: ${message.take(220)}")
                        }
                    }
                }
            } finally {
                synchronized(playerLock) {
                    if (activeRequestThread === Thread.currentThread()) activeRequestThread = null
                }
            }
        }, "ULTRON-Voice-Request")

        val shouldStart = synchronized(playerLock) {
            if (generation == speechGeneration) {
                activeRequestThread = worker
                true
            } else false
        }
        if (shouldStart) worker.start()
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
