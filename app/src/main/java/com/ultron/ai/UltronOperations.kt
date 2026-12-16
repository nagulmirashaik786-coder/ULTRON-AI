package com.ultron.ai

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.atomic.AtomicBoolean

private val OpsPanel = Color(0xFF111116)
private val OpsRed = Color(0xFF2F80FF)
private val OpsMuted = Color(0xFF9B9298)
private val OpsWhite = Color(0xFFF5F3F4)

data class AgentWork(val specialist: String, val responsibility: String, val output: String)

object UltronAgentOrchestrator {
    private val securityTerms = listOf("hack", "pentest", "security", "vulnerability", "scan", "audit")
    private val mediaTerms = listOf("video", "reel", "short", "edit", "caption", "music", "voice-over")
    private val researchTerms = listOf("research", "compare", "study", "explain", "analyse", "analyze")
    private val codingTerms = listOf("code", "build", "debug", "app", "implement", "error")

    fun plan(mission: String): List<AgentWork> {
        val text = mission.trim().lowercase()
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<AgentWork>()
        result += AgentWork("MISSION LEAD", "Define the requested outcome, constraints and completion criteria.", "Mission brief and acceptance checklist")
        if (researchTerms.any(text::contains)) result += AgentWork("RESEARCH SPECIALIST", "Gather evidence and distinguish facts from assumptions.", "Evidence summary with source notes")
        if (codingTerms.any(text::contains)) result += AgentWork("ENGINEERING SPECIALIST", "Inspect existing code, preserve working features and plan compatible changes.", "Implementation plan and test cases")
        if (mediaTerms.any(text::contains)) result += AgentWork("CREATOR SPECIALIST", "Plan media editing, audio, captions and export requirements.", "Media workflow and export checklist")
        if (securityTerms.any(text::contains)) result += AgentWork("SECURITY SPECIALIST", "Check authorisation, target scope, safety boundaries and test evidence.", "Permission-gated security test plan")
        result += AgentWork("QUALITY SPECIALIST", "Review outputs, failure cases and acceptance criteria.", "Test report and unresolved-risk list")
        return result.distinctBy { it.specialist }
    }
}

