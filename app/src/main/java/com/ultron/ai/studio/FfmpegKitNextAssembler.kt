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
import java.util.Locale

/** On-device vertical slideshow renderer with word-by-word ASS captions burned into the MP4. */
class FfmpegKitNextAssembler(private val context: Context) : VideoAssembler {
    override suspend fun assemble(input: VideoAssemblyInput): String = withContext(Dispatchers.IO) {
        FFmpegKitConfig.setFontDirectoryList(context, listOf("/system/fonts"), emptyMap())
        require(input.visualAssets.isNotEmpty()) { "At least one licensed image is required." }
        require(input.audioFile.isNotBlank()) { "Voice-over audio is missing." }
        require(input.captions.isNotEmpty()) { "Word-level captions are missing." }

        val outputDir = File(context.filesDir, "studio/renders")
        check(outputDir.exists() || outputDir.mkdirs()) { "Could not create Studio render directory." }
        val output = File(outputDir, "ultron_short_${System.currentTimeMillis()}.mp4")
        val assFile = File(outputDir, "captions_${System.currentTimeMillis()}.ass")
        assFile.writeText(buildAss(input), Charsets.UTF_8)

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

        val filters = input.visualAssets.mapIndexed { index, _ ->
            "[$index:v]scale=$width:$height:force_original_aspect_ratio=increase," +
                "crop=$width:$height,fps=30,setsar=1,trim=duration=$secondsPerImage," +
                "setpts=PTS-STARTPTS[v$index]"
        }.toMutableList()
        val concatInputs = input.visualAssets.indices.joinToString("") { "[v$it]" }
        val subtitlePath = assFile.absolutePath
            .replace("\\", "\\\\")
            .replace(":", "\\:")
            .replace("'", "\\'")
        filters += concatInputs + "concat=n=$imageCount:v=1:a=0,subtitles=$subtitlePath,format=yuv420p[vout]"

        val audioIndex = imageCount
        val baseCommand = buildString {
            append(args.joinToString(" "))
            append(" -filter_complex ")
            append(quote(filters.joinToString(";")))
            append(" -map [vout] -map $audioIndex:a:0")
            append(" -t ${input.durationSeconds} -r 30")
            append(" -c:a aac -b:a 160k -shortest -movflags +faststart ")
        }

        // Prefer Android's hardware encoder; fall back to FFmpeg's built-in MPEG-4 encoder.
        val hardware = FFmpegKit.execute("$baseCommand -c:v h264_mediacodec -b:v 5M ${quote(output.absolutePath)}")
        val success = ReturnCode.isSuccess(hardware.returnCode)
        if (!success) {
            output.delete()
            val software = FFmpegKit.execute("$baseCommand -c:v mpeg4 -q:v 3 ${quote(output.absolutePath)}")
            if (!ReturnCode.isSuccess(software.returnCode)) {
                output.delete()
                throw IllegalStateException(
                    "Video assembly failed. Hardware: ${hardware.failStackTrace.orEmpty().take(240)}; " +
                        "software: ${software.failStackTrace.orEmpty().take(240)}"
                )
            }
        }
        check(output.exists() && output.length() > 0L) { "FFmpeg did not produce a video file." }
        assFile.delete()
        output.absolutePath
    }

    private fun buildAss(input: VideoAssemblyInput): String {
        val words = input.captions
        val events = words.mapIndexed { activeIndex, active ->
            val phrase = words.mapIndexed { index, word ->
                val safe = escapeAss(word.text)
                if (index == activeIndex) "{\\c&H0000FFFF&}$safe{\\c&H00FFFFFF&}" else safe
            }.joinToString(" ")
            "Dialogue: 0,${assTime(active.startMillis)},${assTime(active.endMillis)},Default,,0,0,0,,{\\an2}$phrase"
        }
        return """
            [Script Info]
            ScriptType: v4.00+
            PlayResX: ${if (input.format == VideoFormat.SHORT) 1080 else 1920}
            PlayResY: ${if (input.format == VideoFormat.SHORT) 1920 else 1080}
            ScaledBorderAndShadow: yes
            WrapStyle: 2

            [V4+ Styles]
            Format: Name,Fontname,Fontsize,PrimaryColour,SecondaryColour,OutlineColour,BackColour,Bold,Italic,Underline,StrikeOut,ScaleX,ScaleY,Spacing,Angle,BorderStyle,Outline,Shadow,Alignment,MarginL,MarginR,MarginV,Encoding
            Style: Default,Roboto,58,&H00FFFFFF,&H0000FFFF,&H00101010,&H80000000,-1,0,0,0,100,100,0,0,1,4,2,2,70,70,180,1

            [Events]
            Format: Layer,Start,End,Style,Name,MarginL,MarginR,MarginV,Effect,Text
            ${events.joinToString("\n")}
        """.trimIndent()
    }

    private fun assTime(milliseconds: Long): String {
        val safe = milliseconds.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe / 60_000L) % 60L
        val seconds = (safe / 1_000L) % 60L
        val centiseconds = (safe % 1_000L) / 10L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds)
    }

    private fun escapeAss(value: String): String =
        value.replace("\\", "\\\\").replace("{", "\\{").replace("}", "\\}")

    private fun quote(value: String): String = "'${value.replace("'", "'\\''")}'"
}
