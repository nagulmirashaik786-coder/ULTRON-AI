package com.ultron.ai.studio

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.ultron.studio.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Locally joins owner-supplied clips in selection order and applies a consistent export grade. */
class RawFootageEditor(private val context: Context) {
    suspend fun edit(sourcePath: String, prompt: String, format: VideoFormat): String =
        edit(listOf(sourcePath), prompt, format)

    suspend fun edit(sourcePaths: List<String>, prompt: String, format: VideoFormat): String = withContext(Dispatchers.IO) {
        require(sourcePaths.isNotEmpty()) { "Choose at least one video clip." }
        val sources = sourcePaths.mapIndexed { index, path ->
            File(path).also { file ->
                require(file.exists() && file.isFile && file.length() > 0L) { "Selected clip ${index + 1} could not be found." }
            }
        }
        val outputDir = File(context.filesDir, "studio/edits")
        check(outputDir.exists() || outputDir.mkdirs()) { "Could not create the video edit folder." }
        val output = File(outputDir, "ultron_edit_${System.currentTimeMillis()}.mp4")
        val (width, height) = if (format == VideoFormat.SHORT) 1080 to 1920 else 1920 to 1080
        val style = prompt.lowercase()
        val grade = when {
            "black and white" in style || "monochrome" in style -> "hue=s=0,eq=contrast=1.1"
            "vintage" in style || "retro" in style -> "eq=contrast=1.08:saturation=0.78:brightness=0.01"
            "bright" in style || "clean" in style -> "eq=contrast=1.04:saturation=1.08:brightness=0.035"
            "cinematic" in style || "dark" in style || "dramatic" in style -> "eq=contrast=1.13:saturation=1.16:brightness=-0.025"
            else -> "eq=contrast=1.05:saturation=1.05"
        }
        val command = buildString {
            append("-y ")
            sources.forEach { append("-i ${quote(it.absolutePath)} ") }
            val filters = mutableListOf<String>()
            sources.indices.forEach { index ->
                filters += "[$index:v:0]scale=$width:$height:force_original_aspect_ratio=increase,crop=$width:$height,fps=30,$grade,setsar=1,format=yuv420p,setpts=PTS-STARTPTS[v$index]"
                filters += "[$index:a:0]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,asetpts=PTS-STARTPTS[a$index]"
            }
            val concatInputs = sources.indices.joinToString("") { "[v$it][a$it]" }
            filters += "${concatInputs}concat=n=${sources.size}:v=1:a=1[vout][aout]"
            append("-filter_complex ${quote(filters.joinToString(";"))} ")
            append("-map [vout] -map [aout] -c:v mpeg4 -q:v 3 -c:a aac -b:a 160k -ar 44100 -movflags +faststart ${quote(output.absolutePath)}")
        }
        val session = FFmpegKit.execute(command)
        if (!ReturnCode.isSuccess(session.getReturnCode())) {
            output.delete()
            throw IllegalStateException("Multi-clip edit failed. Check that every selected clip contains an audio track. " +
                session.getFailStackTrace().orEmpty().take(500))
        }
        check(output.exists() && output.length() > 0L) { "The editor did not produce an MP4 file." }
        output.absolutePath
    }

    private fun quote(value: String) = "'${value.replace("'", "'\\''")}'"
}
