package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.RaniLanguage
import com.example.engine.AgentOrchestrationState
import com.example.engine.CreatorAgentRole
import com.example.engine.MemoryEngineState
import com.example.engine.MobileAutomationState
import com.example.engine.SelfRecoveryState
import com.example.engine.ServerManagementState
import com.example.engine.VoiceIntelligenceState
import com.example.engine.WakeWordState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SaffronGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WakeWordEnginePanel(
    state: WakeWordState,
    onToggleEnabled: (Boolean) -> Unit,
    onSetStandby: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onAddCustomPhrase: (String) -> Unit,
    onRemoveCustomPhrase: (String) -> Unit,
    onTestPhrase: (String) -> Unit,
    onWakeNow: () -> Unit
) {
    var phraseInput by rememberSaveable { mutableStateOf("") }
    var testInput by rememberSaveable { mutableStateOf("Hey Rani, aaj ka mausam batao") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(
            1.dp,
            Brush.horizontalGradient(listOf(ElectricCyan.copy(alpha = 0.55f), EmeraldSuccess.copy(alpha = 0.5f))),
            RoundedCornerShape(22.dp)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Hearing, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "4. Wake Word Engine",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Say \"Rani\", \"رانی\", or \"Hey Rani\" to wake hands-free",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("wake_engine_enabled_switch")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMetricPill("Status", if (state.standbyActive) "Standby" else "Awake", if (state.standbyActive) SaffronGold else EmeraldSuccess, Modifier.weight(1f))
                EngineMetricPill("Triggers", "${state.triggerCount}", ElectricCyan, Modifier.weight(1f))
                EngineMetricPill("Live RMS", String.format(Locale.US, "%.2f", state.currentMicRms), NeonViolet, Modifier.weight(1f))
            }

            Text(
                text = "Wake Sensitivity Threshold: ${String.format(Locale.US, "%.3f", state.sensitivityThreshold)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
            Slider(
                value = state.sensitivityThreshold,
                onValueChange = onSensitivityChange,
                valueRange = 0.02f..0.12f,
                modifier = Modifier.testTag("wake_sensitivity_slider")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { if (state.standbyActive) onWakeNow() else onSetStandby(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.standbyActive) EmeraldSuccess else SaffronGold,
                        contentColor = MidnightIndigo
                    ),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("wake_standby_toggle_button")
                ) {
                    Text(if (state.standbyActive) "Wake Rani Now" else "Enter Wake Standby", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF141132))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Custom Wake Phrases & Phrase Tester", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = phraseInput,
                    onValueChange = { phraseInput = it },
                    placeholder = { Text("Add phrase (e.g. Suno Rani)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("wake_custom_phrase_input")
                )
                IconButton(
                    onClick = {
                        if (phraseInput.isNotBlank()) {
                            onAddCustomPhrase(phraseInput)
                            phraseInput = ""
                        }
                    },
                    modifier = Modifier.size(48.dp).background(ElectricCyan, RoundedCornerShape(12.dp)).testTag("wake_add_phrase_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add custom wake phrase", tint = MidnightIndigo)
                }
            }

            if (state.customPhrases.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.customPhrases.forEach { p ->
                        FilterChip(
                            selected = true,
                            onClick = { onRemoveCustomPhrase(p) },
                            label = { Text("$p ×") }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = testInput,
                onValueChange = { testInput = it },
                label = { Text("Test transcript against Wake Engine") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("wake_test_input")
            )
            OutlinedButton(
                onClick = { onTestPhrase(testInput) },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wake_test_button")
            ) {
                Text("Test Wake Phrase Detection")
            }
            if (state.lastTestResult.isNotBlank()) {
                Text(state.lastTestResult, style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
            }
            if (state.lastPhraseHeard.isNotBlank()) {
                Text(
                    "Last woken by: \"${state.lastPhraseHeard}\" (${formatEngineClock(state.lastTriggeredAtMs)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess
                )
            }
        }
    }
}

@Composable
fun MemoryEnginePanel(
    state: MemoryEngineState,
    onSearchQueryChange: (String) -> Unit,
    onSaveMemory: (title: String, content: String, category: String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onExtractFromConversation: () -> Unit
) {
    var memTitle by rememberSaveable { mutableStateOf("") }
    var memContent by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Personal") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.dp, NeonViolet.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = NeonViolet)
                Spacer(modifier = Modifier.width(8.dp))
                Text("5. Memory Engine", style = MaterialTheme.typography.titleMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMetricPill("Memories", "${state.totalMemories}", EmeraldSuccess, Modifier.weight(1f))
                EngineMetricPill("Chat Turns", "${state.totalConversations}", ElectricCyan, Modifier.weight(1f))
                EngineMetricPill("Categories", "${state.categoryCounts.size}", SaffronGold, Modifier.weight(1f))
            }

            Button(
                onClick = onExtractFromConversation,
                enabled = !state.isExtracting,
                colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("memory_auto_extract_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.isExtracting) "Learning from chats…" else "Auto-Learn from Conversations", fontWeight = FontWeight.Bold)
            }
            if (state.lastExtractionStatus.isNotBlank()) {
                Text(state.lastExtractionStatus, style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
            }
        }
    }

    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF141132))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Store New Memory", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Personal", "Work", "Preference", "Routine").forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
            OutlinedTextField(
                value = memTitle,
                onValueChange = { memTitle = it },
                placeholder = { Text("Memory title (e.g. Favorite City)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("memory_title_input")
            )
            OutlinedTextField(
                value = memContent,
                onValueChange = { memContent = it },
                placeholder = { Text("Details to remember permanently…") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("memory_content_input")
            )
            Button(
                onClick = {
                    if (memTitle.isNotBlank() || memContent.isNotBlank()) {
                        onSaveMemory(memTitle, memContent, selectedCategory)
                        memTitle = ""
                        memContent = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("memory_save_button")
            ) {
                Text("Save Memory", fontWeight = FontWeight.Bold)
            }
        }
    }

    OutlinedTextField(
        value = state.searchQuery,
        onValueChange = onSearchQueryChange,
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        placeholder = { Text("Search memories & previous chats…") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("memory_search_input")
    )

    state.matchedMemories.take(12).forEach { mem ->
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth().border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("[${mem.category}] ${mem.title}", style = MaterialTheme.typography.labelLarge, color = ElectricCyan, fontWeight = FontWeight.Bold)
                    Text(mem.content, style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
                IconButton(onClick = { onDeleteMemory(mem.id) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = LotusCoral)
                }
            }
        }
    }
}

@Composable
fun VoiceIntelligencePanel(
    state: VoiceIntelligenceState,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSelectLanguage: (RaniLanguage) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onTestVoiceSample: () -> Unit,
    onAnalyzeConversation: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("6. Voice Intelligence Engine", style = MaterialTheme.typography.titleMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                    Text("Speech tuning, multilingual switching & tone intelligence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RaniLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = state.primaryLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.nativeName) }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto Switch (Urdu / Roman Urdu / English / Hindi)", style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = state.autoLanguageSwitch, onCheckedChange = onToggleAutoSwitch)
            }

            Text("Speech Speed: ${String.format(Locale.US, "%.2fx", state.speechRate)}", style = MaterialTheme.typography.labelMedium, color = Color.White)
            Slider(value = state.speechRate, onValueChange = onRateChange, valueRange = 0.7f..1.5f)

            Text("Voice Pitch: ${String.format(Locale.US, "%.2fx", state.pitch)}", style = MaterialTheme.typography.labelMedium, color = Color.White)
            Slider(value = state.pitch, onValueChange = onPitchChange, valueRange = 0.8f..1.35f)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onTestVoiceSample,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("voice_intel_test_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Voice")
                }
                Button(
                    onClick = onAnalyzeConversation,
                    enabled = !state.isAnalyzing,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("voice_intel_analyze_button")
                ) {
                    Text(if (state.isAnalyzing) "Analyzing…" else "Analyze Tone", fontWeight = FontWeight.Bold)
                }
            }

            state.errorNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LotusCoral) }

            state.lastReport?.let { rep ->
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF18143B), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Conversation Intelligence Report", style = MaterialTheme.typography.labelLarge, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                        Text("Languages: ${rep.detectedLanguagesSummary}", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text("Tone/Mood: ${rep.userMoodAndTone}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                        Text("Active Topics: ${rep.activeTopics}", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Text("Next Suggestion: ${rep.suggestedFollowUp}", style = MaterialTheme.typography.bodySmall, color = SaffronGold)
                    }
                }
            }
        }
    }
}

