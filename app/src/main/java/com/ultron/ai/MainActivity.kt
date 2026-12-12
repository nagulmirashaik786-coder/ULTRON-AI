package com.ultron.ai

import android.content.Intent
import android.os.Bundle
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val Void = Color(0xFF030305)
private val Panel = Color(0xFF10141B)
private val NeonRed = Color(0xFFFF1735)
private val Ice = Color(0xFFEAF2FA)
private val Steel = Color(0xFF8493A5)
private val Cyan = Color(0xFF57D7E8)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent { UltronScreen { text -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron_reply") } }
    }
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("en", "IN")
    }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}

@Composable
private fun UltronScreen(onSpeak: (String) -> Unit) {
    var heardText by remember { mutableStateOf("ALL SYSTEMS NOMINAL") }
    var listening by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf("HOME") }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        listening = false
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) { heardText = spoken.uppercase(Locale.getDefault()); onSpeak("You said: $spoken") }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = NeonRed, background = Void, surface = Panel, onBackground = Ice, onSurface = Ice)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF111722), Void, Color(0xFF090B10))))) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ULTRON", color = Ice, fontSize = 29.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                            Text("AUTONOMOUS COMMAND INTELLIGENCE", color = Steel, fontSize = 9.sp, letterSpacing = 2.sp)
                        }
                        Row(Modifier.clip(RoundedCornerShape(30.dp)).background(Color(0xFF18231F)).border(1.dp, Color(0xFF285D48), RoundedCornerShape(30.dp)).padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(Color(0xFF4BEB9A), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text("ONLINE", color = Color(0xFF7EF0B4), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }
                }
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        HudCore(listening) {
                            listening = true
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ULTRON")
                            }
                            try { speechLauncher.launch(intent) } catch (_: Exception) {
                                listening = false
                                heardText = "VOICE SERVICE UNAVAILABLE"
                            }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (listening) "VOICE CHANNEL ACTIVE" else heardText.take(72), color = if (listening) NeonRed else Steel, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, textAlign = TextAlign.Center)
                        Text("VOICE LINK  /  TAP CORE TO ACTIVATE", color = Steel.copy(alpha = 0.65f), fontSize = 9.sp, letterSpacing = 1.6.sp)
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("TACTICAL CONTROL GRID", color = Ice, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Spacer(Modifier.weight(1f))
                        Text("01 / 04", color = NeonRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            HudTile("AI ASSISTANT", "Talk • Ask • Create", Icons.Default.AutoAwesome, Modifier.weight(1f)) { activeTab = "AI" }
                            HudTile("CREATOR STUDIO", "Shorts • Long videos", Icons.Default.VideoLibrary, Modifier.weight(1f)) { activeTab = "STUDIO" }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            HudTile("CHANNEL CONTROL", "YouTube • Instagram", Icons.Default.YouTube, Modifier.weight(1f)) { activeTab = "CHANNELS" }
                            HudTile("SYSTEM SETTINGS", "Voice • Permissions", Icons.Default.Tune, Modifier.weight(1f)) { activeTab = "SETTINGS" }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF281018), Color(0xFF151922)))).border(1.dp, Color(0xFFB90920).copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.GraphicEq, null, tint = NeonRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("SYSTEM ACTIVITY", color = Ice, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            when (activeTab) {
                                "AI" -> "AI ASSISTANT MODULE SELECTED"
                                "STUDIO" -> "CREATOR STUDIO MODULE SELECTED"
                                "CHANNELS" -> "CHANNEL CONTROL MODULE SELECTED"
                                "SETTINGS" -> "SYSTEM SETTINGS MODULE SELECTED"
                                else -> "STANDING BY FOR AUTHORIZED COMMAND."
                            },
                            color = Steel, fontSize = 11.sp, letterSpacing = 0.7.sp
                        )
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ULTRON SENTINEL CORE  /  PROTOTYPE 01", color = Steel.copy(alpha = 0.65f), fontSize = 9.sp, letterSpacing = 1.3.sp)
                        Spacer(Modifier.weight(1f))
                        Text("V 1.0.0", color = NeonRed.copy(alpha = 0.8f), fontSize = 9.sp)
                    }
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xF20A0D12)).border(1.dp, Color(0xFF252C37)).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically
            ) {
                BottomItem("HOME", activeTab == "HOME", Icons.Default.SmartToy) { activeTab = "HOME" }
                BottomItem("AI", activeTab == "AI", Icons.Default.AutoAwesome) { activeTab = "AI" }
                BottomItem("STUDIO", activeTab == "STUDIO", Icons.Default.PlayArrow) { activeTab = "STUDIO" }
                BottomItem("CHANNELS", activeTab == "CHANNELS", Icons.Default.YouTube) { activeTab = "CHANNELS" }
                BottomItem("SETTINGS", activeTab == "SETTINGS", Icons.Default.Settings) { activeTab = "SETTINGS" }
            }
        }
    }
}

@Composable
private fun HudCore(listening: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "corePulse")
    val pulse by transition.animateFloat(0.88f, 1.06f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    Box(Modifier.size(258.dp).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension * 0.43f
            drawCircle(NeonRed.copy(alpha = 0.05f), radius = r * 1.22f)
            drawCircle(NeonRed.copy(alpha = 0.13f), radius = r, style = Stroke(1.2.dp.toPx()))
            drawArc(NeonRed, 205f, 130f, false, Offset(c.x-r, c.y-r), androidx.compose.ui.geometry.Size(r*2, r*2), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            drawArc(Cyan.copy(alpha = 0.8f), 25f, 72f, false, Offset(c.x-r*0.88f, c.y-r*0.88f), androidx.compose.ui.geometry.Size(r*1.76f, r*1.76f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(NeonRed.copy(alpha = 0.4f), radius = r*0.69f, style = Stroke(1.dp.toPx()))
            for (i in 0 until 48) {
                val a = Math.toRadians(i * 7.5)
                val inner = r * 1.05f
                val outer = if (i % 4 == 0) r * 1.15f else r * 1.09f
                val p1 = Offset(c.x + cos(a).toFloat()*inner, c.y + sin(a).toFloat()*inner)
                val p2 = Offset(c.x + cos(a).toFloat()*outer, c.y + sin(a).toFloat()*outer)
                drawLine(if (i % 4 == 0) NeonRed else Steel.copy(alpha = 0.55f), p1, p2, if (i % 4 == 0) 2.dp.toPx() else 1.dp.toPx())
            }
        }
        Box(Modifier.size((146 * pulse).dp).shadow(22.dp, CircleShape).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFFF6A76), Color(0xFF9E1025), Color(0xFF310912), Color(0xFF100D13)))).border(2.dp, NeonRed.copy(alpha = 0.8f), CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Mic, "Speak to ULTRON", tint = Ice, modifier = Modifier.size(39.dp))
                Spacer(Modifier.height(4.dp))
                Text(if (listening) "LISTENING" else "ULTRON", color = Ice, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("CORE", color = Ice.copy(alpha = 0.7f), fontSize = 8.sp, letterSpacing = 3.sp)
            }
        }
    }
}

@Composable
private fun HudTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Color(0xFF1B222D), Color(0xFF0D1118)))).border(1.dp, Color(0xFF303A48), RoundedCornerShape(15.dp)).clickable { onClick() }.padding(14.dp)) {
        Icon(icon, null, tint = NeonRed, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(13.dp))
        Text(title, color = Ice, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Steel, fontSize = 9.sp)
    }
}

@Composable
private fun BottomItem(label: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = if (selected) NeonRed else Steel, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (selected) Ice else Steel, fontSize = 7.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, letterSpacing = 0.3.sp)
    }
}
