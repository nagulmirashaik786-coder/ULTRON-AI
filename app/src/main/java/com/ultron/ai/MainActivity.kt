package com.ultron.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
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
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val Void = Color(0xFF050507)
private val Panel = Color(0xFF111116)
private val Panel2 = Color(0xFF0B1B33)
private val Red = Color(0xFF2F80FF)
private val RedDim = Color(0xFF174EA6)
private val White = Color(0xFFF5F3F4)
private val Muted = Color(0xFF9B9298)
private val Cyan = Color(0xFF65DCE8)
private val Green = Color(0xFF5FE0A0)

data class UltronTask(val id: Long, val title: String, val done: Boolean = false)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingFallbackText: String? = null
    private var sharedMediaUrl by mutableStateOf<String?>(null)
    private var wakeWordTriggered by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedMediaUrl = sharedTextUrl(intent)
        wakeWordTriggered = intent?.getBooleanExtra(WakeWordService.EXTRA_WAKE_COMMAND_READY, false) == true
        tts = TextToSpeech(this, this)
        setContent {
            UltronApp(
                context = this,
                sharedUrl = sharedMediaUrl,
                onSharedUrlConsumed = { sharedMediaUrl = null },
                wakeWordDetected = wakeWordTriggered,
                onWakeWordConsumed = { wakeWordTriggered = false },
                onSpeak = { text ->
                    tts?.stop()
                    UltronVoice.speak(this, text) { message -> speakWithAndroidFallback(text, message) }
                },
                onStopSpeaking = { tts?.stop() }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sharedMediaUrl = sharedTextUrl(intent)
        if (intent.getBooleanExtra(WakeWordService.EXTRA_WAKE_COMMAND_READY, false)) {
            wakeWordTriggered = true
        }
    }

    private fun sharedTextUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return MediaUrlRules.extractFirstUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
    }
    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val tag = getSharedPreferences("ultron_core", Context.MODE_PRIVATE)
                .getString("voice_language", "en-IN") ?: "en-IN"
            val preferred = Locale.forLanguageTag(tag)
            val available = tts?.isLanguageAvailable(preferred) ?: TextToSpeech.LANG_NOT_SUPPORTED
            tts?.language = if (available >= TextToSpeech.LANG_AVAILABLE) preferred else Locale("en", "IN")
            pendingFallbackText?.let { queued ->
                pendingFallbackText = null
                speakWithAndroidFallback(queued, "Android's built-in voice is not available.")
            }
        }
    }

    private fun speakWithAndroidFallback(text: String, onlineError: String) {
        if (!ttsReady) {
            pendingFallbackText = text
            return
        }
        val tag = getSharedPreferences("ultron_core", Context.MODE_PRIVATE)
            .getString("voice_language", "en-IN") ?: "en-IN"
        val preferred = Locale.forLanguageTag(tag)
        val available = tts?.isLanguageAvailable(preferred) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (available >= TextToSpeech.LANG_AVAILABLE) {
            tts?.language = preferred
            val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron_fallback")
            if (result != null && result != TextToSpeech.ERROR) {
                android.widget.Toast.makeText(this, "Online voice unavailable. Using Android's built-in voice.", android.widget.Toast.LENGTH_LONG).show()
                return
            }
        }
        android.widget.Toast.makeText(this, onlineError, android.widget.Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() { UltronVoice.stop(); tts?.shutdown(); super.onDestroy() }
}

@Composable
private fun UltronApp(context: Context, sharedUrl: String?, onSharedUrlConsumed: () -> Unit, wakeWordDetected: Boolean, onWakeWordConsumed: () -> Unit, onSpeak: (String) -> Unit, onStopSpeaking: () -> Unit) {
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
    var tab by remember { mutableStateOf(if (!sharedUrl.isNullOrBlank()) "DOWNLOADS" else "CORE") }
    LaunchedEffect(sharedUrl) { if (!sharedUrl.isNullOrBlank()) tab = "DOWNLOADS" }
    var heard by remember { mutableStateOf("AWAITING YOUR COMMAND") }
    var listening by remember { mutableStateOf(false) }
    var wakeEnabled by remember {
        mutableStateOf(context.getSharedPreferences("igris_wake_word", Context.MODE_PRIVATE).getBoolean("enabled", false))
    }
    val speechLanguages = listOf("English (India)" to "en-IN", "Telugu (India)" to "te-IN", "Hindi (India)" to "hi-IN")
    var speechLanguage by remember { mutableStateOf(prefs.getString("voice_language", "en-IN") ?: "en-IN") }
    var languageMenuExpanded by remember { mutableStateOf(false) }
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
            val parsedCommand = UltronVoiceCommandParser.parse(phrase)
            when (parsedCommand?.action) {
                ParsedVoiceCommand.Action.ADD_TASK -> {
                    val title = parsedCommand.argument
                    if (title.isNotBlank()) {
                        addTask(title)
                        onSpeak("Task added: $title")
                    } else onSpeak("Please say add task, followed by the task name.")
                }
                ParsedVoiceCommand.Action.COMPLETE_TASK -> {
                    val index = parsedCommand.taskNumber?.minus(1)
                    if (index != null && index in tasks.indices) {
                        val task = tasks[index]
                        tasks[index] = task.copy(done = true)
                        persistTasks()
                        onSpeak("Completed task: ${task.title}")
                        heard = "TASK MARKED COMPLETE"
                    } else onSpeak("Please say the task number, for example, complete task 2.")
                }
                ParsedVoiceCommand.Action.DELETE_TASK -> {
                    val index = parsedCommand.taskNumber?.minus(1)
                    if (index != null && index in tasks.indices) {
                        val removed = tasks.removeAt(index)
                        persistTasks()
                        onSpeak("Deleted task: ${removed.title}")
                        heard = "TASK DELETED"
                    } else onSpeak("Please say the task number to delete.")
                }
                ParsedVoiceCommand.Action.LIST_TASKS -> {
                    val open = tasks.filterNot { it.done }
                    val summary = if (open.isEmpty()) "You have no pending tasks."
                        else "You have ${open.size} pending tasks. " + open.take(8).map { t -> "Task ${tasks.indexOf(t) + 1}: ${t.title}" }.joinToString(". ")
                    heard = "TASK LIST READ"
                    onSpeak(summary)
                }
                ParsedVoiceCommand.Action.CLEAR_COMPLETED -> {
                    val before = tasks.size
                    tasks.removeAll { it.done }
                    persistTasks()
                    val count = before - tasks.size
                    heard = "COMPLETED TASKS CLEARED"
                    onSpeak("Removed $count completed tasks.")
                }
                null -> {
                    heard = "IGRIS IS THINKING"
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

    LaunchedEffect(wakeWordDetected) {
        if (wakeWordDetected) {
            onWakeWordConsumed()
            wakeEnabled = false
            context.getSharedPreferences("igris_wake_word", Context.MODE_PRIVATE).edit().putBoolean("enabled", false).apply()
            listening = true
            val wakeIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "IGRIS is listening. Speak your command.")
            }
            try { launcher.launch(wakeIntent) } catch (_: Exception) {
                listening = false
                heard = "VOICE RECOGNITION NOT AVAILABLE"
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Void, surface = Panel, onBackground = White, onSurface = White)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF081A32), Void, Color(0xFF070F1E))))) {
            val availableWidth = maxWidth
            val compactLayout = availableWidth < 360.dp
            val horizontalPadding = when {
                maxWidth < 360.dp -> 12.dp
                maxWidth >= 600.dp -> 28.dp
                else -> 18.dp
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp).align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 22.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("IGRIS", color = White, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                            Text("PERSONAL INTELLIGENCE SYSTEM  /  01", color = Muted, fontSize = 8.sp, letterSpacing = 1.5.sp)
                        }
                        StatusPill("LOCAL CORE READY", Green)
                    }
                }
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RoboticCore(listening, coreSize = minOf(276.dp, availableWidth * 0.78f)) {
                            onStopSpeaking()
                            UltronVoice.stop()
                            listening = true
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to IGRIS")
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
                item {
                    val wakePermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions()
                    ) { permissions ->
                        if (permissions[android.Manifest.permission.RECORD_AUDIO] == true) {
                            context.getSharedPreferences("igris_wake_word", Context.MODE_PRIVATE).edit().putBoolean("enabled", true).apply()
                            WakeWordService.start(context)
                            wakeEnabled = true
                            val notificationsAllowed = android.os.Build.VERSION.SDK_INT < 33 ||
                                permissions["android.permission.POST_NOTIFICATIONS"] == true
                            heard = if (notificationsAllowed) "HEY IGRIS WAKE WORD ACTIVE"
                                else "WAKE WORD ACTIVE — ALLOW NOTIFICATIONS TO SEE WAKE ALERTS"
                        } else {
                            heard = "MICROPHONE PERMISSION REQUIRED FOR WAKE WORD"
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(Panel).border(1.dp, RedDim, RoundedCornerShape(14.dp)).padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.RecordVoiceOver, null, tint = Cyan, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text("HEY IGRIS WAKE WORD", color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(if (wakeEnabled) "Foreground microphone listening is enabled" else "Say “Hey IGRIS” to request command capture", color = Muted, fontSize = 9.sp)
                            }
                            Switch(
                                checked = wakeEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        val requested = if (android.os.Build.VERSION.SDK_INT >= 33) {
                                            arrayOf(android.Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS")
                                        } else arrayOf(android.Manifest.permission.RECORD_AUDIO)
                                        wakePermissionLauncher.launch(requested)
                                    } else {
                                        WakeWordService.stop(context)
                                        context.getSharedPreferences("igris_wake_word", Context.MODE_PRIVATE).edit().putBoolean("enabled", false).apply()
                                        wakeEnabled = false
                                        heard = "WAKE WORD LISTENING STOPPED"
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = Cyan, checkedTrackColor = RedDim)
                            )
                        }
                        Text("Uses Android speech recognition with offline mode requested where supported. A persistent notification stays visible while listening.", color = Muted, fontSize = 9.sp)
                    }
                }
                item { SectionHeading("COMMAND DECK", "01  /  04") }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF102747), Color(0xFF111116)))).border(1.dp, RedDim.copy(alpha = .8f), RoundedCornerShape(18.dp)).padding(15.dp)) {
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
                                focusedBorderColor = Red, unfocusedBorderColor = Color(0xFF243B5B),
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
                item { SectionHeading(if (tab == "MEMORY") "LEARNING MEMORY" else if (tab == "TASKS") "MISSION QUEUE" else if (tab == "DOWNLOADS") "MEDIA DOWNLOADS" else "SYSTEM MODULES", "LIVE") }
                if (tab == "DOWNLOADS") {
                    item { MediaDownloaderPanel(context, initialUrl = sharedUrl, onUrlLoaded = onSharedUrlConsumed) }
                } else if (tab == "AI") {
                    item {
                        HybridBrainPanel(context = context, onSpeak = onSpeak)
                    }
                } else if (tab == "MEMORY") {
                    if (lessons.isEmpty()) item { EmptyPanel("NO LESSONS RECORDED", "When a mistake happens, record the cause and the prevention rule here.") }
                    items(lessons.take(20)) { lesson ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).border(1.dp, Color(0xFF172B49), RoundedCornerShape(12.dp)).padding(13.dp), verticalAlignment = Alignment.Top) {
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
                    item { CreatorStudioPanel(context) }
                } else if (tab == "AGENTS") {
                    item { UltronAgentPanel(context) }
                } else if (tab == "SECURITY") {
                    item { UltronSecurityLabPanel() }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ModuleTile("AI THINKING CORE", "Open the hybrid AI assistant", Icons.Default.AutoAwesome) { tab = "AI" }
                            ModuleTile("MEDIA DOWNLOADER", "Download direct media links to this phone", Icons.Default.Download) { tab = "DOWNLOADS" }
                            ModuleTile("CREATOR STUDIO", "Import and preview your own video footage", Icons.Default.Movie) { tab = "STUDIO"; heard = "CREATOR STUDIO READY" }
                            ModuleTile("CHANNEL COMMAND", "Manage channels after account authorization", Icons.Default.VideoLibrary) { heard = "CHANNEL CONTROL SELECTED" }
                            ModuleTile("AI AGENT COORDINATOR", "Break a mission into specialist work streams", Icons.Default.AccountTree) { tab = "AGENTS" }
                            ModuleTile("ETHICAL SECURITY LAB", "Validate authorised testing scope before lab activity", Icons.Default.Security) { tab = "SECURITY" }
                            ModuleTile("AUTOMATION ENGINE", "Task orchestration and scheduled jobs", Icons.Default.AccountTree) { heard = "AUTOMATION ENGINE SELECTED" }
                        }
                    }
                }
                item {
                    Text("LOCAL CORE  •  ONLINE AI OPTIONAL  •  USER CONTROLLED", color = Muted.copy(alpha = .65f), fontSize = 8.sp, letterSpacing = 1.sp)
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().widthIn(max = 840.dp).background(Color(0xF20A1424)).border(1.dp, Color(0xFF1C3558)).navigationBarsPadding().padding(horizontal = if (compactLayout) 2.dp else 5.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem("CORE", tab == "CORE", Icons.Default.Bolt, compactLayout) { tab = "CORE" }
                NavItem("AI", tab == "AI", Icons.Default.AutoAwesome, compactLayout) { tab = "AI" }
                NavItem("TASKS", tab == "TASKS", Icons.Default.Checklist, compactLayout) { tab = "TASKS" }
                NavItem("MEMORY", tab == "MEMORY", Icons.Default.Psychology, compactLayout) { tab = "MEMORY" }
                NavItem("STUDIO", tab == "STUDIO", Icons.Default.Movie, compactLayout) { tab = "STUDIO"; heard = "CREATOR STUDIO READY" }
                NavItem("DOWNLOADS", tab == "DOWNLOADS", Icons.Default.Download, compactLayout) { tab = "DOWNLOADS" }
            }
        }
    }
}

