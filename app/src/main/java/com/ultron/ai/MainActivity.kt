package com.ultron.ai

import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.media.MediaPlayer
import android.widget.MediaController
import java.io.File
import android.os.Bundle
import android.os.Build
import android.provider.MediaStore
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import kotlinx.coroutines.launch
import com.ultron.ai.studio.RawFootageEditor
import com.ultron.ai.studio.createRoomStudioJobStore
import com.ultron.ai.studio.createStudioPipeline
import com.ultron.studio.ChannelCadence
import com.ultron.studio.StudioJob
import com.ultron.studio.StudioJobStatus
import com.ultron.studio.StudioRequest
import com.ultron.studio.VideoFormat
import com.ultron.studio.VideoPublisher
import kotlin.math.cos
import kotlin.math.sin

private val Void = Color(0xFF050507)
private val Panel = Color(0xFF111116)
private val Panel2 = Color(0xFF1A1015)
private val Red = Color(0xFFFF2038)
private val RedDim = Color(0xFF8D1425)
private val White = Color(0xFFF5F3F4)
private val Muted = Color(0xFF9B9298)
private val Cyan = Color(0xFF65DCE8)
private val Green = Color(0xFF5FE0A0)

data class UltronTask(val id: Long, val title: String, val done: Boolean = false)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            UltronApp(
                context = this,
                onSpeak = { text ->
                    UltronVoice.speak(this, text) { message ->
                        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
    }
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("en", "IN")
    }
    override fun onDestroy() { UltronVoice.stop(); tts?.shutdown(); super.onDestroy() }
}

