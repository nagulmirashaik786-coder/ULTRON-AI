package com.ultron.ai.studio

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.ultron.studio.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Edits owner-supplied footage locally; source audio is preserved when present. */
class RawFootageEditor(private val context: Context) {
    suspend fun edit(sourcePath: String, prompt: String, format: VideoFormat): String = withContext(Dispatchers.IO) {
        val source = File(sourcePath)
        require(source.exists() && source.isFile && source.length() > 0L) { "Selected raw footage could not be found." }
        val outputDir = File(context.filesDir, "studio/edits")
        check(outputDir.exists() || outputDir.mkdirs()) { "Could not create the video edit folder." }
        val output = File(outputDir, "ultron_edit_${System.currentTimeMillis()}.mp4")
        val (width, height) = if (format == VideoFormat.SHORT) 1080 to 1920 else 1920 to 1080
        val style = prompt.lowercase()
        val grade = when {
            "vintage" in style || "retro" in style -> "eq=contrast=1.08:saturation=0.78:brightness=0.01"
            "bright" in style || "clean" in style -> "eq=contrast=1.04:saturation=1.08:brightness=0.035"
            "cinematic" in style || "dark" in style || "dramatic" in style -> "eq=contrast=1.13:saturation=1.16:brightness=-0.025"
            "black and white" in style || "monochrome" in style -> "hue=s=0,eq=contrast=1.1"
            else -> "eq=contrast=1.05:saturation=1.05"
        }
        val filter = "scale=$width:$height:force_original_aspect_ratio=increase,crop=$width:$height,fps=30,$grade,format=yuv420p"
        val command = "-y -i ${quote(source.absolutePath)} -map 0:v:0 -map '0:a?' -vf ${quote(filter)} -c:v mpeg4 -q:v 3 -c:a aac -b:a 160k -ar 44100 -movflags +faststart ${quote(output.absolutePath)}"
        val session = FFmpegKit.execute(command)
        if (!ReturnCode.isSuccess(session.getReturnCode())) {
            output.delete()
            throw IllegalStateException("Raw-footage edit failed: ${session.getFailStackTrace().orEmpty().take(500)}")
        }
        check(output.exists() && output.length() > 0L) { "The editor did not produce an MP4 file." }
        output.absolutePath
    }

    private fun quote(value: String) = "'${value.replace("'", "'\\''")}'"
}
