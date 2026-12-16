package com.ultron.ai

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.graphics.Color
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Burns timestamped SRT cues into the trimmed video as sequential timed segments. */
@OptIn(UnstableApi::class)
object UltronCaptionBurner {
    suspend fun export(
        context: Context,
        source: Uri,
        srt: String,
        startMs: Int,
        endMs: Int
    ): Uri = withContext(Dispatchers.IO) {
        require(startMs >= 0 && endMs > startMs) { "Choose a valid trim range." }
        val durationMs = endMs - startMs
        val cues = TimedStudioCaptionCue.parseSrt(srt, durationMs)
        require(cues.isNotEmpty()) { "Add at least one valid SRT caption cue." }

        val boundaries = (listOf(0, durationMs) + cues.flatMap { listOf(it.startMs, it.endMs) })
            .distinct().sorted()
        val editedItems = boundaries.zipWithNext().mapNotNull { (from, to) ->
            if (to <= from) return@mapNotNull null
            val activeCue = cues.firstOrNull { it.startMs <= from && it.endMs >= to }
            val mediaItem = MediaItem.Builder()
                .setUri(source)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs.toLong() + from)
                        .setEndPositionMs(startMs.toLong() + to)
                        .build()
                ).build()
            val effects = if (activeCue == null) Effects(emptyList(), emptyList()) else {
                val styled = SpannableString(activeCue.text).apply {
                    setSpan(ForegroundColorSpan(Color.WHITE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(BackgroundColorSpan(0xCC000000.toInt()), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val settings = StaticOverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, -0.82f)
                    .setBackgroundFrameAnchor(0f, -0.82f)
                    .build()
                val overlay = TextOverlay.createStaticTextOverlay(styled, settings)
                Effects(emptyList(), listOf(OverlayEffect(listOf(overlay))))
            }
            EditedMediaItem.Builder(mediaItem).setEffects(effects).build()
        }
        require(editedItems.isNotEmpty()) { "No video segments were created." }
        val composition = Composition.Builder(EditedMediaItemSequence.Builder(editedItems).build()).build()
        val output = File(context.cacheDir, "ultron_timed_captions_${System.currentTimeMillis()}.mp4")
        try {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val transformer = Transformer.Builder(context).build()
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            transformer.removeListener(this)
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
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
            "The caption renderer did not produce a valid MP4 file."
        }
        val filename = "IGRIS_CAPTIONS_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/IGRIS")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create captioned video.")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(source).use { input -> input.copyTo(output) }
                    output.flush()
                } ?: error("Could not write captioned video.")
                verifyStoredBytes(resolver, uri, source.length())
                check(resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null) > 0) {
                    "Could not publish the captioned video to Movies."
                }
                return uri
            } catch (error: Throwable) {
                resolver.delete(uri, null, null)
                throw error
            }
        }
        val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "IGRIS")
        if (!directory.exists() && !directory.mkdirs()) error("Could not create export folder.")
        val target = File(directory, filename)
        try {
            FileInputStream(source).use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            check(target.isFile && target.length() == source.length()) {
                "The captioned video could not be saved completely."
            }
            return Uri.fromFile(target)
        } catch (error: Throwable) {
            target.delete()
            throw error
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
        } ?: error("Could not verify the captioned video in Movies.")
        check(actualBytes == expectedBytes) {
            "The captioned video was not saved completely."
        }
    }
}
