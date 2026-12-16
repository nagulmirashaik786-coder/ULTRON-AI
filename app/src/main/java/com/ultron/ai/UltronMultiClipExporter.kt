package com.ultron.ai

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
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
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Concatenates local video clips in the supplied order and saves one MP4. */
@OptIn(UnstableApi::class)
object UltronMultiClipExporter {
    suspend fun export(context: Context, clips: List<StudioClipSelection>): Uri = withContext(Dispatchers.IO) {
        require(clips.isNotEmpty()) { "Add at least one video clip." }
        // Validate every trim and the aggregate duration before creating a Transformer.
        // This prevents invalid UI state or arithmetic overflow from reaching Media3.
        StudioClipTimeline.trimmedDuration(
            clips.map { clip ->
                StudioClipTimeline.validateTrim(clip.sourceDurationMs, clip.startMs, clip.endMs)
                StudioClipTrim(clip.uri.toString(), clip.startMs, clip.endMs)
            }
        )

        val output = File(context.cacheDir, "igris_sequence_${System.currentTimeMillis()}.mp4")
        if (output.exists()) output.delete()

        val items = clips.map { clip ->
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.startMs)
                .setEndPositionMs(clip.endMs)
                .build()
            val mediaItem = MediaItem.Builder().setUri(clip.uri).setClippingConfiguration(clipping).build()
            EditedMediaItem.Builder(mediaItem).build()
        }
        val sequence = EditedMediaItemSequence.Builder(items).build()
        val composition = Composition.Builder(sequence).build()

        try {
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
            withContext(Dispatchers.IO) { saveToMovies(context, output) }
        } finally {
            output.delete()
        }
    }

    private fun saveToMovies(context: Context, source: File): Uri {
        check(source.isFile && source.length() > 0L) {
            "The video renderer did not produce a valid MP4 file."
        }
        val filename = "IGRIS_SEQUENCE_${System.currentTimeMillis()}.mp4"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/IGRIS")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create the combined IGRIS video.")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(source).use { input -> input.copyTo(output) }
                    output.flush()
                } ?: error("Could not write the combined IGRIS video.")
                check(source.length() > 0L) { "The rendered IGRIS video is empty." }
                verifyStoredBytes(resolver, uri, source.length())
                val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                check(resolver.update(uri, ready, null, null) > 0) {
                    "Could not publish the combined IGRIS video to Movies."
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
                    "The combined IGRIS video could not be saved completely."
                }
                Uri.fromFile(target)
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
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
    } ?: error("Could not verify the combined IGRIS video in Movies.")
    check(actualBytes == expectedBytes) {
        "The combined IGRIS video was not saved completely."
    }
}
