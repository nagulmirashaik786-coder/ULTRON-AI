package com.ultron.ai

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.transformer.Effects
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Exports a trimmed video with a looping background music track using Media3 Transformer. */
@OptIn(UnstableApi::class)
object UltronMusicMixer {
    suspend fun mixAndExport(
        context: Context,
        videoUri: Uri,
        musicUri: Uri?,
        startMs: Int,
        endMs: Int,
        originalAudioVolume: Float,
        musicVolume: Float,
        voiceUri: Uri? = null,
        voiceVolume: Float = 1f,
        voiceOffsetMs: Int = 0
    ): Uri = withContext(Dispatchers.IO) {
        require(startMs >= 0 && endMs > startMs) { "Choose a valid trim range." }
        require(musicUri != null || voiceUri != null) { "Select background music or record a voice-over." }
        if (musicUri != null) require(hasAudio(context, musicUri)) { "The selected music file has no readable audio track." }
        if (voiceUri != null) {
            require(hasAudio(context, voiceUri)) { "The recorded voice-over has no readable audio track." }
            require(voiceOffsetMs in 0 until (endMs - startMs)) {
                "Move the voice-over start before the end of the trimmed video."
            }
        }

        var temporarySilenceFile: File? = null
        val output = File(context.cacheDir, "igris_mix_${System.currentTimeMillis()}.mp4")
        if (output.exists()) output.delete()

        try {
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs.toLong())
            .setEndPositionMs(endMs.toLong())
            .build()
        val videoItem = EditedMediaItem.Builder(
            MediaItem.Builder().setUri(videoUri).setClippingConfiguration(clipping).build()
        ).setEffects(volumeEffects(originalAudioVolume)).build()
        // Media3 1.8.x uses the Builder(List) constructor; the static factory
        // helpers were introduced in a later release.
        val videoSequence = EditedMediaItemSequence.Builder(listOf(videoItem)).build()
        val musicSequence = musicUri?.let { source ->
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(source))
                .setEffects(volumeEffects(musicVolume))
                .build()
            EditedMediaItemSequence.Builder(listOf(musicItem))
                .setIsLooping(true)
                .build()
        }
        val composition = if (voiceUri == null) {
            Composition.Builder(videoSequence, requireNotNull(musicSequence)).build()
        } else {
            val exportDurationMs = endMs - startMs
            val availableVoiceMs = VoiceOverTimelineRules.availableVoiceDurationMs(exportDurationMs, voiceOffsetMs, Long.MAX_VALUE)
            val sourceVoiceDurationMs = durationMs(context, voiceUri)
            require(sourceVoiceDurationMs > 0) { "Could not read the voice-over duration." }
            val voiceClipDurationMs = minOf(sourceVoiceDurationMs, availableVoiceMs.toLong())
            require(voiceClipDurationMs > 0) { "The voice-over starts after the trimmed video ends." }
            val voiceClipping = MediaItem.ClippingConfiguration.Builder()
                .setEndPositionMs(voiceClipDurationMs)
                .build()
            val voiceItem = EditedMediaItem.Builder(
                MediaItem.Builder().setUri(voiceUri).setClippingConfiguration(voiceClipping).build()
            ).setEffects(volumeEffects(voiceVolume)).build()
            // Media3 1.8.1 has no public gap-item builder. Prepend a short
            // silent WAV item so the narration begins at the requested offset.
            val voiceItems = if (voiceOffsetMs > 0) {
                val silenceFile = File(context.cacheDir, "igris_voice_gap_${System.currentTimeMillis()}.wav")
                temporarySilenceFile = silenceFile
                createSilenceWav(silenceFile, voiceOffsetMs)
                val silenceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(silenceFile))).build()
                listOf(silenceItem, voiceItem)
            } else {
                listOf(voiceItem)
            }
            val voiceSequence = EditedMediaItemSequence.Builder(voiceItems).build()
            if (musicSequence != null) {
                Composition.Builder(videoSequence, musicSequence, voiceSequence).build()
            } else {
                Composition.Builder(videoSequence, voiceSequence).build()
            }
        }

            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val transformer = Transformer.Builder(context).build()
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            transformer.removeListener(this)
                            if (continuation.isActive) continuation.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            transformer.removeListener(this)
                            if (continuation.isActive) continuation.resumeWithException(exportException)
                        }
                    }
                    transformer.addListener(listener)
                    continuation.invokeOnCancellation {
                        Handler(Looper.getMainLooper()).post {
                            transformer.cancel()
                            transformer.removeListener(listener)
                        }
                    }
                    transformer.start(composition, output.absolutePath)
                }
            }
            val savedUri = withContext(Dispatchers.IO) { saveToMovies(context, output) }
            savedUri
        } finally {
            output.delete()
            temporarySilenceFile?.delete()
        }
    }

    /** Creates a mono 16-bit PCM WAV containing silence, without buffering it in memory. */
    private fun createSilenceWav(file: File, durationMs: Int) {
        require(durationMs > 0)
        val sampleRate = 44_100
        val channels = 1
        val bitsPerSample = 16
        val dataSize = (sampleRate.toLong() * channels * (bitsPerSample / 8) * durationMs / 1_000L)
        require(dataSize <= 0xFFFF_FFFFL - 36L) { "Voice-over gap is too long." }
        RandomAccessFile(file, "rw").use { wav ->
            wav.setLength(44L + dataSize)
            wav.seek(0)
            fun writeAscii(value: String) = wav.write(value.toByteArray(Charsets.US_ASCII))
            fun writeLe(value: Long, bytes: Int) {
                repeat(bytes) { index -> wav.write(((value ushr (8 * index)) and 0xFF).toInt()) }
            }
            writeAscii("RIFF")
            writeLe(36L + dataSize, 4)
            writeAscii("WAVE")
            writeAscii("fmt ")
            writeLe(16, 4)
            writeLe(1, 2)
            writeLe(channels.toLong(), 2)
            writeLe(sampleRate.toLong(), 4)
            writeLe((sampleRate * channels * bitsPerSample / 8).toLong(), 4)
            writeLe((channels * bitsPerSample / 8).toLong(), 2)
            writeLe(bitsPerSample.toLong(), 2)
            writeAscii("data")
            writeLe(dataSize, 4)
        }
    }

    private fun volumeEffects(volume: Float): Effects {
        val safeVolume = volume.coerceIn(0f, 1f)
        val processor = ChannelMixingAudioProcessor()
        for (channels in 1..6) {
            val matrix = ChannelMixingMatrix.createForConstantPower(channels, minOf(channels, 2))
                .scaleBy(safeVolume)
            processor.putChannelMixingMatrix(matrix)
        }
        return Effects(listOf(processor), emptyList())
    }

    private fun durationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            retriever.release()
        }
    }

    private fun hasAudio(context: Context, uri: Uri): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (_: Exception) {
            false
        } finally {
            retriever.release()
        }
    }

    private fun saveToMovies(context: Context, source: File): Uri {
        check(source.isFile && source.length() > 0L) {
            "The audio mixer did not produce a valid MP4 file."
        }
        val filename = "IGRIS_MIX_${System.currentTimeMillis()}.mp4"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/IGRIS")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create the mixed video file.")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(source).use { input -> input.copyTo(output) }
                    output.flush()
                } ?: error("Could not write the mixed video file.")
                verifyStoredBytes(resolver, uri, source.length())
                val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                check(resolver.update(uri, ready, null, null) > 0) {
                    "Could not publish the mixed video to Movies."
                }
                uri
            } catch (error: Throwable) {
                resolver.delete(uri, null, null)
                throw error
            }
        } else {
            val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "IGRIS")
            if (!directory.exists() && !directory.mkdirs()) error("Could not create the export folder.")
            val target = File(directory, filename)
            try {
                FileInputStream(source).use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                check(target.isFile && target.length() == source.length()) {
                    "The mixed video could not be saved completely."
                }
                Uri.fromFile(target)
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
        }
    }

    private fun verifyStoredBytes(resolver: ContentResolver, uri: Uri, expectedBytes: Long) {
        val actualBytes = resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(8 * 1024)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
            }
            total
        } ?: error("Could not verify the mixed video in Movies.")
        check(actualBytes == expectedBytes) {
            "The mixed video was not saved completely."
        }
    }
}