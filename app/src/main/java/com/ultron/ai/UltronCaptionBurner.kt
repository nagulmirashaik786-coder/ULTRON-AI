package com.ultron.ai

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

/** Burns one caption into every frame of a selected trimmed clip. */
@OptIn(UnstableApi::class)
object UltronCaptionBurner {
    suspend fun export(
        context: Context,
        source: Uri,
        caption: String,
        startMs: Int,
        endMs: Int
    ): Uri = withContext(Dispatchers.IO) {
        val cleanCaption = caption.trim()
        require(cleanCaption.isNotEmpty()) { "Enter a caption before exporting." }
        require(cleanCaption.length <= 500) { "Caption is too long." }
        require(startMs >= 0 && endMs > startMs) { "Choose a valid trim range." }

        val styled = SpannableString(cleanCaption).apply {
            setSpan(ForegroundColorSpan(Color.WHITE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(BackgroundColorSpan(0xCC000000.toInt()), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val overlaySettings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(0f, -0.82f)
            .setBackgroundFrameAnchor(0f, -0.82f)
            .build()
        val textOverlay = TextOverlay.createStaticTextOverlay(styled, overlaySettings)
        val effects = Effects(emptyList(), listOf(OverlayEffect(listOf(textOverlay))))
        val clippedMedia = MediaItem.Builder()
            .setUri(source)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs.toLong())
                    .setEndPositionMs(endMs.toLong())
                    .build()
            )
            .build()
        val editedItem = EditedMediaItem.Builder(clippedMedia).setEffects(effects).build()
        val composition = Composition.Builder(
            androidx.media3.transformer.EditedMediaItemSequence.Builder(listOf(editedItem)).build()
        ).build()
        val output = File(context.cacheDir, "ultron_caption_${System.currentTimeMillis()}.mp4")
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
        val filename = "ULTRON_CAPTIONED_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ULTRON")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create captioned video.")
            try {
                resolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(source).use { input -> input.copyTo(output) }
                } ?: error("Could not write captioned video.")
                val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                resolver.update(uri, ready, null, null)
                return uri
            } catch (error: Throwable) {
                resolver.delete(uri, null, null)
                throw error
            }
        }
        val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "ULTRON")
        if (!directory.exists() && !directory.mkdirs()) error("Could not create export folder.")
        val target = File(directory, filename)
        FileInputStream(source).use { input -> target.outputStream().use { input.copyTo(it) } }
        return Uri.fromFile(target)
    }
}
