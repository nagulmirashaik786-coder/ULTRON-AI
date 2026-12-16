package com.ultron.ai

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File

/**
 * Records a local AAC voice-over to the app cache.
 * The caller must obtain RECORD_AUDIO runtime permission before start().
 */
class UltronVoiceRecorder(context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    @Synchronized
    fun start(): Uri {
        check(recorder == null) { "A voice recording is already in progress." }
        val file = File(appContext.cacheDir, "ultron_voice_${System.currentTimeMillis()}.m4a")
        val activeRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            activeRecorder.setAudioEncodingBitRate(128_000)
            activeRecorder.setAudioSamplingRate(44_100)
            activeRecorder.setOutputFile(file.absolutePath)
            activeRecorder.prepare()
            activeRecorder.start()
            recorder = activeRecorder
            outputFile = file
            return Uri.fromFile(file)
        } catch (error: Throwable) {
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
            file.delete()
            throw error
        }
    }

    @Synchronized
    fun stop(): Uri {
        val activeRecorder = recorder ?: error("No voice recording is active.")
        val file = outputFile ?: error("Voice recording file is missing.")
        try {
            activeRecorder.stop()
            check(file.exists() && file.length() > 0L) { "The voice recording is empty." }
            return Uri.fromFile(file)
        } catch (error: Throwable) {
            file.delete()
            throw IllegalStateException("Could not finish the voice recording. Record again and speak for longer.", error)
        } finally {
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
            recorder = null
            outputFile = null
        }
    }

    @Synchronized
    fun cancel() {
        val activeRecorder = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }
        file?.delete()
    }

    @Synchronized
    fun delete(uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        val file = File(path)
        val cache = appContext.cacheDir.canonicalFile
        val candidate = file.canonicalFile
        if (candidate.parentFile != cache) return false
        if (isRecording() && outputFile?.canonicalFile == candidate) return false
        return !candidate.exists() || candidate.delete()
    }

    @Synchronized
    fun isRecording(): Boolean = recorder != null
}
