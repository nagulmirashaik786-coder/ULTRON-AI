package com.ultron.ai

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OpsPanel = Color(0xFF111116)
private val OpsRed = Color(0xFFFF2038)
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
fun UltronAgentPanel() {
    var mission by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf(emptyList<AgentWork>()) }
    Column(Modifier.fillMaxWidth().background(OpsPanel, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF8D1425), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row { Icon(Icons.Default.AccountTree, null, tint = OpsRed); Spacer(Modifier.width(8.dp)); Text("AGENT COORDINATOR", color = OpsWhite, fontWeight = FontWeight.Bold) }
        Text("Creates a specialist work plan on this device. It does not claim to run independent cloud agents.", color = OpsMuted, fontSize = 10.sp)
        OutlinedTextField(value = mission, onValueChange = { mission = it.take(1000) }, modifier = Modifier.fillMaxWidth(), label = { Text("Describe the mission") }, minLines = 2, maxLines = 4)
        Button(onClick = { plan = UltronAgentOrchestrator.plan(mission) }, enabled = mission.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = OpsRed)) { Text("GENERATE AGENT WORK PLAN") }
        plan.forEachIndexed { index, work ->
            Column(Modifier.fillMaxWidth().background(Color(0xFF1A1015), RoundedCornerShape(10.dp)).padding(12.dp)) {
                Text("\${index + 1}. \${work.specialist}", color = OpsRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(work.responsibility, color = OpsWhite, fontSize = 11.sp)
                Text("OUTPUT: \${work.output}", color = OpsMuted, fontSize = 9.sp)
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
    Column(Modifier.fillMaxWidth().background(OpsPanel, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF8D1425), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