@Composable
private fun UltronApp(context: Context, onSpeak: (String) -> Unit) {
    val prefs = remember { context.getSharedPreferences("ultron_core", Context.MODE_PRIVATE) }
    val tasks = remember {
        mutableStateListOf<UltronTask>().apply {
            prefs.getStringSet("tasks", emptySet()).orEmpty().forEach { row ->
                val p = row.split("::", limit = 3)
                if (p.size == 3) add(UltronTask(p[0].toLongOrNull() ?: System.nanoTime(), p[2], p[1] == "1"))
            }
        }
    }
    val lessons = remember {
        mutableStateListOf<String>().apply { addAll(prefs.getStringSet("lessons", emptySet()).orEmpty().sorted()) }
    }
    var command by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("CORE") }
    var heard by remember { mutableStateOf("AWAITING YOUR COMMAND") }
    var listening by remember { mutableStateOf(false) }
    val speechLanguages = listOf("English (India)" to "en-IN", "Telugu (India)" to "te-IN", "Hindi (India)" to "hi-IN")
    var speechLanguage by remember { mutableStateOf(prefs.getString("voice_language", "en-IN") ?: "en-IN") }
    var languageMenuExpanded by remember { mutableStateOf(false) }
    var studioTopic by remember { mutableStateOf(prefs.getString("studio_topic", "") ?: "") }
    var rawFootagePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var rawFootageName by remember { mutableStateOf<String?>(null) }
    var rawEditPrompt by remember { mutableStateOf("Cinematic edit with clean cuts and dramatic colour grading") }
    var rawEditedVideoPath by remember { mutableStateOf<String?>(null) }
    var rawEditing by remember { mutableStateOf(false) }
    var studioFormat by remember { mutableStateOf(prefs.getString("studio_format", "SHORT") ?: "SHORT") }
    var studioDraft by remember { mutableStateOf(prefs.getString("studio_draft", "") ?: "") }
    var studioHookOptions by remember { mutableStateOf(prefs.getString("studio_hooks", "").orEmpty().split("\n").filter { it.isNotBlank() }) }
    var studioSelectedHook by remember { mutableStateOf(prefs.getInt("studio_selected_hook", 0)) }
    var studioStatus by remember { mutableStateOf(if (studioDraft.isBlank()) "READY TO CREATE A SCRIPT" else "SAVED SCRIPT DRAFT") }
    var studioGenerating by remember { mutableStateOf(false) }
    var studioBudgetUsd by remember { mutableStateOf("0.00") }
    var studioDailyCap by remember { mutableStateOf(prefs.getString("studio_daily_cap", "2") ?: "2") }
    var studioWeeklyCap by remember { mutableStateOf(prefs.getString("studio_weekly_cap", "7") ?: "7") }
    var studioJobs by remember { mutableStateOf<List<StudioJob>>(emptyList()) }
    var studioActiveJobId by remember { mutableStateOf<String?>(null) }
    val studioScope = rememberCoroutineScope()
    val rawFootagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val imported = mutableListOf<String>()
            runCatching {
                uris.forEachIndexed { index, uri ->
                    val destination = File(context.cacheDir, "ultron_raw_${System.currentTimeMillis()}_${index}.mp4")
                    context.contentResolver.openInputStream(uri)?.use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
                        ?: error("Android could not open clip ${index + 1}.")
                    require(destination.exists() && destination.length() > 0L) { "Clip ${index + 1} is empty." }
                    imported.add(destination.absolutePath)
                }
                rawFootagePaths = imported
                rawFootageName = "${imported.size} clips selected"
                rawEditedVideoPath = null
                studioStatus = "MULTI-CLIP PROJECT READY • SET YOUR EDIT STYLE"
            }.onFailure { error -> studioStatus = "IMPORT FAILED: " + error.message }
        }
    }
    val studioStore = remember(context) { createRoomStudioJobStore(context) }
    val studioPipeline = remember(context) {
        createStudioPipeline(context, VideoPublisher { _ ->
            throw IllegalStateException("YouTube OAuth is not connected. Draft publishing is locked.")
        })
    }
    LaunchedEffect(tab) {
        if (tab == "STUDIO") {
            val loadedJobs = runCatching { studioStore.all() }.getOrDefault(emptyList())
            studioJobs = loadedJobs
            val active = loadedJobs.firstOrNull { it.id == studioActiveJobId } ?: loadedJobs.firstOrNull()
            if (active != null) {
                studioActiveJobId = active.id
                studioDraft = active.script.orEmpty()
                studioHookOptions = active.hookOptions
                studioSelectedHook = active.selectedHookIndex
                studioStatus = active.error ?: active.status.name
            }
        }
    }
    fun persistTasks() {
        prefs.edit().putStringSet("tasks", tasks.map { "${it.id}::${if (it.done) 1 else 0}::${it.title}" }.toSet()).apply()
    }
    fun addTask(text: String) {
        if (text.isNotBlank()) {
            tasks.add(0, UltronTask(System.currentTimeMillis(), text.trim()))
            persistTasks()
            command = ""
            heard = "TASK ADDED TO LOCAL QUEUE"
        }
    }
    fun addLesson(text: String) {
        if (text.isNotBlank()) {
            lessons.add(0, text.trim().take(160))
            prefs.edit().putStringSet("lessons", lessons.toSet()).apply()
            command = ""
            heard = "LESSON SAVED TO LOCAL MEMORY"
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        listening = false
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!phrase.isNullOrBlank()) {
            command = phrase
            heard = "PROCESSING VOICE COMMAND"
            val normalized = phrase.lowercase(Locale.ROOT)
            when {
                normalized.startsWith("add task") || normalized.startsWith("create task") -> {
                    val title = phrase.substringAfter("task", "").trim().trimStart(':', '-', ' ')
                    if (title.isNotBlank()) {
                        addTask(title)
                        onSpeak("Task added: $title")
                    } else onSpeak("Please say add task, followed by the task name.")
                }
                normalized.startsWith("complete task") || normalized.startsWith("finish task") -> {
                    val number = Regex("\\d+").find(phrase)?.value?.toIntOrNull()
                    val index = number?.minus(1)
                    if (index != null && index in tasks.indices) {
                        val task = tasks[index]
                        tasks[index] = task.copy(done = true)
                        persistTasks()
                        onSpeak("Completed task: ${task.title}")
                        heard = "TASK MARKED COMPLETE"
                    } else onSpeak("Please say the task number, for example, complete task 2.")
                }
                normalized.startsWith("delete task") || normalized.startsWith("remove task") -> {
                    val number = Regex("\\d+").find(phrase)?.value?.toIntOrNull()
                    val index = number?.minus(1)
                    if (index != null && index in tasks.indices) {
                        val removed = tasks.removeAt(index)
                        persistTasks()
                        onSpeak("Deleted task: ${removed.title}")
                        heard = "TASK DELETED"
                    } else onSpeak("Please say the task number to delete.")
                }
                normalized.contains("show tasks") || normalized.contains("list tasks") || normalized == "my tasks" -> {
                    val open = tasks.filterNot { it.done }
                    val summary = if (open.isEmpty()) "You have no pending tasks."
                        else "You have ${open.size} pending tasks. " + open.take(8).mapIndexed { i, t -> "Task ${tasks.indexOf(t) + 1}: ${t.title}" }.joinToString(". ")
                    heard = "TASK LIST READ"
                    onSpeak(summary)
                }
                normalized.contains("clear completed tasks") -> {
                    val before = tasks.size
                    tasks.removeAll { it.done }
                    persistTasks()
                    val count = before - tasks.size
                    heard = "COMPLETED TASKS CLEARED"
                    onSpeak("Removed $count completed tasks.")
                }
                else -> {
                    heard = "ULTRON IS THINKING"
                    val history = HybridBrain.savedHistory(context)
                    HybridBrain.ask(context, phrase, history) { answer, mode ->
                        HybridBrain.saveVoiceExchange(context, phrase, answer, mode)
                        heard = answer.take(100)
                        onSpeak(answer)
                    }
                }
            }
        } else {
            heard = "NO SPEECH DETECTED"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Void, surface = Panel, onBackground = White, onSurface = White)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF210A10), Void, Color(0xFF09090C))))) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ULTRON", color = White, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                            Text("PERSONAL INTELLIGENCE SYSTEM  /  01", color = Muted, fontSize = 8.sp, letterSpacing = 1.5.sp)
                        }
                        StatusPill("CORE ONLINE", Green)
                    }
                }
                if (tab != "STUDIO") {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RoboticCore(listening) {
                            UltronVoice.stop()
                            listening = true
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ULTRON")
                            }
                            try { launcher.launch(intent) } catch (_: Exception) {
                                listening = false
                                heard = "VOICE RECOGNITION NOT AVAILABLE"
                            }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (listening) "LISTENING..." else heard, color = if (listening) Red else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text("TAP THE CORE TO SPEAK", color = Muted.copy(alpha = .65f), fontSize = 8.sp, letterSpacing = 1.6.sp)
                        Spacer(Modifier.height(7.dp))
                        Box {
                            OutlinedButton(
                                onClick = { languageMenuExpanded = true },
                                border = androidx.compose.foundation.BorderStroke(1.dp, RedDim),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.Default.Language, null, tint = Cyan, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("VOICE LANGUAGE: " + (speechLanguages.firstOrNull { it.second == speechLanguage }?.first ?: "English (India)"), color = White, fontSize = 9.sp)
                                Icon(Icons.Default.ArrowDropDown, null, tint = White)
                            }
                            DropdownMenu(expanded = languageMenuExpanded, onDismissRequest = { languageMenuExpanded = false }) {
                                speechLanguages.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.first) },
                                        onClick = {
                                            speechLanguage = option.second
                                            prefs.edit().putString("voice_language", option.second).apply()
                                            languageMenuExpanded = false
                                            heard = "VOICE LANGUAGE SET TO " + option.first.uppercase()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                item { SectionHeading("COMMAND DECK", "01  /  04") }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF281018), Color(0xFF111116)))).border(1.dp, RedDim.copy(alpha = .8f), RoundedCornerShape(18.dp)).padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Terminal, null, tint = Red, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("COMMAND INPUT", color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = command, onValueChange = { command = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Add a task or record a lesson...", color = Muted, fontSize = 12.sp) },
                            singleLine = false, minLines = 1, maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Red, unfocusedBorderColor = Color(0xFF49313A),
                                focusedTextColor = White, unfocusedTextColor = White,
                                cursorColor = Red, focusedContainerColor = Void.copy(alpha = .7f),
                                unfocusedContainerColor = Void.copy(alpha = .7f)
                            )
                        )
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { addTask(command) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Red), shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.AddTask, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("ADD TASK", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { addLesson(command) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), border = androidx.compose.foundation.BorderStroke(1.dp, RedDim)) {
                                Icon(Icons.Default.Lightbulb, null, tint = Red, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("SAVE LESSON", color = White, fontSize = 10.sp)
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard("TASKS", tasks.size.toString(), "LOCAL QUEUE", Modifier.weight(1f))
                        MetricCard("COMPLETED", tasks.count { it.done }.toString(), "MARKED DONE", Modifier.weight(1f))
                        MetricCard("LESSONS", lessons.size.toString(), "SAVED NOTES", Modifier.weight(1f))
                    }
                }
                }
                if (tab == "STUDIO") {
                    item { SectionHeading("CREATOR STUDIO", "DRAFT LAB  /  01") }
                    item {
                        StudioScreen(
                            topic = studioTopic,
                            rawFootageName = rawFootageName,
                            rawEditPrompt = rawEditPrompt,
                            onRawEditPromptChange = { rawEditPrompt = it },
                            onPickRawFootage = { rawFootagePicker.launch(arrayOf("video/*")) },
                            rawEditing = rawEditing,
                            rawEditedVideoPath = rawEditedVideoPath,
                            onEditRawFootage = {
                                val sources = rawFootagePaths
                                if (sources.isEmpty()) studioStatus = "CHOOSE RAW CLIPS FIRST"
                                else {
                                    rawEditing = true
                                    studioStatus = "EDITING YOUR RAW FOOTAGE LOCALLY..."
                                    studioScope.launch {
                                        val result = runCatching {
                                            RawFootageEditor(context).edit(
                                                sources, rawEditPrompt,
                                                if (studioFormat == "SHORT") VideoFormat.SHORT else VideoFormat.LONG_FORM
                                            )
                                        }
                                        rawEditedVideoPath = result.getOrNull()
                                        studioStatus = result.fold({ "RAW FOOTAGE EDIT COMPLETE" }, { "EDIT FAILED: " + it.message })
                                        rawEditing = false
                                    }
                                }
                            },
                            onDownloadRawEdit = { editedPath ->
                                val saved = runCatching { saveVideoToGallery(context, editedPath) }
                                android.widget.Toast.makeText(context, saved.getOrElse { "Video save failed: " + it.message }, android.widget.Toast.LENGTH_LONG).show()
                            },
                            onTopicChange = { studioTopic = it; prefs.edit().putString("studio_topic", it).apply() },
                            format = studioFormat,
                            onFormatChange = { studioFormat = it; prefs.edit().putString("studio_format", it).apply() },
                            budgetUsd = studioBudgetUsd,
                            onBudgetUsdChange = { studioBudgetUsd = it },
                            dailyCap = studioDailyCap,
                            onDailyCapChange = { studioDailyCap = it; prefs.edit().putString("studio_daily_cap", it).apply() },
                            weeklyCap = studioWeeklyCap,
                            onWeeklyCapChange = { studioWeeklyCap = it; prefs.edit().putString("studio_weekly_cap", it).apply() },
                            draft = studioDraft,
                            hookOptions = studioHookOptions,
                            selectedHook = studioSelectedHook,
                            onHookSelect = { index -> studioSelectedHook = index; prefs.edit().putInt("studio_selected_hook", index).apply() },
                            status = studioStatus,
                            generating = studioGenerating,
                            jobs = studioJobs,
                            activeJob = studioJobs.firstOrNull { it.id == studioActiveJobId } ?: studioJobs.firstOrNull(),
                            onSelectJob = { job ->
                                studioActiveJobId = job.id
                                studioDraft = job.script.orEmpty()
                                studioHookOptions = job.hookOptions
                                studioSelectedHook = job.selectedHookIndex
                                studioStatus = job.error ?: job.status.name
                            },
                            onApplyHook = {
                                val active = studioJobs.firstOrNull { it.id == studioActiveJobId }
                                if (active != null && active.status == StudioJobStatus.AWAITING_APPROVAL) {
                                    studioGenerating = true
                                    studioStatus = "REBUILDING VOICE + VIDEO FOR SELECTED HOOK..."
                                    studioScope.launch {
                                        val updated = runCatching { studioPipeline.selectHook(active.id, studioSelectedHook) }
                                        studioJobs = studioStore.all()
                                        updated.getOrNull()?.let { job ->
                                            studioDraft = job.script.orEmpty()
                                            studioSelectedHook = job.selectedHookIndex
                                            studioStatus = job.error ?: job.status.name
                                        } ?: run { studioStatus = updated.exceptionOrNull()?.message ?: "HOOK UPDATE FAILED" }
                                        studioGenerating = false
                                    }
                                }
                            },
                            onReject = {
                                val active = studioJobs.firstOrNull { it.id == studioActiveJobId }
                                if (active != null && active.status == StudioJobStatus.AWAITING_APPROVAL) {
                                    studioScope.launch {
                                        val rejected = studioPipeline.reject(active.id)
                                        studioJobs = studioStore.all()
                                        studioStatus = rejected.status.name
                                    }
                                }
                            },
                            onDownloadVideo = { path ->
                                val saved = runCatching { saveVideoToGallery(context, path) }
                                android.widget.Toast.makeText(context, saved.getOrElse { "Video save failed: ${it.message}" }, android.widget.Toast.LENGTH_LONG).show()
                            },
                            onGenerate = {
                                val topic = studioTopic.trim()
                                val budgetCents = 0L
                                if (topic.isBlank()) {
                                    studioStatus = "ENTER A VIDEO TOPIC FIRST"
                                } else if (!HybridBrain.config(context).hasKey) {
                                    studioStatus = "GROQ FREE-TIER API KEY REQUIRED — OPEN AI SETTINGS"
                                } else if ((studioDailyCap.toIntOrNull() ?: 0) <= 0 || (studioWeeklyCap.toIntOrNull() ?: 0) < (studioDailyCap.toIntOrNull() ?: 0)) {
                                    studioStatus = "WEEKLY CAP MUST BE AT LEAST THE DAILY CAP"
                                } else {
                                    studioGenerating = true
                                    studioStatus = "FREE MODE • SCRIPT API + ON-DEVICE VOICE + LOCAL RENDER"
                                    studioScope.launch {
                                        val daily = studioDailyCap.toIntOrNull() ?: 0
                                        val weekly = studioWeeklyCap.toIntOrNull() ?: 0
                                        val request = StudioRequest(
                                            channelId = "local-default",
                                            format = if (studioFormat == "SHORT") VideoFormat.SHORT else VideoFormat.LONG_FORM,
                                            durationSeconds = if (studioFormat == "SHORT") 45 else 420,
                                            cadence = ChannelCadence(dailyLimit = daily, weeklyLimit = weekly)
                                        )
                                        val result = runCatching {
                                            studioPipeline.prepare(topic, budgetCents, 0L, request)
                                        }
                                        studioJobs = studioStore.all()
                                        result.getOrNull()?.let { job ->
                                            studioActiveJobId = job.id
                                            studioDraft = job.script.orEmpty()
                                            studioHookOptions = job.hookOptions
                                            studioSelectedHook = job.selectedHookIndex
                                            studioStatus = job.error ?: job.status.name
                                            prefs.edit().putString("studio_draft", studioDraft)
                                                .putString("studio_hooks", studioHookOptions.joinToString("\n"))
                                                .putInt("studio_selected_hook", studioSelectedHook).apply()
                                        } ?: run {
                                            studioStatus = result.exceptionOrNull()?.message ?: "STUDIO GENERATION FAILED"
                                        }
                                        studioGenerating = false
                                    }
                                }
                            },
                            onClear = {
                                studioDraft = ""
                                studioHookOptions = emptyList()
                                studioSelectedHook = 0
                                studioStatus = "DRAFT VIEW CLEARED • JOBS REMAIN SAVED"
                            }
                        )
                    }
                } else {
                    item { SectionHeading(if (tab == "MEMORY") "LEARNING MEMORY" else if (tab == "TASKS") "MISSION QUEUE" else "SYSTEM MODULES", "LIVE") }
                }
                if (tab == "AI") {
                    item {
                        HybridBrainPanel(context = context, onSpeak = onSpeak)
                    }
                } else if (tab == "MEMORY") {
                    if (lessons.isEmpty()) item { EmptyPanel("NO LESSONS RECORDED", "When a mistake happens, record the cause and the prevention rule here.") }
                    items(lessons.take(20)) { lesson ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).border(1.dp, Color(0xFF39212A), RoundedCornerShape(12.dp)).padding(13.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Psychology, null, tint = Red, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(lesson, color = White, fontSize = 11.sp)
                        }
                    }
                } else if (tab == "TASKS") {
                    if (tasks.isEmpty()) item { EmptyPanel("QUEUE IS CLEAR", "Add your first mission using the command input above.") }
                    items(tasks, key = { it.id }) { task ->
                        TaskRow(task, onToggle = {
                            val index = tasks.indexOfFirst { it.id == task.id }
                            if (index >= 0) tasks[index] = task.copy(done = !task.done)
                            persistTasks()
                        })
                    }
                } else if (tab == "STUDIO") {
                    // Studio content is rendered above the navigation-specific section.
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ModuleTile("AI THINKING CORE", "Reasoning engine connection point", Icons.Default.AutoAwesome) { heard = "AI CORE IS A PLANNED MODULE" }
                            ModuleTile("CREATOR STUDIO", "Scripts, shorts and video workflows", Icons.Default.Movie) { heard = "CREATOR STUDIO SELECTED" }
                            ModuleTile("CHANNEL COMMAND", "Manage channels after account authorization", Icons.Default.VideoLibrary) { heard = "CHANNEL CONTROL SELECTED" }
                            ModuleTile("AUTOMATION ENGINE", "Task orchestration and scheduled jobs", Icons.Default.AccountTree) { heard = "AUTOMATION ENGINE SELECTED" }
                        }
                    }
                }
                item {
                    Text(if (tab == "STUDIO") "LOCAL VIDEO RENDER ACTIVE  •  CAPTION BURN-IN PENDING  •  UPLOAD LOCKED" else "LOCAL PROTOTYPE  •  USER CONTROLLED", color = Muted.copy(alpha = .65f), fontSize = 8.sp, letterSpacing = 1.sp)
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xF20A090D)).border(1.dp, Color(0xFF38202A)).navigationBarsPadding().padding(horizontal = 5.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem("CORE", tab == "CORE", Icons.Default.Bolt) { tab = "CORE" }
                NavItem("AI", tab == "AI", Icons.Default.AutoAwesome) { tab = "AI" }
                NavItem("TASKS", tab == "TASKS", Icons.Default.Checklist) { tab = "TASKS" }
                NavItem("MEMORY", tab == "MEMORY", Icons.Default.Psychology) { tab = "MEMORY" }
                NavItem("STUDIO", tab == "STUDIO", Icons.Default.Movie) { tab = "STUDIO" }
                NavItem("SYSTEM", tab == "SYSTEM", Icons.Default.Settings) { tab = "CORE"; heard = "SYSTEM SETTINGS MODULE IS PLANNED" }
            }
        }
    }
}