@Composable
fun UltronAgentPanel(context: Context) {
    var mission by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf(emptyList<AgentWork>()) }
    val initialConfig = remember { HermesAgentClient.config(context) }
    var baseUrl by remember { mutableStateOf(initialConfig.baseUrl) }
    var apiKey by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(initialConfig.hasKey) }
    var status by remember { mutableStateOf("HERMES NOT CHECKED") }
    var output by remember { mutableStateOf("") }
    var pendingApproval by remember { mutableStateOf<HermesPendingApproval?>(null) }
    var runId by remember { mutableStateOf(HermesAgentClient.savedRunId(context)) }
    var busy by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val polling = remember { AtomicBoolean(false) }

    fun refreshRun() {
        if (runId.isBlank() || busy) return
        busy = true
        Thread {
            try {
                val snapshot = HermesAgentClient.getRun(context, runId)
                mainHandler.post {
                    status = "RUN STATUS: ${snapshot.status.uppercase()}"
                    if (snapshot.output.isNotBlank()) output = snapshot.output
                    if (snapshot.error.isNotBlank()) output = snapshot.error
                    pendingApproval = snapshot.pendingApproval
                    busy = false
                }
            } catch (e: Exception) {
                mainHandler.post { status = "STATUS CHECK FAILED: ${e.message ?: "connection error"}"; busy = false }
            }
        }.start()
    }

    Column(Modifier.fillMaxWidth().background(OpsPanel, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF174EA6), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row { Icon(Icons.Default.AccountTree, null, tint = OpsRed); Spacer(Modifier.width(8.dp)); Text("IGRIS • HERMES AGENT", color = OpsWhite, fontWeight = FontWeight.Bold) }
        Text("Connects to the official Hermes Gateway API. Run status and cancellation are checked against the live server; this panel never fakes an online state.", color = OpsMuted, fontSize = 10.sp)
        OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it.take(240) }, modifier = Modifier.fillMaxWidth(), label = { Text("Hermes server URL") }, singleLine = true)
        OutlinedTextField(
            value = apiKey, onValueChange = { apiKey = it.take(500) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (hasKey) "Hermes API key (blank keeps saved key)" else "Hermes API key") },
            singleLine = true, visualTransformation = PasswordVisualTransformation()
        )
        Button(onClick = {
            try {
                HermesAgentClient.saveConfig(context, baseUrl, apiKey)
                apiKey = ""
                hasKey = true
                status = "SETTINGS SAVED • CHECK CONNECTION"
            } catch (e: Exception) { status = e.message ?: "Could not save Hermes settings" }
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = OpsRed)) {
            Text("SAVE HERMES CONNECTION")
        }
        OutlinedButton(onClick = {
            if (!busy) {
                busy = true
                Thread {
                    try {
                        val result = HermesAgentClient.checkConnection(context)
                        mainHandler.post { status = result; busy = false }
                    } catch (e: Exception) {
                        mainHandler.post { status = "OFFLINE / NOT READY • ${e.message ?: "connection failed"}"; busy = false }
                    }
                }.start()
            }
        }, enabled = !busy && hasKey, modifier = Modifier.fillMaxWidth()) { Text("TEST LIVE HERMES CONNECTION") }
        Divider(color = Color(0xFF263B59))
        Text("MISSION INPUT", color = OpsRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = mission, onValueChange = { mission = it.take(4000) }, modifier = Modifier.fillMaxWidth(), label = { Text("Describe the work for Hermes") }, minLines = 2, maxLines = 5)
        Button(onClick = {
            if (mission.isNotBlank() && !busy && hasKey) {
                busy = true
                output = ""
                status = "SUBMITTING MISSION TO HERMES..."
                Thread {
                    try {
                        val id = HermesAgentClient.submitRun(context, mission)
                        polling.set(true)
                        mainHandler.post { runId = id; status = "HERMES RUN STARTED • ${id.take(18)}" }
                        var terminal = false
                        val started = System.currentTimeMillis()
                        while (!terminal && System.currentTimeMillis() - started < 20 * 60 * 1000L && polling.get()) {
                            Thread.sleep(2000)
                            val snapshot = HermesAgentClient.getRun(context, id)
                            val state = snapshot.status.lowercase()
                            terminal = state in setOf("completed", "failed", "cancelled", "interrupted")
                            mainHandler.post {
                                status = "HERMES: ${state.uppercase()}"
                                if (snapshot.output.isNotBlank()) output = snapshot.output
                                if (snapshot.error.isNotBlank()) output = snapshot.error
                                pendingApproval = snapshot.pendingApproval
                                if (terminal) busy = false
                            }
                        }
                        if (!terminal && polling.get()) mainHandler.post {
                            status = "RUN STILL MAY BE ACTIVE • USE REFRESH STATUS"
                            busy = false
                        }
                    } catch (e: Exception) {
                        mainHandler.post { status = "HERMES RUN FAILED • ${e.message ?: "unknown error"}"; busy = false }
                    } finally { polling.set(false) }
                }.start()
            }
        }, enabled = mission.isNotBlank() && !busy && hasKey, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = OpsRed)) {
            Text(if (busy) "HERMES WORKING..." else "START REAL HERMES AGENT RUN")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { refreshRun() }, enabled = runId.isNotBlank() && !busy, modifier = Modifier.weight(1f)) { Text("REFRESH STATUS") }
            OutlinedButton(onClick = {
                if (runId.isNotBlank()) {
                    polling.set(false)
                    busy = true
                    Thread {
                        try {
                            HermesAgentClient.stopRun(context, runId)
                            mainHandler.post { status = "CANCELLATION REQUEST SENT"; busy = false }
                        } catch (e: Exception) {
                            mainHandler.post { status = "CANCEL FAILED • ${e.message ?: "unknown error"}"; busy = false }
                        }
                    }.start()
                }
            }, enabled = runId.isNotBlank(), modifier = Modifier.weight(1f)) { Text("STOP RUN") }
        }
        Text(status, color = if (status.startsWith("CONNECTED")) Color(0xFF5FE0A0) else OpsMuted, fontSize = 9.sp)
        if (runId.isNotBlank()) Text("LAST RUN ID: $runId", color = OpsMuted, fontSize = 8.sp)
        pendingApproval?.let { approval ->
            Column(Modifier.fillMaxWidth().background(Color(0xFF33290D), RoundedCornerShape(10.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HERMES NEEDS YOUR APPROVAL", color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(approval.summary, color = OpsWhite, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val selected = approval
                        busy = true
                        Thread {
                            try {
                                HermesAgentClient.resolveApproval(context, runId, selected, true)
                                mainHandler.post { pendingApproval = null; status = "APPROVED ONCE • HERMES RESUMING"; busy = false }
                            } catch (e: Exception) {
                                mainHandler.post { status = "APPROVAL FAILED • ${e.message ?: "unknown error"}"; busy = false }
                            }
                        }.start()
                    }, enabled = !busy, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF207A55))) { Text("APPROVE ONCE") }
                    OutlinedButton(onClick = {
                        val selected = approval
                        busy = true
                        Thread {
                            try {
                                HermesAgentClient.resolveApproval(context, runId, selected, false)
                                mainHandler.post { pendingApproval = null; status = "DENIED • HERMES RESUMING"; busy = false }
                            } catch (e: Exception) {
                                mainHandler.post { status = "DENIAL FAILED • ${e.message ?: "unknown error"}"; busy = false }
                            }
                        }.start()
                    }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("DENY") }
                }
            }
        }
        if (output.isNotBlank()) {
            Divider(color = Color(0xFF263B59))
            Text("HERMES RESULT", color = OpsRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(output, color = OpsWhite, fontSize = 11.sp)
        }
        Divider(color = Color(0xFF263B59))
        Text("LOCAL MISSION BREAKDOWN (PREVIEW ONLY)", color = OpsRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Button(onClick = { plan = UltronAgentOrchestrator.plan(mission) }, enabled = mission.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF174EA6))) { Text("PREVIEW SPECIALIST WORK PLAN") }
        plan.forEachIndexed { index, work ->
            Column(Modifier.fillMaxWidth().background(Color(0xFF0B1B33), RoundedCornerShape(10.dp)).padding(12.dp)) {
                Text("${index + 1}. ${work.specialist}", color = OpsRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(work.responsibility, color = OpsWhite, fontSize = 11.sp)
                Text("OUTPUT: ${work.output}", color = OpsMuted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
fun UltronSecurityLabPanel() {
    var target by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var authorised by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("No target has been checked.") }
    var allowed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(OpsPanel, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF174EA6), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row { Icon(Icons.Default.Security, null, tint = OpsRed); Spacer(Modifier.width(8.dp)); Text("ETHICAL SECURITY LAB", color = OpsWhite, fontWeight = FontWeight.Bold) }
        Text("Scope pre-check only. This screen does not run a scan or attack.", color = OpsMuted, fontSize = 10.sp)
        OutlinedTextField(value = target, onValueChange = { target = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Single hostname or IPv4 address") }, singleLine = true)
        OutlinedTextField(value = purpose, onValueChange = { purpose = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Authorised testing purpose") }, minLines = 2, maxLines = 3)
        Row {
            Checkbox(checked = authorised, onCheckedChange = { authorised = it }, colors = CheckboxDefaults.colors(checkedColor = OpsRed))
            Text("I own this system or have written permission to test it.", color = OpsWhite, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp))
        }
        Button(onClick = {
            val check = SecurityScopeRules.validate(target, authorised, purpose)
            allowed = check.allowed
            result = check.message
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = OpsRed)) { Text("VALIDATE AUTHORISED SCOPE") }
        Text(result, color = if (allowed) Color(0xFF5FE0A0) else OpsMuted, fontSize = 10.sp)
    }
}
