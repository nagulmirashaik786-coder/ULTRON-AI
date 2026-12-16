package com.ultron.ai

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer

/** Creates a trimmed MP4 from a local video URI and saves it to Movies/IGRIS. */
object UltronVideoTrimmer {
    suspend fun trimAndExport(context: Context, source: Uri, startMs: Int, endMs: Int): Result<Uri?> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(startMs >= 0 && endMs > startMs) { "Choose a valid trim range." }
                val temp = File.createTempFile("ultron_trim_", ".mp4", context.cacheDir)
                var muxer: MediaMuxer? = null
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, source, null)
                    val trackMap = mutableMapOf<Int, Int>()
                    var maxBuffer = 1024 * 1024
                    for (index in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(index)
                        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                            if (muxer == null) muxer = MediaMuxer(temp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                            trackMap[index] = muxer!!.addTrack(format)
                            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                                maxBuffer = maxOf(maxBuffer, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                            }
                            extractor.selectTrack(index)
                        }
                    }
                    val activeMuxer = muxer ?: error("No supported audio or video tracks found.")
                    require(trackMap.keys.any { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }) {
                        "The selected file has no supported video track."
                    }
                    activeMuxer.start()
                    val buffer = ByteBuffer.allocateDirect(maxBuffer.coerceAtMost(16 * 1024 * 1024))
                    val info = MediaCodec.BufferInfo()
                    val startUs = startMs.toLong() * 1000L
                    val endUs = endMs.toLong() * 1000L
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_NEXT_SYNC)
                    var wroteSamples = 0
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        val timeUs = extractor.sampleTime
                        if (timeUs < 0 || timeUs >= endUs) break
                        if (timeUs >= startUs) {
                            info.offset = 0
                            info.size = size
                            info.presentationTimeUs = timeUs - startUs
                            info.flags = extractor.sampleFlags
                            val outputTrack = trackMap[extractor.sampleTrackIndex] ?: error("Unsupported media track.")
                            activeMuxer.writeSampleData(outputTrack, buffer, info)
                            wroteSamples++
                        }
                        if (!extractor.advance()) break
                    }
                    require(wroteSamples > 0) { "No media samples found in this trim range." }
                    activeMuxer.stop()
                    activeMuxer.release()
                    muxer = null
                    check(temp.isFile && temp.length() > 0L) {
                        "The video trimmer did not produce a valid MP4 file."
                    }
                    val displayName = "IGRIS_${System.currentTimeMillis()}.mp4"
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/IGRIS")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                        val resolver = context.contentResolver
                        val outputUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                            ?: error("Could not create the exported video.")
                        try {
                            resolver.openOutputStream(outputUri)?.use { output ->
                                FileInputStream(temp).use { input ->
                                    input.copyTo(output)
                                    output.flush()
                                }
                            } ?: error("Could not write the exported video.")
                            check(temp.length() > 0L) { "The exported video is empty." }
                            verifyStoredBytes(resolver, outputUri, temp.length())
                            values.clear()
                            values.put(MediaStore.Video.Media.IS_PENDING, 0)
                            check(resolver.update(outputUri, values, null, null) > 0) {
                                "Could not publish the exported video to Movies."
                            }
                            outputUri
                        } catch (error: Throwable) {
                            resolver.delete(outputUri, null, null)
                            throw error
                        }
                    } else {
                        val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "IGRIS")
                        if (!directory.exists() && !directory.mkdirs()) error("Could not create the export folder.")
                        val output = File(directory, displayName)
                        try {
                            FileInputStream(temp).use { input ->
                                FileOutputStream(output).use { stream ->
                                    input.copyTo(stream)
                                    stream.flush()
                                }
                            }
                            check(output.isFile && output.length() == temp.length()) {
                                "The exported video could not be saved completely."
                            }
                            Uri.fromFile(output)
                        } catch (error: Throwable) {
                            output.delete()
                            throw error
                        }
                    }
                } finally {
                    try { muxer?.stop() } catch (_: Exception) { }
                    muxer?.release()
                    extractor.release()
                    temp.delete()
                }
            }
        }.onFailure { error ->
            if (error is CancellationException) throw error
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
    } ?: error("Could not verify the exported video in Movies.")
    check(actualBytes == expectedBytes) {
        "The exported video was not saved completely."
    }
}