@Composable
private fun RoboticCore(listening: Boolean, onClick: () -> Unit) {
    val infinite = rememberInfiniteTransition(label = "ultron")
    val pulse by infinite.animateFloat(.94f, 1.04f, infiniteRepeatable(tween(1250, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val rotation by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "rotation")
    Box(Modifier.size(276.dp).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension * .42f
            drawCircle(Red.copy(alpha = .055f), radius = r * 1.22f)
            drawCircle(Red.copy(alpha = .14f), radius = r, style = Stroke(1.2.dp.toPx()))
            drawArc(Red, rotation, 118f, false, Offset(c.x-r, c.y-r), androidx.compose.ui.geometry.Size(r*2, r*2), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            drawArc(Cyan.copy(alpha = .8f), 180f-rotation*.7f, 58f, false, Offset(c.x-r*.88f, c.y-r*.88f), androidx.compose.ui.geometry.Size(r*1.76f, r*1.76f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Red.copy(alpha = .32f), radius = r*.68f, style = Stroke(1.dp.toPx()))
            for (i in 0 until 64) {
                val a = Math.toRadians(i * 5.625 + rotation * .12)
                val inner = r * 1.04f
                val outer = if (i % 4 == 0) r * 1.16f else r * 1.095f
                val p1 = Offset(c.x + cos(a).toFloat()*inner, c.y + sin(a).toFloat()*inner)
                val p2 = Offset(c.x + cos(a).toFloat()*outer, c.y + sin(a).toFloat()*outer)
                drawLine(if (i % 4 == 0) Red else Muted.copy(alpha = .5f), p1, p2, if (i % 4 == 0) 2.dp.toPx() else 1.dp.toPx())
            }
            for (i in 0 until 4) {
                val a = Math.toRadians(i * 90.0 + rotation)
                val x = c.x + cos(a).toFloat()*r*.76f
                val y = c.y + sin(a).toFloat()*r*.76f
                drawCircle(Red.copy(alpha = .8f), radius = 3.dp.toPx(), center = Offset(x,y))
            }
        }
        Box(Modifier.size((154*pulse).dp).shadow(28.dp, CircleShape).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFFF6B76), Color(0xFFD21C37), Color(0xFF5B0C1B), Color(0xFF10090E)))).border(2.dp, Red.copy(alpha = .9f), CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Memory, null, tint = White, modifier = Modifier.size(43.dp))
                Spacer(Modifier.height(5.dp))
                Text(if (listening) "LISTENING" else "ULTRON", color = White, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("COMMAND CORE", color = White.copy(alpha = .75f), fontSize = 7.sp, letterSpacing = 2.sp)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Row(Modifier.clip(CircleShape).background(color.copy(alpha = .10f)).border(1.dp, color.copy(alpha = .4f), CircleShape).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color, CircleShape)); Spacer(Modifier.width(6.dp))
        Text(text, color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
    }
}
@Composable
private fun SectionHeading(title: String, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(15.dp).background(Red, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(8.dp))
        Text(title, color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.weight(1f))
        Text(tag, color = Red, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}
@Composable
private fun MetricCard(label: String, value: String, foot: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(Panel).border(1.dp, Color(0xFF39212A), RoundedCornerShape(13.dp)).padding(11.dp)) {
        Text(label, color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
        Text(value, color = White, fontSize = 23.sp, fontWeight = FontWeight.Black)
        Text(foot, color = Red, fontSize = 7.sp, letterSpacing = .5.sp)
    }
}
@Composable
private fun TaskRow(task: UltronTask, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).border(1.dp, if (task.done) Green.copy(alpha = .35f) else Color(0xFF39212A), RoundedCornerShape(12.dp)).clickable { onToggle() }.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (task.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null, tint = if (task.done) Green else Red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(task.title, color = if (task.done) Muted else White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(if (task.done) "DONE" else "OPEN", color = if (task.done) Green else Red, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}
@Composable
private fun EmptyPanel(title: String, body: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).border(1.dp, Color(0xFF39212A), RoundedCornerShape(14.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Inbox, null, tint = Red, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(8.dp)); Text(title, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp)); Text(body, color = Muted, fontSize = 10.sp)
    }
}
@Composable
private fun ModuleTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Brush.horizontalGradient(listOf(Panel2, Panel))).border(1.dp, Color(0xFF39212A), RoundedCornerShape(13.dp)).clickable { onClick() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Red.copy(alpha = .12f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Red, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
            Text(subtitle, color = Muted, fontSize = 9.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Red)
    }
}
@Composable
private fun NavItem(label: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(9.dp)).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (selected) Red else Muted, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (selected) White else Muted, fontSize = 7.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, letterSpacing = .4.sp)
    }
}