@Composable
fun AgentOrchestrationPanel(
    state: AgentOrchestrationState,
    defaultNiche: String,
    onToggleAutoApprove: (Boolean) -> Unit,
    onRunFullPipeline: (String) -> Unit,
    onOpenIndividualAgent: (Int) -> Unit
) {
    var nicheInput by rememberSaveable { mutableStateOf(defaultNiche.ifBlank { "AI & Tech Tips" }) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.dp, SaffronGold.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("7. Agent Orchestration (6 Creator Agents)", style = MaterialTheme.typography.titleMedium, color = SaffronGold, fontWeight = FontWeight.Bold)
            Text(state.currentStageLabel, style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
            if (state.isPipelineRunning) {
                LinearProgressIndicator(color = SaffronGold, modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(
                value = nicheInput,
                onValueChange = { nicheInput = it },
                label = { Text("Creator Niche / Topic") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agent_orch_niche_input")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Approve before Auto-Upload", style = MaterialTheme.typography.bodySmall, color = Color.White)
                Switch(checked = state.autoApprovePipeline, onCheckedChange = onToggleAutoApprove)
            }
            Button(
                onClick = { onRunFullPipeline(nicheInput) },
                enabled = !state.isPipelineRunning,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("agent_orch_run_all_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.isPipelineRunning) "Running 6-Agent Pipeline…" else "Run All 6 Agents End-to-End", fontWeight = FontWeight.Bold)
            }
        }
    }

    state.agentStatuses.forEach { item ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth().border(
                1.dp,
                if (item.isRunning) SaffronGold else ElectricCyan.copy(alpha = 0.3f),
                RoundedCornerShape(16.dp)
            )
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${item.role.number}. ${item.role.title} — ${item.statusLabel}", style = MaterialTheme.typography.labelLarge, color = if (item.isRunning) SaffronGold else Color.White, fontWeight = FontWeight.Bold)
                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = { onOpenIndividualAgent(item.role.number - 1) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Open")
                }
            }
        }
    }

    if (state.pipelineLogs.isNotEmpty()) {
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1B33))) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("6-Agent Execution Log", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                state.pipelineLogs.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun MobileAutomationPanel(
    state: MobileAutomationState,
    onRefreshSnapshot: () -> Unit,
    onRunRoutine: (String) -> Unit,
    onQuickAction: (String, String) -> Unit
) {
    var quickTarget by rememberSaveable { mutableStateOf("") }
    val snap = state.deviceSnapshot

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.dp, EmeraldSuccess.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = EmeraldSuccess)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("8. Mobile Automation Engine", style = MaterialTheme.typography.titleMedium, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onRefreshSnapshot, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device telemetry", tint = ElectricCyan)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMetricPill("Battery", "${snap.batteryPercent}%${if (snap.isCharging) " ⚡" else ""}", EmeraldSuccess, Modifier.weight(1f))
                EngineMetricPill("Volume", "${snap.mediaVolumePercent}%", ElectricCyan, Modifier.weight(1f))
                EngineMetricPill("Torch", if (snap.flashlightOn) "ON" else "OFF", SaffronGold, Modifier.weight(1f))
            }

            Text("Automated Phone Routines", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onRunRoutine("morning") },
                    enabled = !state.isRunningRoutine,
                    modifier = Modifier.height(48.dp).testTag("mobile_routine_morning")
                ) { Text("Good Morning") }
                Button(
                    onClick = { onRunRoutine("night") },
                    enabled = !state.isRunningRoutine,
                    modifier = Modifier.height(48.dp).testTag("mobile_routine_night")
                ) { Text("Night Sleep") }
                Button(
                    onClick = { onRunRoutine("driving") },
                    enabled = !state.isRunningRoutine,
                    modifier = Modifier.height(48.dp).testTag("mobile_routine_driving")
                ) { Text("Driving Prep") }
            }
        }
    }

    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF141132))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Quick Phone Controls", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = quickTarget,
                onValueChange = { quickTarget = it },
                placeholder = { Text("Optional contact/number/destination/time…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onQuickAction("flashlight", "") }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.FlashlightOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Torch")
                }
                OutlinedButton(onClick = { onQuickAction("volume_up", "") }, modifier = Modifier.height(48.dp)) { Text("Vol +") }
                OutlinedButton(onClick = { onQuickAction("volume_down", "") }, modifier = Modifier.height(48.dp)) { Text("Vol -") }
                OutlinedButton(onClick = { onQuickAction("wifi", "") }, modifier = Modifier.height(48.dp)) { Text("Wi-Fi") }
                OutlinedButton(onClick = { onQuickAction("bluetooth", "") }, modifier = Modifier.height(48.dp)) { Text("Bluetooth") }
                OutlinedButton(onClick = { onQuickAction("alarm", quickTarget) }, modifier = Modifier.height(48.dp)) { Text("Alarm") }
                OutlinedButton(onClick = { onQuickAction("maps", quickTarget) }, modifier = Modifier.height(48.dp)) { Text("Maps") }
                OutlinedButton(onClick = { onQuickAction("call", quickTarget) }, modifier = Modifier.height(48.dp)) { Text("Call") }
            }
        }
    }

    state.logs.take(8).forEach { log ->
        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF141132), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(log.routineName, style = MaterialTheme.typography.labelMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                    Text(formatEngineClock(log.timestampMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(log.stepsSummary, style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
        }
    }
}

@Composable
fun ServerManagementPanel(
    state: ServerManagementState,
    availableTextModels: List<String>,
    availableLiveModels: List<String>,
    onSelectTextModel: (String) -> Unit,
    onSelectLiveModel: (String) -> Unit,
    onToggleFailover: (Boolean) -> Unit,
    onProbeAll: (String) -> Unit,
    onReconnectLive: () -> Unit,
    onResetToken: () -> Unit,
    onSaveBackendConfig: (String, Int, Boolean, String) -> Unit = { _, _, _, _ -> },
    onSyncBackendConfig: () -> Unit = {},
    onVerifyTokenRoute: () -> Unit = {},
    onTestServerMonitor: () -> Unit = {},
    onRunRemoteEngineTask: (String) -> Unit = {},
    onConfirmRemoteBigAction: (Boolean) -> Unit = {},
    onSaveCustomLiveModels: (String, String) -> Unit = { _, _ -> },
    onRefreshLiveModels: () -> Unit = {}
) {
    var customHost by rememberSaveable { mutableStateOf("") }
    var backendUrlInput by rememberSaveable(state.backendBaseUrl) { mutableStateOf(state.backendBaseUrl) }
    var secondaryUrlInput by rememberSaveable(state.secondaryBaseUrl) { mutableStateOf(state.secondaryBaseUrl) }
    var remotePromptInput by rememberSaveable { mutableStateOf("") }
    var primaryLiveInput by rememberSaveable(state.activeLiveModel) { mutableStateOf(state.activeLiveModel) }
    var backupLiveInput by rememberSaveable(state.fallbackLiveModel) { mutableStateOf(state.fallbackLiveModel) }
    var selectedTimeoutMs by rememberSaveable(state.requestTimeoutMs) { mutableStateOf(state.requestTimeoutMs) }
    var autoHealthEnabled by rememberSaveable(state.autoHealthCheckEnabled) { mutableStateOf(state.autoHealthCheckEnabled) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Dns, contentDescription = "Server Management Control", tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("9. Server Management Control", style = MaterialTheme.typography.titleMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                    Text(state.lastActionNote, style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
                }
            }

            // Fly.io Primary + Second Company Backup Server Configuration
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF18143B),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Dual-Server Auto-Failover (HTTPS Only)",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = backendUrlInput,
                        onValueChange = { backendUrlInput = it },
                        label = { Text("Bari Rani Primary (Railway)") },
                        placeholder = { Text("https://muhammad-azam-production.up.railway.app") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_backend_url_input")
                    )
                    OutlinedTextField(
                        value = secondaryUrlInput,
                        onValueChange = { secondaryUrlInput = it },
                        label = { Text("Backup Server (Fly.io)") },
                        placeholder = { Text("https://muhammad-azam.fly.dev") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_secondary_url_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Timeout:", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        listOf(5_000, 8_000, 15_000, 25_000).forEach { ms ->
                            FilterChip(
                                selected = selectedTimeoutMs == ms,
                                onClick = { selectedTimeoutMs = ms },
                                label = { Text("${ms / 1000}s") },
                                modifier = Modifier.testTag("server_timeout_${ms / 1000}s")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto Health Check (/api/health)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Switch(
                            checked = autoHealthEnabled,
                            onCheckedChange = { autoHealthEnabled = it },
                            modifier = Modifier.testTag("server_auto_health_switch")
                        )
                    }
                    Text(
                        text = "Active: ${state.activeBackendRole.uppercase()} • Free Usage: ${state.freeUsageRemainingPct}% • Monitor: ${state.serverMonitorState} (${state.sleepingEnginesCount} sleeping)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.quotaExhausted) LotusCoral else EmeraldSuccess
                    )
                    Text(
                        text = state.failoverStatusNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = "Health: ${state.healthStatusLabel}" +
                            (if (state.healthHttpCode > 0) " • HTTP ${state.healthHttpCode}" else "") +
                            (if (state.backendLatencyMs > 0) " • ${state.backendLatencyMs} ms" else "") +
                            (if (state.backendVersion.isNotBlank()) " • v${state.backendVersion}" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.healthHttpCode in 200..299) EmeraldSuccess else SaffronGold
                    )
                    Text(
                        text = "Token Route: ${state.tokenRouteStatus}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveBackendConfig(backendUrlInput, selectedTimeoutMs, autoHealthEnabled, secondaryUrlInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("server_save_backend_button")
                        ) {
                            Text("Save Config", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSyncBackendConfig,
                            enabled = !state.isSyncingConfig,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("server_sync_backend_button")
                        ) {
                            Text(if (state.isSyncingConfig) "Syncing…" else "Sync Backend")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onVerifyTokenRoute,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("server_verify_token_button")
                        ) {
                            Text("Verify Token")
                        }
                        OutlinedButton(
                            onClick = onTestServerMonitor,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("server_test_monitor_button")
                        ) {
                            Text("Test Monitor")
                        }
                    }

                    // Wake-only-needed remote engine command
                    OutlinedTextField(
                        value = remotePromptInput,
                        onValueChange = { remotePromptInput = it },
                        label = { Text("Run Server Engine Task (wake → work → sleep)") },
                        placeholder = { Text("e.g., check server status or prepare backup") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_remote_task_input")
                    )
                    Button(
                        onClick = {
                            val cmd = remotePromptInput.trim().ifBlank { "Check server health and engine status" }
                            onRunRemoteEngineTask(cmd)
                            remotePromptInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("server_run_remote_engine_button")
                    ) {
                        Text("Run on Server (Auto-Sleep After)", fontWeight = FontWeight.Bold)
                    }

                    if (state.pendingRemoteApprovalId.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF2E1226),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, LotusCoral, RoundedCornerShape(12.dp))
                                .testTag("server_big_action_approval_card")
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Approval Needed: ${state.pendingRemoteApprovalAction}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LotusCoral,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onConfirmRemoteBigAction(true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("server_approve_big_action_button")
                                    ) {
                                        Text("Confirm")
                                    }
                                    OutlinedButton(
                                        onClick = { onConfirmRemoteBigAction(false) },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("server_cancel_big_action_button")
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            }
                        }
                    }

                    if (state.lastEngineRunAnswer.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0E0B26),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.lastEngineRunAnswer,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Force Fast Failover / Fallback Mode", style = MaterialTheme.typography.bodySmall, color = Color.White)
                Switch(checked = state.forceFallbackMode, onCheckedChange = onToggleFailover, modifier = Modifier.testTag("server_failover_switch"))
            }

            Text("Primary AI Reasoning Model", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableTextModels.forEach { m ->
                    FilterChip(
                        selected = state.activeTextModel == m,
                        onClick = { onSelectTextModel(m) },
                        label = { Text(m) }
                    )
                }
            }

            Text("Live Voice WebSocket Model (Primary / Backup)", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableLiveModels.forEach { m ->
                    FilterChip(
                        selected = state.activeLiveModel == m,
                        onClick = {
                            primaryLiveInput = m
                            onSelectLiveModel(m)
                        },
                        label = { Text(m, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            OutlinedTextField(
                value = primaryLiveInput,
                onValueChange = { primaryLiveInput = it },
                label = { Text("Primary Live Model (editable, no update needed)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("server_primary_live_model_input")
            )
            OutlinedTextField(
                value = backupLiveInput,
                onValueChange = { backupLiveInput = it },
                label = { Text("Backup Live Model") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("server_backup_live_model_input")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSaveCustomLiveModels(primaryLiveInput, backupLiveInput) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("server_save_live_models_button")
                ) {
                    Text("Save Models", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRefreshLiveModels,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("server_refresh_live_models_button")
                ) {
                    Text("Auto-Discover", maxLines = 1)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReconnectLive, modifier = Modifier.weight(1f).height(48.dp).testTag("server_reconnect_live_button")) {
                    Text("Reconnect Live")
                }
                OutlinedButton(onClick = onResetToken, modifier = Modifier.weight(1f).height(48.dp).testTag("server_reset_token_button")) {
                    Text(if (state.hasSessionResumptionToken) "Reset Token ✓" else "No Token")
                }
            }

            OutlinedTextField(
                value = customHost,
                onValueChange = { customHost = it },
                placeholder = { Text("Optional extra server host to probe (e.g. api.example.com)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_custom_host_input")
            )
            Button(
                onClick = { onProbeAll(customHost) },
                enabled = !state.isProbing,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("server_probe_button")
            ) {
                Text(if (state.isProbing) "Running Diagnostics…" else "Run Diagnostics & Probe All Servers", fontWeight = FontWeight.Bold)
            }
        }
    }

    state.endpoints.forEach { ep ->
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth().border(1.dp, (if (ep.reachable) EmeraldSuccess else LotusCoral).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (ep.reachable) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    contentDescription = ep.label,
                    tint = if (ep.reachable) EmeraldSuccess else LotusCoral
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("${ep.label} (${ep.host}:${ep.port})", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(ep.note, style = MaterialTheme.typography.bodySmall, color = if (ep.reachable) EmeraldSuccess else LotusCoral)
                }
            }
        }
    }
}

@Composable
fun SelfRecoveryPanel(
    state: SelfRecoveryState,
    onToggleAutoRecovery: (Boolean) -> Unit,
    onRunRecoveryNow: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.dp, EmeraldSuccess.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = EmeraldSuccess)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("10. Self Recovery Engine", style = MaterialTheme.typography.titleMedium, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                        Text("Automatically detects & fixes crashes, slow servers & failed tasks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Switch(checked = state.autoRecoveryEnabled, onCheckedChange = onToggleAutoRecovery, modifier = Modifier.testTag("self_recovery_switch"))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMetricPill("Auto-Heals", "${state.totalHealsSucceeded}/${state.totalHealsAttempted}", EmeraldSuccess, Modifier.weight(1f))
                EngineMetricPill("Mode", if (state.autoRecoveryEnabled) "Guarding" else "Manual", ElectricCyan, Modifier.weight(1f))
            }

            Text("Latest Action: ${state.lastHealSummary}", style = MaterialTheme.typography.bodySmall, color = Color.White)

            Button(
                onClick = onRunRecoveryNow,
                enabled = !state.isRecovering,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("self_recovery_run_button")
            ) {
                Icon(Icons.Rounded.BuildCircle, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.isRecovering) "Healing Systems…" else "Run Full Self-Recovery Now", fontWeight = FontWeight.Bold)
            }
        }
    }

    Text("Self-Healing Audit Log (${state.history.size})", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)

    if (state.history.isEmpty()) {
        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF141132), modifier = Modifier.fillMaxWidth()) {
            Text("All engines healthy — no faults needed repair yet.", style = MaterialTheme.typography.bodySmall, color = EmeraldSuccess, modifier = Modifier.padding(14.dp))
        }
    } else {
        state.history.take(15).forEach { rec ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF141132),
                modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldSuccess.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(rec.recoveryPlaybook, style = MaterialTheme.typography.labelLarge, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                        Text(formatEngineClock(rec.timestampMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Fault: ${rec.faultDetected}", style = MaterialTheme.typography.bodySmall, color = SaffronGold)
                    Text("Fix: ${rec.actionTaken}", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun EngineMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF191540), modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatEngineClock(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
}
