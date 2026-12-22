package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.AutoBuildArtifact
import com.example.engine.AutoBuildTargetKind
import com.example.engine.AutoBuilderState
import com.example.engine.CodeAgentMode
import com.example.engine.CodeAgentState
import com.example.engine.CodeTaskRecord
import com.example.engine.FeelingsEngineState
import com.example.engine.ProactiveEngine
import com.example.engine.ProactiveEngineState
import com.example.engine.ProactivePriority
import com.example.engine.ProactiveSuggestion
import com.example.engine.RaniEmotionState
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
fun FeelingsEnginePanel(
    state: FeelingsEngineState,
    onSelectEmotion: (RaniEmotionState) -> Unit,
    onToggleAdaptiveVoice: (Boolean) -> Unit,
    onSenseDeepMood: (String) -> Unit,
    onToggleEnabled: (Boolean) -> Unit = {}
) {
    var moodInput by rememberSaveable { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171133)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(LotusCoral.copy(alpha = 0.7f), NeonViolet.copy(alpha = 0.7f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Favorite, contentDescription = "Feelings Engine", tint = LotusCoral)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Feelings & Mood Engine",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.enabled) {
                                "Active • Mood: ${state.detectedMoodCategory.label}"
                            } else {
                                "Asleep by default • Mood: ${state.detectedMoodCategory.label}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.enabled) LotusCoral else SaffronGold
                        )
                    }
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("feelings_enabled_switch")
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF120D28),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Reply Style: ${state.detectedMoodCategory.replyStyleGuidance}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Voice-only detection (user's voice only) • Mood logs saved to memory (time + mood only): ${state.moodLogCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntelMetricChip("Current Mood", state.detectedMoodCategory.label, LotusCoral, Modifier.weight(1f))
                IntelMetricChip("Rani Tone", state.currentEmotion.label, SaffronGold, Modifier.weight(1f))
                IntelMetricChip("Logs", "${state.moodLogCount}", ElectricCyan, Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tone Adaptation: ${state.adaptiveVoiceToneCue}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = state.adaptiveVoiceEnabled,
                    onCheckedChange = onToggleAdaptiveVoice,
                    modifier = Modifier.testTag("feelings_adaptive_switch")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RaniEmotionState.entries.forEach { emotion ->
                    FilterChip(
                        selected = state.currentEmotion == emotion,
                        onClick = { onSelectEmotion(emotion) },
                        modifier = Modifier.testTag("feelings_chip_${emotion.name}"),
                        label = { Text(emotion.badge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LotusCoral,
                            selectedLabelColor = MidnightIndigo
                        )
                    )
                }
            }

            OutlinedTextField(
                value = moodInput,
                onValueChange = { moodInput = it },
                label = { Text("Test voice mood (happy, tired, angry, sad, stressed, hurry, driving)") },
                placeholder = { Text("e.g., Jaldi mein hoon or Aaj bohat thak gaya hoon") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feelings_sample_input")
            )

            AnimatedVisibility(visible = state.isSensingDeepMood) {
                LinearProgressIndicator(color = LotusCoral, modifier = Modifier.fillMaxWidth())
            }

            Button(
                onClick = {
                    onSenseDeepMood(moodInput)
                    moodInput = ""
                },
                enabled = !state.isSensingDeepMood,
                colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("feelings_sense_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Sense Feelings")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sense Mood & Log (Time + Mood)", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (state.recentSnapshots.isNotEmpty()) {
        Text(
            text = "Recent Mood Resonance (${state.recentSnapshots.size})",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.recentSnapshots.take(6).forEach { snap ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, LotusCoral.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "${snap.moodCategory.label} (${formatShortClock(snap.timestampMs)}) • Rani: ${snap.raniEmotion.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LotusCoral,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = snap.empathyCue,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ProactiveEnginePanel(
    state: ProactiveEngineState,
    onToggleAutoProactive: (Boolean) -> Unit,
    onEvaluateNow: () -> Unit,
    onExecuteSuggestion: (ProactiveSuggestion) -> Unit,
    onDismissSuggestion: (String) -> Unit,
    onUpdatePolicy: (quietStart: Int, quietEnd: Int, maxPerHour: Int) -> Unit = { _, _, _ -> },
    onAcknowledgeUrgent: () -> Unit = {}
) {
    if (state.urgentCallPending) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF33111E)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, LotusCoral, RoundedCornerShape(20.dp))
                .testTag("proactive_urgent_call_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = "Urgent Call Alert", tint = LotusCoral)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "URGENT VOICE ALERT (Retry #${state.urgentRetryAttempts})",
                        style = MaterialTheme.typography.titleSmall,
                        color = LotusCoral,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = state.urgentCallReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Button(
                    onClick = onAcknowledgeUrgent,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("proactive_ack_urgent_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Acknowledge urgent call")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Answer / Acknowledge Urgent Alert", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(SaffronGold.copy(alpha = 0.7f), EmeraldSuccess.copy(alpha = 0.7f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Lightbulb, contentDescription = "Proactive Engine", tint = SaffronGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Proactive Engine",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.contextSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = SaffronGold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = state.autoProactiveEnabled,
                    onCheckedChange = onToggleAutoProactive,
                    modifier = Modifier.testTag("proactive_auto_switch")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntelMetricChip("Radar", if (state.autoProactiveEnabled) "ON" else "Asleep", EmeraldSuccess, Modifier.weight(1f))
                IntelMetricChip(
                    "Quiet Hours",
                    "${ProactiveEngine.formatHour(state.quietStartHour)}-${ProactiveEngine.formatHour(state.quietEndHour)}",
                    SaffronGold,
                    Modifier.weight(1f)
                )
                IntelMetricChip("Max/Hr", "${state.spokenThisHour}/${state.maxPerHour}", ElectricCyan, Modifier.weight(1f))
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF100E2B),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Quiet Hours & Hourly Cap",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PolicyStepper(
                            label = "Start",
                            valueText = ProactiveEngine.formatHour(state.quietStartHour),
                            testPrefix = "proactive_qstart",
                            onMinus = { onUpdatePolicy((state.quietStartHour + 23) % 24, state.quietEndHour, state.maxPerHour) },
                            onPlus = { onUpdatePolicy((state.quietStartHour + 1) % 24, state.quietEndHour, state.maxPerHour) }
                        )
                        PolicyStepper(
                            label = "End",
                            valueText = ProactiveEngine.formatHour(state.quietEndHour),
                            testPrefix = "proactive_qend",
                            onMinus = { onUpdatePolicy(state.quietStartHour, (state.quietEndHour + 23) % 24, state.maxPerHour) },
                            onPlus = { onUpdatePolicy(state.quietStartHour, (state.quietEndHour + 1) % 24, state.maxPerHour) }
                        )
                        PolicyStepper(
                            label = "Max/hr",
                            valueText = "${state.maxPerHour}",
                            testPrefix = "proactive_maxhr",
                            onMinus = { onUpdatePolicy(state.quietStartHour, state.quietEndHour, (state.maxPerHour - 1).coerceAtLeast(1)) },
                            onPlus = { onUpdatePolicy(state.quietStartHour, state.quietEndHour, (state.maxPerHour + 1).coerceAtMost(20)) }
                        )
                    }
                }
            }

            Button(
                onClick = onEvaluateNow,
                colors = ButtonDefaults.buttonColors(containerColor = SaffronGold, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("proactive_evaluate_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Evaluate Context")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Scan Alerts, Server, Security & Driving", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (state.spokenTodayLogs.isNotEmpty()) {
        Text(
            text = "What Rani Said On Her Own Today (${state.spokenTodayLogs.size})",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.spokenTodayLogs.take(8).forEach { log ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF151236),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (log.urgentCall) LotusCoral.copy(alpha = 0.6f) else ElectricCyan.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = (if (log.urgentCall) "URGENT CALL • " else "") + log.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (log.urgentCall) LotusCoral else ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatShortClock(log.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = log.spokenText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }
        }
    }

    if (state.suggestions.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Tap Scan Alerts above to evaluate server health, security alerts, missed calls, follow-ups, driving silence, and checklists.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp)
            )
        }
    } else {
        state.suggestions.forEach { item ->
            val accent = when (item.priority) {
                ProactivePriority.HIGH -> LotusCoral
                ProactivePriority.MEDIUM -> SaffronGold
                ProactivePriority.LOW -> ElectricCyan
            }
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF16133B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${item.priority.label} • ${item.status}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = item.actionTargetTool,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.status == "Pending") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onExecuteSuggestion(item) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("proactive_exec_${item.actionTargetTool}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = item.suggestedActionLabel)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(item.suggestedActionLabel, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onDismissSuggestion(item.id) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("proactive_dismiss_${item.actionTargetTool}")
                            ) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AutoBuilderPanel(
    state: AutoBuilderState,
    onSelectKind: (AutoBuildTargetKind) -> Unit,
    onRunBuild: (String, AutoBuildTargetKind) -> Unit,
    onSaveToMemory: (AutoBuildArtifact) -> Unit,
    onSendToCodeAgent: (AutoBuildArtifact) -> Unit,
    onStopBuild: () -> Unit = {},
    onApprovePendingBuild: () -> Unit = {},
    onDismissPendingBuild: () -> Unit = {}
) {
    var goalInput by rememberSaveable { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(EmeraldSuccess.copy(alpha = 0.7f), ElectricCyan.copy(alpha = 0.7f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Construction, contentDescription = "Auto Builder", tint = EmeraldSuccess)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto Builder Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.activeStageLabel} • Built: ${state.totalBuildsCompleted}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSuccess
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutoBuildTargetKind.entries.forEach { kind ->
                    FilterChip(
                        selected = state.selectedKind == kind,
                        onClick = { onSelectKind(kind) },
                        modifier = Modifier.testTag("autobuild_kind_${kind.name}"),
                        label = { Text(kind.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldSuccess,
                            selectedLabelColor = MidnightIndigo
                        )
                    )
                }
            }

            OutlinedTextField(
                value = goalInput,
                onValueChange = { goalInput = it },
                label = { Text("Give one command (website, portal, server panel, app task)") },
                placeholder = { Text("e.g., Make a portal for my app and show all servers on the side") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("autobuild_goal_input")
            )

            AnimatedVisibility(visible = state.isBuilding) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(color = EmeraldSuccess, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = onStopBuild,
                        colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("autobuild_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop Auto Builder")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop Auto Builder", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Button(
                onClick = {
                    val q = goalInput.trim().ifBlank { "Smart App Server Portal & Status Panel" }
                    onRunBuild(q, state.selectedKind)
                    goalInput = ""
                },
                enabled = !state.isBuilding,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("autobuild_run_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Plan & Build Automatically")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Plan & Build Automatically", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (state.awaitingBigActionApproval && state.proposedPlan.isNotEmpty()) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF281B12)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, SaffronGold, RoundedCornerShape(18.dp))
                .testTag("autobuild_approval_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Plan Ready — Approval Needed First, sir",
                    style = MaterialTheme.typography.titleSmall,
                    color = SaffronGold,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Goal: ${state.pendingGoal}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                state.proposedPlan.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onApprovePendingBuild,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("autobuild_approve_button")
                    ) {
                        Text("Yes sir, Proceed", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDismissPendingBuild,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("autobuild_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }

    if (state.tasks.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Task Steps (${state.tasks.count { it.completed }}/${state.tasks.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                state.tasks.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (t.completed) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                            contentDescription = if (t.completed) "Completed" else "Pending step",
                            tint = if (t.completed) EmeraldSuccess else SaffronGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                            Text(
                                text = "${t.helperEngine}${if (t.note.isNotBlank()) " • ${t.note}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.honestReportNote.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF231910),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SaffronGold.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                .testTag("autobuild_honest_help_card")
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = "Honest Help Report", tint = SaffronGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Honest Help & Next Steps for Sir", style = MaterialTheme.typography.titleSmall, color = SaffronGold, fontWeight = FontWeight.Bold)
                }
                Text(text = state.honestReportNote, style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
        }
    }

    state.artifacts.take(6).forEach { art ->
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141132)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EmeraldSuccess.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = art.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${art.targetKind.label} • Score ${art.qualityScore}/100 • ${art.durationMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess
                        )
                    }
                    IconButton(onClick = { onSaveToMemory(art) }) {
                        Icon(
                            Icons.Rounded.BookmarkAdd,
                            contentDescription = "Save Build to Memory",
                            tint = ElectricCyan
                        )
                    }
                }
                Text(
                    text = art.architectureSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0C0A22),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = art.generatedSpecOrCode.take(700),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ElectricCyan,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedButton(
                    onClick = { onSendToCodeAgent(art) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("autobuild_send_code_button")
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = "Refine in Code Agent", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send to Code Agent for Refinement")
                }
            }
        }
    }
}

@Composable
fun CodeAgentPanel(
    state: CodeAgentState,
    supportedLanguages: List<String>,
    onSelectMode: (CodeAgentMode) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onRunTask: (String, String, CodeAgentMode, String) -> Unit,
    onSaveToMemory: (CodeTaskRecord) -> Unit,
    onScanLogs: () -> Unit = {},
    onApproveFix: (String) -> Unit = {},
    onRollbackBackup: (String) -> Unit = {}
) {
    var promptInput by rememberSaveable { mutableStateOf("") }
    var codeSnippetInput by rememberSaveable { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131135)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(ElectricCyan.copy(alpha = 0.75f), NeonViolet.copy(alpha = 0.75f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Code, contentDescription = "Code Agent", tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Code Agent Engine (${state.runningVersionTag})",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${state.activeStatus} • Runs: ${state.totalTasksCompleted}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntelMetricChip("Problems", "${state.foundProblems.size}", LotusCoral, Modifier.weight(1f))
                IntelMetricChip("Fixes Ready", "${state.fixesReady.count { !it.approved }}", SaffronGold, Modifier.weight(1f))
                IntelMetricChip("Backups", "${state.backups.size}", EmeraldSuccess, Modifier.weight(1f))
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0E0B29),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (state.preparedVersionTag.isNotBlank()) {
                        Text(
                            text = "Prepared Next Version: ${state.preparedVersionTag}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = state.lastCodeAuditSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            OutlinedButton(
                onClick = onScanLogs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("code_scan_logs_button")
            ) {
                Icon(Icons.Rounded.BugReport, contentDescription = "Scan App Logs", tint = SaffronGold)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Scan App Code, Logs & Prepare Version", color = Color.White, fontWeight = FontWeight.SemiBold)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CodeAgentMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier.testTag("code_mode_${mode.name}"),
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan,
                            selectedLabelColor = MidnightIndigo
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                supportedLanguages.forEach { lang ->
                    FilterChip(
                        selected = state.selectedLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang) }
                    )
                }
            }

            OutlinedTextField(
                value = promptInput,
                onValueChange = { promptInput = it },
                label = { Text("Coding instruction or bug to fix") },
                placeholder = { Text("e.g., Fix crash in live voice reconnect & prepare backup") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("code_prompt_input")
            )

            OutlinedTextField(
                value = codeSnippetInput,
                onValueChange = { codeSnippetInput = it },
                label = { Text("Optional existing code or stacktrace context") },
                placeholder = { Text("Paste Kotlin code or Crashlytics log to inspect…") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("code_snippet_input")
            )

            AnimatedVisibility(visible = state.isRunning) {
                LinearProgressIndicator(color = ElectricCyan, modifier = Modifier.fillMaxWidth())
            }

            Button(
                onClick = {
                    val p = promptInput.trim().ifBlank { "Review error logs & stage safe fix" }
                    onRunTask(p, codeSnippetInput, state.selectedMode, state.selectedLanguage)
                    promptInput = ""
                },
                enabled = !state.isRunning,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("code_run_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Code Agent")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run ${state.selectedMode.label}", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (state.foundProblems.isNotEmpty()) {
        Text(
            text = "Found Problems (${state.foundProblems.size})",
            style = MaterialTheme.typography.titleSmall,
            color = LotusCoral,
            fontWeight = FontWeight.Bold
        )
        state.foundProblems.forEach { prob ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF281224),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, LotusCoral.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "${prob.severity} • ${prob.source}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LotusCoral,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = prob.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(text = prob.simpleSummary, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE0D7EC))
                }
            }
        }
    }

    if (state.fixesReady.isNotEmpty()) {
        Text(
            text = "Fixes Ready (${state.fixesReady.size})",
            style = MaterialTheme.typography.titleSmall,
            color = SaffronGold,
            fontWeight = FontWeight.Bold
        )
        state.fixesReady.forEach { fix ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151238)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, (if (fix.approved) EmeraldSuccess else SaffronGold).copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = fix.title + if (fix.approved) " (Approved ✓)" else " (Awaiting Sir's Approval)",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (fix.approved) EmeraldSuccess else SaffronGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = fix.whatWasWrong, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text(text = fix.whatChanged, style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                    if (fix.codePatch.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF09081D),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = fix.codePatch.take(600),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = EmeraldSuccess,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    if (!fix.approved) {
                        Button(
                            onClick = { onApproveFix(fix.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("code_approve_fix_${fix.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Approve Fix & Save Backup")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Backup & Approve Fix", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (state.backups.isNotEmpty()) {
        Text(
            text = "Version Backups (${state.backups.size})",
            style = MaterialTheme.typography.titleSmall,
            color = EmeraldSuccess,
            fontWeight = FontWeight.Bold
        )
        state.backups.take(5).forEach { bak ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF111A30),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, EmeraldSuccess.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = bak.label, style = MaterialTheme.typography.labelLarge, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                        Text(text = bak.snapshotSummary, style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { onRollbackBackup(bak.id) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("code_rollback_${bak.id}")
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = "Rollback to backup", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
            }
        }
    }

    state.records.take(6).forEach { rec ->
        val accent = if (rec.succeeded) ElectricCyan else LotusCoral
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141132)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${rec.mode.label} • ${rec.languageLabel}",
                            style = MaterialTheme.typography.titleSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = rec.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                    IconButton(onClick = { onSaveToMemory(rec) }) {
                        Icon(
                            Icons.Rounded.BookmarkAdd,
                            contentDescription = "Save Code Output to Memory",
                            tint = EmeraldSuccess
                        )
                    }
                }

                if (rec.codeOutput.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0A091F),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = rec.codeOutput.take(900),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = EmeraldSuccess,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                rec.diagnostics.forEach { d ->
                    Text(
                        text = "• $d",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PolicyStepper(
    label: String,
    valueText: String,
    testPrefix: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8C0D9))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onMinus,
                modifier = Modifier.testTag("${testPrefix}_minus")
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = SaffronGold, modifier = Modifier.size(18.dp))
            }
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
            IconButton(
                onClick = onPlus,
                modifier = Modifier.testTag("${testPrefix}_plus")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun IntelMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1A1542),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatShortClock(ms: Long): String {
    return SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
}
