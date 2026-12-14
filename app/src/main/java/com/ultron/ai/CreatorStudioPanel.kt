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

private val StudioBackground = Color(0xFF111116)
private val StudioRed = Color(0xFFFF2038)
private val StudioMuted = Color(0xFF9B9298)
private val StudioWhite = Color(0xFFF5F3F4)

/** Local video import and preview. The selected media is not uploaded. */
@Composable
fun CreatorStudioPanel(context: Context) {
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var playing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        selectedVideo = uri
        playing = false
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
                        setOnPreparedListener { if (playing) start() }
                    }
                },
                update = { videoView ->
                    if (videoView.tag != selectedVideo.toString()) {
                        videoView.tag = selectedVideo.toString()
                        videoView.setVideoURI(selectedVideo)
                        videoView.setOnPreparedListener { if (playing) videoView.start() }
                    }
                    if (playing && !videoView.isPlaying) videoView.start()
                    if (!playing && videoView.isPlaying) videoView.pause()
                }
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { playing = !playing }, modifier = Modifier.fillMaxWidth(),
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
