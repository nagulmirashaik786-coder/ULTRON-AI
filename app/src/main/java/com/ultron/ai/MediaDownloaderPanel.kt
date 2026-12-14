package com.ultron.ai

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DownloaderPanel = Color(0xFF111116)
private val DownloaderRed = Color(0xFFFF2038)
private val DownloaderMuted = Color(0xFF9B9298)
private val DownloaderWhite = Color(0xFFF5F3F4)

@Composable
fun MediaDownloaderPanel(context: Context, initialUrl: String? = null, onUrlLoaded: () -> Unit = {}) {
    var url by remember { mutableStateOf(initialUrl.orEmpty()) }\n    LaunchedEffect(initialUrl) {\n        if (!initialUrl.isNullOrBlank()) {\n            url = initialUrl\n            onUrlLoaded()\n        }\n    }
    var message by remember { mutableStateOf("Paste a direct media file URL to begin.") }
    var queued by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth()
            .background(DownloaderPanel, RoundedCornerShape(18.dp))
            .border(1.dp, Color(0xFF8D1425), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row {
            Icon(Icons.Default.Download, contentDescription = null, tint = DownloaderRed)
            Spacer(Modifier.width(8.dp))
            Text("MEDIA DOWNLOADER", color = DownloaderWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Download directly accessible videos, audio and images to Downloads/ULTRON.",
            color = DownloaderMuted,
            fontSize = 10.sp
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; queued = false },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("https://example.com/video.mp4", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = DownloaderMuted) },
            minLines = 2,
            maxLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DownloaderRed,
                unfocusedBorderColor = Color(0xFF49313A),
                focusedTextColor = DownloaderWhite,
                unfocusedTextColor = DownloaderWhite,
                cursorColor = DownloaderRed
            )
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                try {
                    val id = UltronMediaDownloader.enqueue(context, url)
                    message = "Download queued. Android will show progress and completion in notifications. ID: $id"
                    queued = true
                    Toast.makeText(context, "Download added to Android Downloads", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    message = error.message ?: "Could not start this download."
                    queued = false
                }
            },
            enabled = url.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = DownloaderRed),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("DOWNLOAD TO PHONE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(message, color = if (queued) Color(0xFF5FE0A0) else DownloaderMuted, fontSize = 10.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            "Note: Use a direct downloadable file link. A social-media post URL may not be a file link. ULTRON will not bypass DRM, private-account access, paywalls or download restrictions.",
            color = DownloaderMuted,
            fontSize = 9.sp
        )
    }
}
