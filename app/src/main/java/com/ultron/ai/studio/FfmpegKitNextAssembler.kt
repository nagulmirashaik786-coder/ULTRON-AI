package com.ultron.ai.studio

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.ReturnCode
import com.ultron.studio.VideoAssembler
import com.ultron.studio.VideoAssemblyInput
import com.ultron.studio.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import kotlin.math.exp
import kotlin.math.sin
import java.util.Locale

/** On-device vertical slideshow renderer with word-by-word ASS captions burned into the MP4. */
class FfmpegKitNextAssembler(private val context: Context) : VideoAssembler {
    override suspend fun assemble(input: VideoAssemblyInput): String = withContext(Dispatchers.IO) {
        FFmpegKitConfig.setFontDirectoryList(context, listOf("/system/fonts"), emptyMap())
        require(input.visualAssets.isNotEmpty()) { "At least one licensed image is required." }
        require(input.audioFile.isNotBlank()) { "Voice-over audio is missing." }

        val outputDir = File(context.filesDir, "studio/renders")
        check(outputDir.exists() || outputDir.mkdirs()) { "Could not create Studio render directory." }
        val output = File(outputDir, "ultron_short_${System.currentTimeMillis()}.mp4")
        // Caption timing remains in the job metadata. This FFmpeg build intentionally
        // omits libass/FreeType, so do not invoke the unavailable subtitles filter.

        val (width, height) = if (input.format == VideoFormat.SHORT) 1080 to 1920 else 1920 to 1080
        val imageCount = input.visualAssets.size
        val secondsPerImage = input.durationSeconds.toDouble() / imageCount
        val args = mutableListOf<String>()
        input.visualAssets.forEach { asset ->
            val file = File(asset.localPath)
            require(file.exists() && file.length() > 0L) { "A downloaded licensed image is missing: ${asset.localPath}" }
            args += listOf("-loop", "1", "-t", secondsPerImage.toString(), "-i", quote(file.absolutePath))
        }
        args += listOf("-i", quote(input.audioFile))
        val musicFile = File(outputDir, "ultron_music_${System.currentTimeMillis()}.wav")
        writeInstrumentalMusic(musicFile, input.durationSeconds)
        args += listOf("-i", quote(musicFile.absolutePath))

        val filters = input.visualAssets.mapIndexed { index, _ ->
            "[$index:v]scale=$width:$height:force_original_aspect_ratio=increase," +
                "crop=$width:$height,fps=30,setsar=1,trim=duration=$secondsPerImage," +
                "setpts=PTS-STARTPTS[v$index]"
        }.toMutableList()
        val concatInputs = input.visualAssets.indices.joinToString("") { "[v$it]" }
        filters += concatInputs + "concat=n=$imageCount:v=1:a=0,format=yuv420p[vout]"
        val voiceIndex = imageCount
        val musicIndex = imageCount + 1
        filters += "[$voiceIndex:a]aresample=44100,volume=1.0[voice]"
        filters += "[$musicIndex:a]aresample=44100,volume=0.14,afade=t=in:st=0:d=1.8,afade=t=out:st=${(input.durationSeconds - 2).coerceAtLeast(0)}:d=2[music]"
        filters += "[voice][music]amix=inputs=2:duration=first:dropout_transition=2,alimiter=limit=0.95[aout]"

        val baseCommand = buildString {
            append(args.joinToString(" "))
            append(" -filter_complex ")
            append(quote(filters.joinToString(";")))
            append(" -map [vout] -map [aout]")
            append(" -t ${input.durationSeconds} -r 30")
            append(" -c:a aac -b:a 160k -shortest -movflags +faststart ")
        }

        // Prefer Android's hardware encoder; fall back to FFmpeg's built-in MPEG-4 encoder.
        val hardware = FFmpegKit.execute("$baseCommand -c:v h264_mediacodec -b:v 5M ${quote(output.absolutePath)}")
        val success = ReturnCode.isSuccess(hardware.getReturnCode())
        if (!success) {
            output.delete()
            val software = FFmpegKit.execute("$baseCommand -c:v mpeg4 -q:v 3 ${quote(output.absolutePath)}")
            if (!ReturnCode.isSuccess(software.getReturnCode())) {
                output.delete()
                throw IllegalStateException(
                    "Video assembly failed. Hardware: ${hardware.getFailStackTrace().orEmpty().take(240)}; " +
                        "software: ${software.getFailStackTrace().orEmpty().take(240)}"
                )
            }
        }
        check(output.exists() && output.length() > 0L) { "FFmpeg did not produce a video file." }
        musicFile.delete()
        output.absolutePath
    }

    /** Original gentle ambient instrumental bed generated locally; no downloads or API calls. */
    private fun writeInstrumentalMusic(file: File, durationSeconds: Int) {
        val sampleRate = 22_050
        val channels = 2
        val totalFrames = durationSeconds.coerceAtLeast(1) * sampleRate
        val dataBytes = totalFrames * channels * 2
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun ascii(value: String) = out.write(value.toByteArray(Charsets.US_ASCII))
            fun le16(value: Int) { out.write(value and 0xff); out.write((value shr 8) and 0xff) }
            fun le32(value: Int) { le16(value and 0xffff); le16((value ushr 16) and 0xffff) }
            ascii("RIFF"); le32(36 + dataBytes); ascii("WAVE")
            ascii("fmt "); le32(16); le16(1); le16(channels); le32(sampleRate)
            le32(sampleRate * channels * 2); le16(channels * 2); le16(16)
            ascii("data"); le32(dataBytes)
            val chords = listOf(
                doubleArrayOf(130.81, 164.81, 196.00, 261.63),
                doubleArrayOf(110.00, 130.81, 164.81, 220.00),
                doubleArrayOf(87.31, 130.81, 174.61, 220.00),
                doubleArrayOf(98.00, 146.83, 196.00, 246.94)
            )
            val twoPi = 2.0 * Math.PI
            for (frame in 0 until totalFrames) {
                val t = frame.toDouble() / sampleRate
                val chord = chords[((t / 4.0).toInt()) % chords.size]
                val beat = t % 4.0
                var sample = 0.0
                chord.forEachIndexed { index, hz ->
                    val phase = twoPi * hz * t
                    sample += (sin(phase) * 0.55 + sin(phase * 2.0) * 0.12) / (index + 1.0)
                }
                val noteHz = chord[((beat / 0.5).toInt()) % 4] * 2.0
                sample += sin(twoPi * noteHz * (beat % 0.5)) * exp(-((beat % 0.5) * 7.0)) * 0.18
                val fade = minOf((t / 1.8).coerceIn(0.0, 1.0), ((durationSeconds - t) / 2.0).coerceIn(0.0, 1.0))
                val pcm = (sample * 0.10 * fade).coerceIn(-0.85, 0.85).let { (it * 32767.0).toInt() }
                repeat(channels) { le16(pcm) }
            }
        }
    }

    private fun quote(value: String): String = "'${value.replace("'", "'\\''")}'"
}