@Composable
private fun StudioScreen(
    topic: String,
    rawFootageName: String?,
    rawEditPrompt: String,
    onRawEditPromptChange: (String) -> Unit,
    onPickRawFootage: () -> Unit,
    rawEditing: Boolean,
    rawEditedVideoPath: String?,
    onEditRawFootage: () -> Unit,
    onDownloadRawEdit: (String) -> Unit,
    onTopicChange: (String) -> Unit,
    format: String,
    onFormatChange: (String) -> Unit,
    budgetUsd: String,
    onBudgetUsdChange: (String) -> Unit,
    dailyCap: String,
    onDailyCapChange: (String) -> Unit,
    weeklyCap: String,
    onWeeklyCapChange: (String) -> Unit,
    draft: String,
    hookOptions: List<String>,
    selectedHook: Int,
    onHookSelect: (Int) -> Unit,
    status: String,
    generating: Boolean,
    jobs: List<StudioJob>,
    activeJob: StudioJob?,
    onSelectJob: (StudioJob) -> Unit,
    onApplyHook: () -> Unit,
    onReject: () -> Unit,
    onGenerate: () -> Unit,
    onDownloadVideo: (String) -> Unit,
    onClear: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF291019), Color(0xFF111116), Color(0xFF09090D))))
            .border(1.dp, RedDim, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Red.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MovieCreation, null, tint = Red, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("ULTRON / CREATOR LAB", color = White, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                Text("SHORTS-FIRST PRODUCTION PIPELINE", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
            }
            StatusPill("LOCAL RENDER", Cyan)
        }
        Divider(color = RedDim.copy(alpha = .7f))
        Text("MULTI-CLIP VIDEO EDITOR", color = White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Text("Select multiple videos from your phone. ULTRON joins them in the order selected and applies one consistent local edit style.", color = Muted, fontSize = 9.sp, lineHeight = 13.sp)
        OutlinedButton(
            onClick = onPickRawFootage,
            modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, Cyan),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.VideoLibrary, null, tint = Cyan, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(rawFootageName?.let { "SELECTED: " + it } ?: "CHOOSE MULTIPLE CLIPS FROM PHONE", color = White, fontSize = 9.sp)
        }
        OutlinedTextField(
            value = rawEditPrompt,
            onValueChange = onRawEditPromptChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("EDITING INSTRUCTIONS", fontSize = 9.sp) },
            placeholder = { Text("Example: cinematic, dark, dramatic cuts", fontSize = 10.sp) },
            minLines = 2, maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = Color(0xFF49313A), focusedTextColor = White, unfocusedTextColor = White)
        )
        Button(
            onClick = onEditRawFootage,
            enabled = !rawEditing && rawFootageName != null,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Void, disabledContainerColor = Panel),
            shape = RoundedCornerShape(10.dp)
        ) {
            if (rawEditing) CircularProgressIndicator(Modifier.size(16.dp), color = White, strokeWidth = 2.dp)
            else Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(if (rawEditing) "EDITING YOUR CLIPS..." else "EDIT ALL SELECTED CLIPS", fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
        if (!rawEditedVideoPath.isNullOrBlank() && File(rawEditedVideoPath).exists()) {
            Text("EDITED FOOTAGE PREVIEW", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            StudioVideoPreview(rawEditedVideoPath, format == "SHORT")
            OutlinedButton(onClick = { onDownloadRawEdit(rawEditedVideoPath) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Download, null, tint = Green)
                Spacer(Modifier.width(7.dp))
                Text("SAVE EDITED VIDEO TO GALLERY", color = Green, fontSize = 9.sp)
            }
        }
        Divider(color = RedDim.copy(alpha = .7f))
        Text("GENERATE A VIDEO FROM A TOPIC", color = White, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Text("WHAT ARE WE CREATING?", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        OutlinedTextField(
            value = topic, onValueChange = onTopicChange, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Example: Why India's UPI changed payments", color = Muted, fontSize = 12.sp) },
            minLines = 2, maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Red, unfocusedBorderColor = Color(0xFF49313A),
                focusedTextColor = White, unfocusedTextColor = White, cursorColor = Red,
                focusedContainerColor = Void.copy(alpha = .7f), unfocusedContainerColor = Void.copy(alpha = .7f)
            )
        )
        Text("VIDEO FORMAT", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf("SHORT" to "SHORTS  /  30–60 SEC  /  9:16", "LONG" to "LONG FORM  /  16:9").forEach { option ->
                val selected = format == option.first
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Red.copy(alpha = .16f) else Void.copy(alpha = .55f))
                        .border(1.dp, if (selected) Red else Color(0xFF49313A), RoundedCornerShape(12.dp))
                        .clickable { onFormatChange(option.first) }.padding(11.dp)
                ) {
                    Icon(if (option.first == "SHORT") Icons.Default.Bolt else Icons.Default.Theaters, null,
                        tint = if (selected) Red else Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(option.second, color = if (selected) White else Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("PER-CHANNEL VIDEO LIMITS", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = dailyCap, onValueChange = { value -> if (value.length <= 2 && value.all(Char::isDigit)) onDailyCapChange(value) },
                modifier = Modifier.weight(1f), singleLine = true,
                label = { Text("DAILY", fontSize = 8.sp) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = Color(0xFF49313A), focusedTextColor = White, unfocusedTextColor = White)
            )
            OutlinedTextField(
                value = weeklyCap, onValueChange = { value -> if (value.length <= 2 && value.all(Char::isDigit)) onWeeklyCapChange(value) },
                modifier = Modifier.weight(1f), singleLine = true,
                label = { Text("WEEKLY", fontSize = 8.sp) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = Color(0xFF49313A), focusedTextColor = White, unfocusedTextColor = White)
            )
        }
        Text("ZERO-COST CREATOR MODE", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("Voice-over uses the phone's Android Text-to-Speech engine. Audio and video are rendered locally; no ElevenLabs paid request is made. Script generation still uses your configured Groq API key and is subject to its free-tier limits. Wikimedia Commons images are limited to CC0 / Public Domain. No upload happens here.",
            color = Muted, fontSize = 8.sp, lineHeight = 12.sp)
        Button(
            onClick = onGenerate,
            enabled = !generating && topic.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Red, disabledContainerColor = RedDim),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (generating) CircularProgressIndicator(Modifier.size(17.dp), color = White, strokeWidth = 2.dp)
            else Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (generating) "PREPARING VIDEO DRAFT..." else "GENERATE FREE VIDEO", fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = .8.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (generating) Cyan else Red))
            Spacer(Modifier.width(7.dp))
            Text(status, color = if (generating) Cyan else Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
        }

        if (jobs.isNotEmpty()) {
            Divider(color = RedDim.copy(alpha = .7f))
            Text("STUDIO JOB QUEUE  •  ${jobs.size}", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            jobs.take(8).forEach { job ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (activeJob?.id == job.id) Red.copy(alpha = .12f) else Void.copy(alpha = .5f))
                        .border(1.dp, if (activeJob?.id == job.id) RedDim else Color(0xFF33262B), RoundedCornerShape(10.dp))
                        .clickable { onSelectJob(job) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(job.topic, color = White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${job.format.name}  •  ${job.status.name}", color = Muted, fontSize = 8.sp)
                    }
                    Text("\\$${"%.2f".format(Locale.US, job.estimatedCostMinor / 100.0)} / \$${"%.2f".format(Locale.US, job.budgetLimitMinor / 100.0)}",
                        color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (activeJob != null) {
            Divider(color = RedDim.copy(alpha = .7f))
            Text("SELECTED JOB  •  ${activeJob.status.name}", color = White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Text("API SPEND  \$0.00  •  LOCAL VOICE + RENDER",
                color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            val jobError = activeJob.error
            if (!jobError.isNullOrBlank()) Text(jobError, color = Red, fontSize = 9.sp)
            val videoFile = activeJob.videoFile
            if (!videoFile.isNullOrBlank() && File(videoFile).exists()) {
                Text("VIDEO PREVIEW", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                StudioVideoPreview(videoFile, activeJob.format == VideoFormat.SHORT)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onDownloadVideo(videoFile) },
                    modifier = Modifier.fillMaxWidth(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Green),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Download, null, tint = Green, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("DOWNLOAD VIDEO TO GALLERY", color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (hookOptions.size == 3) {
            Divider(color = RedDim.copy(alpha = .7f))
            Text("PICK YOUR OPENING HOOK  •  FIRST 2 SECONDS", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            hookOptions.forEachIndexed { index, hook ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (selectedHook == index) Red.copy(alpha = .16f) else Void.copy(alpha = .55f))
                        .border(1.dp, if (selectedHook == index) Red else Color(0xFF49313A), RoundedCornerShape(10.dp))
                        .clickable { onHookSelect(index) }.padding(11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(if (selectedHook == index) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                        null, tint = if (selectedHook == index) Red else Muted, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("HOOK ${index + 1}", color = if (selectedHook == index) Red else Muted, fontSize = 8.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(9.dp))
                    Text(hook, color = White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                }
            }
            Button(
                onClick = onApplyHook,
                enabled = !generating && activeJob?.status == StudioJobStatus.AWAITING_APPROVAL && selectedHook != activeJob.selectedHookIndex,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = RedDim, disabledContainerColor = Panel),
                shape = RoundedCornerShape(10.dp)
            ) { Text("REBUILD WITH SELECTED HOOK", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
        }

        if (draft.isNotBlank()) {
            Divider(color = RedDim.copy(alpha = .7f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VOICEOVER SCRIPT", color = White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onClear) { Text("CLEAR VIEW", color = Red, fontSize = 9.sp) }
            }
            Text(draft, color = White.copy(alpha = .9f), fontSize = 11.sp, lineHeight = 17.sp)
        } else if (jobs.isEmpty()) {
            EmptyPanel("NO STUDIO JOBS YET", "Enter a topic and a USD budget cap. Generated jobs and drafts are saved in Room on this device.")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onReject,
                enabled = activeJob?.status == StudioJobStatus.AWAITING_APPROVAL && !generating,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = RedDim, disabledContainerColor = Panel),
                shape = RoundedCornerShape(10.dp)
            ) { Text("REJECT DRAFT", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { },
                enabled = false,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Green, disabledContainerColor = Panel),
                shape = RoundedCornerShape(10.dp)
            ) { Text("APPROVE • YOUTUBE LOCKED", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
        }
        Text(
            "UPLOAD IS LOCKED UNTIL YOUTUBE OAUTH IS CONNECTED. APPROVAL WILL BE THE ONLY PUBLISHING PATH. MEDIA USED HERE IS RESTRICTED TO CC0 / PUBLIC DOMAIN IMAGES.",
            color = Muted.copy(alpha = .8f), fontSize = 8.sp, lineHeight = 12.sp, letterSpacing = .3.sp
        )
    }
}

private fun saveVideoToGallery(context: Context, sourcePath: String): String {
    val source = File(sourcePath)
    require(source.exists() && source.isFile && source.length() > 0L) { "Rendered video file was not found." }
    require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { "Gallery export requires Android 10 or newer." }

    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "ULTRON_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ULTRON")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Android could not create a Gallery video entry.")
    try {
        resolver.openOutputStream(uri)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: error("Could not open the Gallery output stream.")
        val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
        resolver.update(uri, ready, null, null)
        return "Video saved to Movies/ULTRON in your Gallery."
    } catch (error: Exception) {
        resolver.delete(uri, null, null)
        throw error
    }
}

@Composable
private fun StudioVideoPreview(path: String, vertical: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val videoView = remember(path) { VideoView(context) }
    val mediaController = remember(videoView) { MediaController(context).apply { setAnchorView(videoView) } }
    DisposableEffect(videoView, path) {
        videoView.setMediaController(mediaController)
        videoView.setOnPreparedListener { player: MediaPlayer ->
            player.isLooping = false
            videoView.start()
        }
        videoView.setOnErrorListener { _, what, extra ->
            android.util.Log.e("ULTRON_VIDEO", "Preview playback failed: what=$what extra=$extra path=$path")
            true
        }
        videoView.setVideoPath(path)
        onDispose { videoView.stopPlayback(); videoView.setMediaController(null) }
    }
    AndroidView(
        factory = { videoView },
        modifier = Modifier.fillMaxWidth()
            .aspectRatio(if (vertical) 9f / 16f else 16f / 9f)
            .clip(RoundedCornerShape(12.dp))
    )
}