@Composable
private fun RoboticCore(listening: Boolean, coreSize: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val infinite = rememberInfiniteTransition(label = "ultron")
    val pulse by infinite.animateFloat(.94f, 1.04f, infiniteRepeatable(tween(1250, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val rotation by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "rotation")
    Box(Modifier.size(coreSize).clickable { onClick() }, contentAlignment = Alignment.Center) {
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
        Box(Modifier.size((154*pulse).dp).shadow(28.dp, CircleShape).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF70B7FF), Color(0xFF1E64D8), Color(0xFF102A52), Color(0xFF081426)))).border(2.dp, Red.copy(alpha = .9f), CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Memory, null, tint = White, modifier = Modifier.size(43.dp))
                Spacer(Modifier.height(5.dp))
                Text(if (listening) "LISTENING" else "IGRIS", color = White, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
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
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(Panel).border(1.dp, Color(0xFF172B49), RoundedCornerShape(13.dp)).padding(11.dp)) {
        Text(label, color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
        Text(value, color = White, fontSize = 23.sp, fontWeight = FontWeight.Black)
        Text(foot, color = Red, fontSize = 7.sp, letterSpacing = .5.sp)
    }
}
@Composable
private fun TaskRow(task: UltronTask, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).border(1.dp, if (task.done) Green.copy(alpha = .35f) else Color(0xFF172B49), RoundedCornerShape(12.dp)).clickable { onToggle() }.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (task.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null, tint = if (task.done) Green else Red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(task.title, color = if (task.done) Muted else White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(if (task.done) "DONE" else "OPEN", color = if (task.done) Green else Red, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}
@Composable
private fun EmptyPanel(title: String, body: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).border(1.dp, Color(0xFF172B49), RoundedCornerShape(14.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Inbox, null, tint = Red, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(8.dp)); Text(title, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp)); Text(body, color = Muted, fontSize = 10.sp)
    }
}
@Composable
private fun ModuleTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Brush.horizontalGradient(listOf(Panel2, Panel))).border(1.dp, Color(0xFF172B49), RoundedCornerShape(13.dp)).clickable { onClick() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
private fun RowScope.NavItem(label: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, compact: Boolean, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).clickable { onClick() }.padding(horizontal = if (compact) 1.dp else 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (selected) Red else Muted, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (selected) White else Muted, fontSize = 7.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, letterSpacing = .4.sp)
    }
}
