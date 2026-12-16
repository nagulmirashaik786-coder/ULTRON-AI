package com.ultron.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val StudioBackground = Color(0xFF111116)
private val StudioRed = Color(0xFF2F80FF)
private val StudioMuted = Color(0xFF9B9298)
private val StudioWhite = Color(0xFFF5F3F4)

/** Local video import and preview. The selected media is not uploaded. */
@Composable
fun CreatorStudioPanel(context: Context) {
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    val clipQueue = remember { mutableStateListOf<Uri>() }
    val clipDurations = remember { mutableStateMapOf<Uri, Long>() }
    val clipTrimStarts = remember { mutableStateMapOf<Uri, Long>() }
    val clipTrimEnds = remember { mutableStateMapOf<Uri, Long>() }
    var clipQueueMessage by remember { mutableStateOf("") }
    var multiClipExporting by remember { mutableStateOf(false) }
    var multiClipExportMessage by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    var trimStartMs by remember { mutableIntStateOf(0) }
    var trimEndMs by remember { mutableIntStateOf(0) }
    var exporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }
    var captionText by remember { mutableStateOf("") }
    var subtitleMessage by remember { mutableStateOf("") }
    var subtitleExporting by remember { mutableStateOf(false) }
    var captionExporting by remember { mutableStateOf(false) }
    var captionExportMessage by remember { mutableStateOf("") }
    var timedSrt by remember { mutableStateOf("1\n00:00:00,000 --> 00:00:02,500\nYour first caption\n\n2\n00:00:02,500 --> 00:00:05,000\nYour next caption") }
    var selectedMusic by remember { mutableStateOf<Uri?>(null) }
    var musicExporting by remember { mutableStateOf(false) }
    var musicMessage by remember { mutableStateOf("") }
    var originalAudioVolume by remember { mutableFloatStateOf(1f) }
    var musicVolume by remember { mutableFloatStateOf(0.35f) }
    var voiceVolume by remember { mutableFloatStateOf(1f) }
    var voiceOffsetMs by remember { mutableIntStateOf(0) }
    var voiceRecording by remember { mutableStateOf(false) }
    var voiceUri by remember { mutableStateOf<Uri?>(null) }
    var voiceMessage by remember { mutableStateOf("") }
    var voicePreviewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val exportInProgress = exporting || musicExporting || multiClipExporting || captionExporting || subtitleExporting
    val voiceRecorder = remember { UltronVoiceRecorder(context) }
    val voicePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching { voiceUri = voiceRecorder.start(); voiceRecording = true; voiceMessage = "Recording voice-over…" }
                .onFailure { voiceMessage = it.message ?: "Could not start recording." }
        } else voiceMessage = "Microphone permission is required to record a voice-over."
    }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoView?.stopPlayback() }
            videoView = null
            playing = false
            runCatching { voiceRecorder.cancel() }
            runCatching { voicePreviewPlayer?.release() }
            voicePreviewPlayer = null
        }
    }
    LaunchedEffect(selectedVideo, playing) {
        while (selectedVideo != null && playing) {
            videoView?.let { view ->
                if (view.duration > 0) durationMs = view.duration
                if (view.isPlaying) positionMs = view.currentPosition.coerceAtLeast(0)
            }
            delay(250)
        }
    }
    val multiClipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val added = uris.filterNot { it in clipQueue }
        clipQueue.addAll(added)
        added.forEach { uri ->
            clipTrimStarts[uri] = 0L
            scope.launch {
                val durationResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(context, uri)
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull()?.takeIf { it > 0L }
                                ?: error("The selected file does not contain a readable video duration.")
                        } finally {
                            retriever.release()
                        }
                    }
                }
                if (uri in clipQueue) {
                    durationResult.onSuccess { duration ->
                        clipDurations[uri] = duration
                        clipTrimEnds[uri] = duration
                    }.onFailure {
                        clipDurations[uri] = -1L
                        clipQueueMessage = "Could not read this video. Remove it and choose another supported file."
                    }
                }
            }
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: SecurityException) { /* Provider may grant temporary access only. */ }
        }
        clipQueueMessage = if (added.isEmpty()) "No new clips added." else "${added.size} clip(s) added to the export queue."
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        selectedVideo = uri
        playing = false
        positionMs = 0
        durationMs = 0
        trimStartMs = 0
        trimEndMs = 0
        exportMessage = ""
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
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        selectedMusic = uri
        musicMessage = ""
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
            .border(1.dp, Color(0xFF174EA6), RoundedCornerShape(18.dp)).padding(16.dp)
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
            onClick = { picker.launch(arrayOf("video/*")) }, enabled = !exportInProgress, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = StudioRed),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Movie, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("SELECT RAW VIDEO", fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("MULTI-CLIP QUEUE", color = StudioWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { multiClipPicker.launch(arrayOf("video/*")) }, enabled = !exportInProgress, modifier = Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, StudioRed)) {
            Text("ADD MULTIPLE CLIPS", color = StudioWhite)
        }
        if (clipQueue.isNotEmpty()) {
            clipQueue.forEachIndexed { index, uri ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}. ${uri.lastPathSegment ?: "Video clip"}", color = StudioMuted, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = { if (index > 0) { val item = clipQueue.removeAt(index); clipQueue.add(index - 1, item) } }, enabled = !exportInProgress) { Text("↑", color = StudioWhite) }
                    TextButton(onClick = { if (index < clipQueue.lastIndex) { val item = clipQueue.removeAt(index); clipQueue.add(index + 1, item) } }, enabled = !exportInProgress) { Text("↓", color = StudioWhite) }
                    TextButton(onClick = {
                        clipQueue.removeAt(index)
                        clipDurations.remove(uri); clipTrimStarts.remove(uri); clipTrimEnds.remove(uri)
                    }, enabled = !exportInProgress) { Text("×", color = StudioRed) }
                }
                val clipDuration = clipDurations[uri] ?: 0L
                val start = clipTrimStarts[uri] ?: 0L
                val end = clipTrimEnds[uri] ?: clipDuration
                if (clipDuration > 0L) {
                    Text("TRIM ${formatStudioTime(start.toInt())} – ${formatStudioTime(end.toInt())} / ${formatStudioTime(clipDuration.toInt())}", color = StudioMuted, fontSize = 9.sp)
                    Text("START", color = StudioMuted, fontSize = 9.sp)
                    Slider(value = start.toFloat().coerceIn(0f, clipDuration.toFloat()), onValueChange = { value ->
                        clipTrimStarts[uri] = value.toLong().coerceAtMost((end - 500L).coerceAtLeast(0L))
                    }, valueRange = 0f..clipDuration.toFloat(), enabled = !exportInProgress, colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed))
                    Text("END", color = StudioMuted, fontSize = 9.sp)
                    Slider(value = end.toFloat().coerceIn(0f, clipDuration.toFloat()), onValueChange = { value ->
                        clipTrimEnds[uri] = value.toLong().coerceAtLeast((start + 500L).coerceAtMost(clipDuration))
                    }, valueRange = 0f..clipDuration.toFloat(), enabled = !exportInProgress, colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed))
                } else if (clipDuration < 0L) {
                    Text("Could not read this video. Remove it and select a supported file.", color = Color(0xFFFF8A80), fontSize = 9.sp)
                } else {
                    Text("Reading clip duration…", color = StudioMuted, fontSize = 9.sp)
                }
            }
            val timelineSelections = clipQueue.mapNotNull { uri ->
                val duration = clipDurations[uri] ?: 0L
                val start = clipTrimStarts[uri] ?: 0L
                val end = clipTrimEnds[uri] ?: duration
                if (duration > 0L && runCatching { StudioClipTimeline.validateTrim(duration, start, end) }.isSuccess)
                    StudioClipSelection(uri, start, end, duration) else null
            }
            if (timelineSelections.size == clipQueue.size && timelineSelections.isNotEmpty()) {
                val totalDuration = StudioClipTimeline.trimmedDuration(timelineSelections.map { StudioClipTrim(it.uri.toString(), it.startMs, it.endMs) })
                val starts = StudioClipTimeline.trimmedStartTimes(timelineSelections.map { StudioClipTrim(it.uri.toString(), it.startMs, it.endMs) })
                Text(
                    "EDIT TIMELINE  •  ${timelineSelections.size} CLIPS  •  TOTAL ${formatStudioTime(totalDuration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())}",
                    color = StudioRed, fontSize = 10.sp, fontWeight = FontWeight.Bold
                )
                timelineSelections.forEachIndexed { timelineIndex, clip ->
                    val segmentEnd = starts[timelineIndex] + (clip.endMs - clip.startMs)
                    Text(
                        "${timelineIndex + 1}. ${formatStudioTime(starts[timelineIndex].coerceAtMost(Int.MAX_VALUE.toLong()).toInt())} – ${formatStudioTime(segmentEnd.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())}",
                        color = StudioMuted, fontSize = 9.sp
                    )
                }
            }
            TextButton(onClick = { clipQueue.clear(); clipDurations.clear(); clipTrimStarts.clear(); clipTrimEnds.clear(); clipQueueMessage = "Clip queue cleared." }, enabled = !exportInProgress) { Text("CLEAR QUEUE", color = StudioRed) }
        } else {
            Text("No clips queued yet.", color = StudioMuted, fontSize = 10.sp)
        }
        if (clipQueueMessage.isNotBlank()) Text(clipQueueMessage, color = StudioMuted, fontSize = 10.sp)
        Button(
            onClick = {
                val clips = clipQueue.mapNotNull { uri ->
                    val duration = clipDurations[uri] ?: 0L
                    val start = clipTrimStarts[uri] ?: 0L
                    val end = clipTrimEnds[uri] ?: duration
                    if (duration > 0L && runCatching { StudioClipTimeline.validateTrim(duration, start, end) }.isSuccess)
                        StudioClipSelection(uri, start, end, duration) else null
                }
                if (clips.isNotEmpty() && clips.size == clipQueue.size && !multiClipExporting) {
                    scope.launch {
                        multiClipExporting = true
                        multiClipExportMessage = "Combining ${clips.size} clips in queue order…"
                        try {
                            UltronMultiClipExporter.export(context, clips)
                            multiClipExportMessage = "Combined MP4 saved to Movies/IGRIS."
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (error: Throwable) {
                            multiClipExportMessage = error.message ?: "Combined export failed. Check that every clip is readable."
                        } finally {
                            multiClipExporting = false
                        }
                    }
                }
            },
            enabled = clipQueue.isNotEmpty() && clipQueue.all { uri ->
                val duration = clipDurations[uri] ?: 0L
                duration > 0L && runCatching { StudioClipTimeline.validateTrim(duration, clipTrimStarts[uri] ?: 0L, clipTrimEnds[uri] ?: duration) }.isSuccess
            } && !exportInProgress,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = StudioRed)
        ) {
            Text(if (multiClipExporting) "COMBINING CLIPS…" else "EXPORT QUEUE AS ONE MP4", fontWeight = FontWeight.Bold)
        }
        if (multiClipExportMessage.isNotBlank()) {
            Text(multiClipExportMessage, color = StudioMuted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (selectedVideo == null) {
            Text("NO VIDEO SELECTED", color = StudioMuted, fontSize = 10.sp, modifier = Modifier.padding(vertical = 24.dp))
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val previewHeight = (maxWidth * (9f / 16f)).coerceIn(160.dp, 360.dp)
                Box(
                    Modifier.fillMaxWidth().height(previewHeight)
                        .background(Color.Black, RoundedCornerShape(10.dp))
                ) {
                AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    VideoView(viewContext).apply {
                        tag = selectedVideo.toString()
                        setVideoURI(selectedVideo)
                        setOnPreparedListener { player ->
                            durationMs = player.duration.coerceAtLeast(0)
                            trimEndMs = durationMs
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
                            trimEndMs = durationMs
                            if (playing) player.start()
                        }
                        player.setOnCompletionListener {
                            playing = false
                            positionMs = durationMs
                        }
                    }
                    if (playing && !player.isPlaying) player.start()
                    if (!playing && player.isPlaying) player.pause()
                },
                onRelease = { player ->
                    runCatching { player.stopPlayback() }
                    if (videoView === player) videoView = null
                    playing = false
                }
                )
                if (captionText.isNotBlank()) {
                    Text(
                        captionText,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
                }
            }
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
                    inactiveTrackColor = Color(0xFF243B5B)
                )
            )
            Spacer(Modifier.height(14.dp))
            Text("CAPTION PREVIEW", color = StudioWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = captionText,
                onValueChange = { captionText = it.take(500) },
                enabled = !exportInProgress,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Type your video caption…") },
                minLines = 2,
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = StudioWhite,
                    unfocusedTextColor = StudioWhite,
                    focusedBorderColor = StudioRed,
                    unfocusedBorderColor = Color(0xFF243B5B),
                    cursorColor = StudioRed
                )
            )
            OutlinedButton(
                onClick = {
                    if (!subtitleExporting && !exportInProgress) {
                        scope.launch {
                            subtitleExporting = true
                            subtitleMessage = "Exporting subtitle file…"
                            try {
                                val saved = withContext(Dispatchers.IO) {
                                    saveStudioSubtitle(context, captionText, trimStartMs, trimEndMs)
                                }
                                subtitleMessage = "SRT saved: $saved"
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Throwable) {
                                subtitleMessage = error.message ?: "Subtitle export failed."
                            } finally {
                                subtitleExporting = false
                            }
                        }
                    }
                },
                enabled = captionText.isNotBlank() && trimEndMs > trimStartMs && !exportInProgress && !subtitleExporting,
                modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioRed)
            ) { Text("EXPORT SRT SUBTITLE", color = StudioWhite, fontWeight = FontWeight.Bold) }
            if (subtitleMessage.isNotBlank()) {
                Text(subtitleMessage, color = StudioMuted, fontSize = 10.sp)
            }
            Text("TIMED CAPTIONS (SRT)", color = StudioWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("Edit timestamps and caption lines. Times start at the beginning of the trimmed export.", color = StudioMuted, fontSize = 10.sp)
            OutlinedTextField(
                value = timedSrt,
                onValueChange = { timedSrt = it.take(12000) },
                enabled = !exportInProgress,
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                maxLines = 9,
                placeholder = { Text("00:00:00,000 --> 00:00:02,000\nYour caption") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = StudioWhite,
                    unfocusedTextColor = StudioWhite,
                    focusedBorderColor = StudioRed,
                    unfocusedBorderColor = Color(0xFF243B5B),
                    cursorColor = StudioRed
                )
            )
            Button(
                onClick = {
                    val source = selectedVideo
                    if (source != null && !captionExporting && trimEndMs > trimStartMs) {
                        scope.launch {
                            captionExporting = true
                            captionExportMessage = "Rendering timestamped captions into video…"
                            try {
                                UltronCaptionBurner.export(context, source, timedSrt, trimStartMs, trimEndMs)
                                captionExportMessage = "Timed-caption MP4 saved to Movies/IGRIS."
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Throwable) {
                                captionExportMessage = error.message ?: "Caption rendering failed. Try another video."
                            } finally {
                                captionExporting = false
                            }
                        }
                    }
                },
                enabled = timedSrt.isNotBlank() && durationMs > 1000 &&
                    trimEndMs > trimStartMs && !exportInProgress && !voiceRecording,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = StudioRed)
            ) {
                Text(if (captionExporting) "RENDERING CAPTIONS…" else "EXPORT VIDEO WITH TIMED CAPTIONS", fontWeight = FontWeight.Bold)
            }
            if (captionExportMessage.isNotBlank()) {
                Text(captionExportMessage, color = StudioMuted, fontSize = 10.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("VOICE-OVER RECORDING", color = StudioWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("Record narration with the phone microphone. The recording stays in this app until export.", color = StudioMuted, fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (voiceRecording) {
                            runCatching { voiceUri = voiceRecorder.stop(); voiceRecording = false; voiceMessage = "Voice-over recorded. Preview it before export." }
                                .onFailure { voiceRecording = false; voiceMessage = it.message ?: "Could not finish recording." }
                        } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            runCatching { voiceUri = voiceRecorder.start(); voiceRecording = true; voiceMessage = "Recording voice-over…" }
                                .onFailure { voiceMessage = it.message ?: "Could not start recording." }
                        } else voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !exportInProgress,
                    colors = ButtonDefaults.buttonColors(containerColor = if (voiceRecording) Color(0xFF174EA6) else StudioRed)
                ) { Text(if (voiceRecording) "STOP RECORDING" else "RECORD VOICE") }
                OutlinedButton(
                    onClick = {
                        val uri = voiceUri
                        if (uri != null && !voiceRecording) {
                            runCatching {
                                voicePreviewPlayer?.release()
                                MediaPlayer.create(context, uri)?.also { player ->
                                    voicePreviewPlayer = player
                                    player.setOnCompletionListener { it.release(); if (voicePreviewPlayer === it) voicePreviewPlayer = null }
                                    player.start()
                                } ?: error("Could not preview this recording.")
                                voiceMessage = "Playing voice-over preview."
                            }.onFailure { voiceMessage = it.message ?: "Preview failed." }
                        }
                    },
                    enabled = voiceUri != null && !voiceRecording && !exportInProgress,
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioRed)
                ) { Text("PREVIEW", color = StudioWhite) }
            }
            if (voiceUri != null && !voiceRecording) {
                OutlinedButton(
                    onClick = {
                        runCatching { voicePreviewPlayer?.release(); voicePreviewPlayer = null; voiceUri?.let { voiceRecorder.delete(it) }; voiceUri = null; voiceOffsetMs = 0; voiceMessage = "Voice-over recording removed." }
                    },
                    enabled = !exportInProgress,
                    modifier = Modifier.fillMaxWidth(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioRed)
                ) { Text("DELETE VOICE-OVER", color = StudioRed) }
            }
            if (voiceMessage.isNotBlank()) Text(voiceMessage, color = StudioMuted, fontSize = 10.sp)
            Text("VOICE-OVER VOLUME  •  ${(voiceVolume * 100).toInt()}%", color = StudioMuted, fontSize = 10.sp)
            Slider(value = voiceVolume, onValueChange = { voiceVolume = it }, valueRange = 0f..1f, enabled = voiceUri != null && !voiceRecording && !exportInProgress, colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed))
            Text("VOICE START POSITION  •  ${formatStudioTime(VoiceOverTimelineRules.clampOffsetMs(voiceOffsetMs, (trimEndMs - trimStartMs - 1).coerceAtLeast(0)))}", color = StudioMuted, fontSize = 10.sp)
            Text("Choose when narration begins in the trimmed video. The position is measured from the start of the exported clip.", color = StudioMuted, fontSize = 9.sp)
            Slider(
                value = voiceOffsetMs.toFloat().coerceIn(0f, (trimEndMs - trimStartMs - 1).coerceAtLeast(0).toFloat()),
                onValueChange = {
                    voiceOffsetMs = VoiceOverTimelineRules.clampOffsetMs(
                        it.toInt(), (trimEndMs - trimStartMs - 1).coerceAtLeast(0)
                    )
                },
                valueRange = 0f..(trimEndMs - trimStartMs - 1).coerceAtLeast(1).toFloat(),
                enabled = voiceUri != null && !voiceRecording && !exportInProgress && trimEndMs > trimStartMs,
                colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed)
            )
            Text("BACKGROUND MUSIC MIX", color = StudioWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(
                onClick = { musicPicker.launch(arrayOf("audio/*")) },
                enabled = !exportInProgress,
                modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioRed)
            ) {
                Text(if (selectedMusic == null) "SELECT MUSIC TRACK" else "CHANGE MUSIC TRACK", color = StudioWhite)
            }
            if (selectedMusic != null) {
                Text("Music track selected. It will loop to match the trimmed video.", color = StudioMuted, fontSize = 10.sp)
            }
            Text("ORIGINAL VIDEO AUDIO  •  ${(originalAudioVolume * 100).toInt()}%", color = StudioMuted, fontSize = 10.sp)
            Slider(
                value = originalAudioVolume,
                onValueChange = { originalAudioVolume = it.coerceIn(0f, 1f) },
                valueRange = 0f..1f,
                enabled = !exportInProgress,
                colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed)
            )
            Text("BACKGROUND MUSIC  •  ${(musicVolume * 100).toInt()}%", color = StudioMuted, fontSize = 10.sp)
            Slider(
                value = musicVolume,
                onValueChange = { musicVolume = it.coerceIn(0f, 1f) },
                valueRange = 0f..1f,
                enabled = !exportInProgress,
                colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed)
            )
            Button(
                onClick = {
                    val source = selectedVideo
                    val soundtrack = selectedMusic
                    if (source != null && (soundtrack != null || voiceUri != null) &&
                        !voiceRecording && !exportInProgress && trimEndMs > trimStartMs) {
                        scope.launch {
                            musicExporting = true
                            musicMessage = if (soundtrack == null) "Mixing original audio with voice-over…" else "Mixing original audio with background music…"
                            try {
                                UltronMusicMixer.mixAndExport(context, source, soundtrack, trimStartMs, trimEndMs, originalAudioVolume, musicVolume, voiceUri, voiceVolume, VoiceOverTimelineRules.clampOffsetMs(voiceOffsetMs, (trimEndMs - trimStartMs - 1).coerceAtLeast(0)))
                                musicMessage = "Mixed video saved to Movies/IGRIS."
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Throwable) {
                                musicMessage = error.message ?: "Audio mix export failed. Try another audio file."
                            } finally {
                                musicExporting = false
                            }
                        }
                    }
                },
                enabled = (selectedMusic != null || voiceUri != null) && durationMs > 1000 &&
                    trimEndMs > trimStartMs && !voiceRecording && !exportInProgress,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = StudioRed)
            ) {
                Text(
                    if (musicExporting) "MIXING AUDIO…"
                    else when {
                        selectedMusic != null && voiceUri != null -> "EXPORT VIDEO + MUSIC + VOICE"
                        selectedMusic != null -> "EXPORT VIDEO + MUSIC"
                        else -> "EXPORT VIDEO + VOICE-OVER"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            if (musicMessage.isNotBlank()) {
                Text(musicMessage, color = StudioMuted, fontSize = 10.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("TRIM RANGE", color = StudioWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("START  •  ${formatStudioTime(trimStartMs)}", color = StudioMuted, fontSize = 10.sp)
            Slider(
                value = trimStartMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { trimStartMs = it.toInt().coerceAtMost((trimEndMs - 500).coerceAtLeast(0)) },
                valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                enabled = durationMs > 1000 && !exportInProgress,
                colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed)
            )
            Text("END  •  ${formatStudioTime(trimEndMs)}", color = StudioMuted, fontSize = 10.sp)
            Slider(
                value = trimEndMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { trimEndMs = it.toInt().coerceAtLeast((trimStartMs + 500).coerceAtMost(durationMs)) },
                valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                enabled = durationMs > 1000 && !exportInProgress,
                colors = SliderDefaults.colors(thumbColor = StudioRed, activeTrackColor = StudioRed)
            )
            Button(
                onClick = {
                    val source = selectedVideo
                    if (source != null && !exporting && trimEndMs > trimStartMs) {
                        scope.launch {
                            exporting = true
                            exportMessage = "Exporting trimmed video…"
                            try {
                                val result = UltronVideoTrimmer.trimAndExport(context, source, trimStartMs, trimEndMs)
                                result.onSuccess { uri ->
                                    exportMessage = if (uri != null) "Saved to Movies/IGRIS." else "Export completed."
                                }.onFailure { error ->
                                    exportMessage = error.message ?: "Export failed. Try another video format."
                                }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Throwable) {
                                exportMessage = error.message ?: "Export failed. Try another video format."
                            } finally {
                                exporting = false
                            }
                        }
                    }
                },
                enabled = durationMs > 1000 && trimEndMs > trimStartMs && !exportInProgress,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = StudioRed)
            ) {
                Text(if (exporting) "EXPORTING…" else "EXPORT TRIMMED MP4", fontWeight = FontWeight.Bold)
            }
            if (exportMessage.isNotBlank()) {
                Text(exportMessage, color = StudioMuted, fontSize = 10.sp)
            }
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
            "AVAILABLE: LOCAL VIDEO PREVIEW, SINGLE-CLIP TRIM/EXPORT, ORDERED MULTI-CLIP MP4 EXPORT, SRT SUBTITLES, BACKGROUND MUSIC MIX AND VOICE-OVER EXPORT WITH OR WITHOUT MUSIC.",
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


private fun saveStudioSubtitle(context: Context, caption: String, startMs: Int, endMs: Int): String {
    require(caption.isNotBlank()) { "Enter caption text first." }
    require(endMs > startMs) { "Choose a valid subtitle time range." }
    val subtitle = StudioSubtitleFormatter.singleCue(caption, startMs, endMs)
    val filename = "IGRIS_subtitles_${System.currentTimeMillis()}.srt"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/x-subrip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/IGRIS")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create subtitle file.")
        try {
            resolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(subtitle) }
                ?: error("Could not write subtitle file.")
            val stored = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Could not verify the saved subtitle file.")
            check(stored == subtitle) { "The subtitle file was not saved completely." }
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            check(resolver.update(uri, ready, null, null) > 0) {
                "Could not publish the IGRIS subtitle file to Downloads."
            }
            "Downloads/IGRIS/$filename"
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    } else {
        val folder = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "IGRIS")
        if (!folder.exists() && !folder.mkdirs()) error("Could not create subtitle folder.")
        val target = File(folder, filename)
        try {
            target.writeText(subtitle, Charsets.UTF_8)
            check(target.isFile && target.readText(Charsets.UTF_8) == subtitle) {
                "The subtitle file could not be saved completely."
            }
            folder.absolutePath + "/" + filename
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
    }
}
