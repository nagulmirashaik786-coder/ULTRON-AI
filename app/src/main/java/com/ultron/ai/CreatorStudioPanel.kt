package com.ultron.ai

import android.content.Context
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private val StudioBackground = Color(0xFF111116)
private val StudioRed = Color(0xFFFF2038)
private val StudioMuted = Color(0xFF9B9298)
private val StudioWhite = Color(0xFFF5F3F4)

/** Local video import and preview. The selected media is not uploaded. */
@Composable
fun CreatorStudioPanel(context: Context) {
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var playing by remember { mutableStateOf(false) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    LaunchedEffect(selectedVideo, playing) {
        while (selectedVideo != null && playing) {
            videoView?.let { view ->
                if (view.duration > 0) durationMs = view.duration
                if (view.isPlaying) positionMs = view.currentPosition.coerceAtLeast(0)
            }
            delay(250)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        selectedVideo = uri
        playing = false
        positionMs = 0
        durationMs = 0
        videoView?.stopPlayback()
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some providers grant temporary access only.
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().background(StudioBackground, RoundedCornerShape(18.dp))
            .border(1.dp, Color(0xFF8D1425), RoundedCornerShape(18.dp)).padding(16.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Icon(Icons.Default.Movie, contentDescription = null, tint = StudioRed)
            Spacer(Modifier.width(8.dp))
            Text("CREATOR STUDIO", color = StudioWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text("Import raw footage and preview it locally on this phone.", color = StudioMuted, fontSize = 10.sp)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { picker.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = StudioRed),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Movie, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("SELECT RAW VIDEO", fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (selectedVideo == null) {
            Text("NO VIDEO SELECTED", color = StudioMuted, fontSize = 10.sp, modifier = Modifier.padding(vertical = 24.dp))
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(210.dp).background(Color.Black, RoundedCornerShape(10.dp)),
                factory = { viewContext ->
                    VideoView(viewContext).apply {
                        tag = selectedVideo.toString()
                        setVideoURI(selectedVideo)
                        setOnPreparedListener { player ->
                            durationMs = player.duration.coerceAtLeast(0)
                            if (playing) start()
                        }
                        setOnCompletionListener {
                            playing = false
                            positionMs = durationMs
                        }
                        videoView = this
                    }
                },
                update = { player ->
                    videoView = player
                    if (player.tag != selectedVideo.toString()) {
                        player.stopPlayback()
                        player.tag = selectedVideo.toString()
                        positionMs = 0
                        durationMs = 0
                        player.setVideoURI(selectedVideo)
                        player.setOnPreparedListener { media ->
                            durationMs = media.duration.coerceAtLeast(0)
                            if (playing) player.start()
                        }
                        player.setOnCompletionListener {
                            playing = false
                            positionMs = durationMs
                        }
                    }
                    if (playing && !player.isPlaying) player.start()
                    if (!playing && player.isPlaying) player.pause()
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatStudioTime(positionMs), color = StudioMuted, fontSize = 10.sp)
                Text(formatStudioTime(durationMs), color = StudioMuted, fontSize = 10.sp)
            }
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.coerceAtLeast(1).toFloat()),
                onValueChange = { value ->
                    positionMs = value.toInt()
                    videoView?.seekTo(positionMs)
                },
                valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                enabled = durationMs > 0,
                colors = SliderDefaults.colors(
                    thumbColor = StudioRed,
                    activeTrackColor = StudioRed,
                    inactiveTrackColor = Color(0xFF49313A)
                )
            )
            OutlinedButton(
                onClick = {
                    val player = videoView
                    if (playing) {
                        player?.pause()
                        playing = false
                    } else {
                        if (durationMs > 0 && positionMs >= durationMs) {
                            player?.seekTo(0)
                            positionMs = 0
                        }
                        playing = true
                        player?.start()
                    }
                }, modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioRed)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = StudioRed)
                Spacer(Modifier.width(6.dp))
                Text(if (playing) "PAUSE PREVIEW" else "PLAY PREVIEW", color = StudioWhite)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "TRIM, CLIP ARRANGEMENT, CAPTIONS, MUSIC, VOICE-OVER AND EXPORT ARE NEXT DEVELOPMENT STAGES.",
            color = StudioMuted, fontSize = 9.sp
        )
    }
}

private fun formatStudioTime(milliseconds: Int): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0) / 1000)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
