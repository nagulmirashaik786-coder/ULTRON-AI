package com.ultron.ai

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Black = Color(0xFF090909)
private val Panel = Color(0xFF171717)
private val Red = Color(0xFFE53935)
private val White = Color(0xFFF5F5F5)
private val Muted = Color(0xFFAAAAAA)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent { UltronScreen(onSpeak = { speak(it) }) }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("en", "IN")
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron_reply")
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun UltronScreen(onSpeak: (String) -> Unit) {
    var heardText by remember { mutableStateOf("Your assistant is ready.") }
    var listening by remember { mutableStateOf(false) }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        listening = false
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            heardText = spoken
            onSpeak("You said: $spoken")
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Black,
            surface = Panel,
            primary = Red,
            onBackground = White,
            onSurface = White
        )
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(Black).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("ULTRON", color = Red, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Text("PERSONAL AI CONTROL CENTER", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(112.dp).background(Color(0xFF351010), RoundedCornerShape(56.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = Red, modifier = Modifier.size(52.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(if (listening) "LISTENING..." else "SYSTEM ONLINE", color = Red, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(heardText, color = White)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                listening = true
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ULTRON")
                                }
                                try { speechLauncher.launch(intent) } catch (_: Exception) {
                                    listening = false
                                    heardText = "Speech recognition is not available on this device."
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Red)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("TALK TO ULTRON")
                        }
                    }
                }
            }
            item { SectionCard("AI ASSISTANT", "Voice input and spoken replies are ready. Connect an AI provider to enable intelligent answers.") }
            item { SectionCard("YOUTUBE CHANNELS", "Channel dashboard placeholder. Secure Google sign-in and YouTube API setup will be added next.") }
            item { SectionCard("VIDEO STUDIO", "Plan videos and prepare drafts. Nothing will be published without your approval.") }
            item { SectionCard("APPROVAL QUEUE", "Your approval step will be required before any upload or publishing action.") }
            item {
                Text("ULTRON v1.0 • Built for Android", color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, description: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, color = Red, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(7.dp))
            Text(description, color = White, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}
