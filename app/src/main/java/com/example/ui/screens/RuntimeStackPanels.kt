package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.MastraStepState
import com.example.engine.MastraWorkflowState
import com.example.engine.PipecatPipelineState
import com.example.engine.VisionAgentsState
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
fun PipecatPipelinePanel(
    state: PipecatPipelineState,
    onToggleProcessor: (String, Boolean) -> Unit,
    onSetLatencyBudget: (Long) -> Unit,
    onRunTrace: () -> Unit,
    onTriggerBargeIn: () -> Unit
) {
    val activeAccent = if (state.pipelineRunning) EmeraldSuccess else ElectricCyan

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF130F33)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(activeAccent.copy(alpha = 0.7f), NeonViolet.copy(alpha = 0.6f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = "Pipecat Frame Pipeline", tint = activeAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pipecat Real-Time Frame Pipeline",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.transportProtocol} • ${state.transportLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeAccent
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StackMetricChip(
                    label = "Frames",
                    value = "${state.totalFramesRouted}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                StackMetricChip(
                    label = "Latency",
                    value = "${state.observedTurnLatencyMs}/${state.targetPipelineLatencyMs}ms",
                    accent = if (state.observedTurnLatencyMs <= state.targetPipelineLatencyMs) EmeraldSuccess else SaffronGold,
                    modifier = Modifier.weight(1f)
                )
                StackMetricChip(
                    label = "Barge-In",
                    value = "${state.interruptionCount}",
                    accent = NeonViolet,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = state.lastTraceSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Latency budget selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(120L, 180L, 300L, 500L).forEach { budget ->
                    FilterChip(
                        selected = state.targetPipelineLatencyMs == budget,
                        onClick = { onSetLatencyBudget(budget) },
                        modifier = Modifier.testTag("pipecat_budget_$budget"),
                        label = { Text("${budget}ms budget") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan,
                            selectedLabelColor = MidnightIndigo
                        )
                    )
                }
            }

            AnimatedVisibility(visible = state.isRunningTrace) {
                LinearProgressIndicator(color = ElectricCyan, modifier = Modifier.fillMaxWidth())
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRunTrace,
                    enabled = !state.isRunningTrace,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pipecat_trace_button")
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = "Trace Pipeline")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Pipeline Trace", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onTriggerBargeIn,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pipecat_barge_in_button")
                ) {
                    Text("Interrupt")
                }
            }
        }
    }

    Text(
        text = "Frame Processors (${state.processors.size})",
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold
    )

    state.processors.forEach { proc ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (proc.enabled) ElectricCyan.copy(alpha = 0.45f) else Color.Gray.copy(alpha = 0.3f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = proc.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${proc.stage.label} • ${proc.framesProcessed} frames • ${proc.latencyBudgetMs}ms cap",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = proc.lastNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = proc.enabled,
                    onCheckedChange = { onToggleProcessor(proc.id, it) },
                    modifier = Modifier.testTag("pipecat_proc_switch_${proc.id}")
                )
            }
        }
    }

    if (state.recentFrames.isNotEmpty()) {
        Text(
            text = "Recent Pipeline Frames",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.recentFrames.take(6).forEach { frame ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${frame.frameType} • ${frame.processorName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = frame.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${frame.latencyMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }
        }
    }
}

@Composable
fun VisionAgentsPanel(
    state: VisionAgentsState,
    onToggleAgent: (String, Boolean) -> Unit,
    onRunInspection: (String, String) -> Unit,
    onOpenCameraScreen: () -> Unit
) {
    var promptInput by rememberSaveable { mutableStateOf("") }
    var selectedAgentId by rememberSaveable { mutableStateOf("vision_scene_watcher") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(SaffronGold.copy(alpha = 0.65f), ElectricCyan.copy(alpha = 0.65f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.RemoveRedEye, contentDescription = "Vision Agents", tint = SaffronGold)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vision Agents Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.lastVisionSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StackMetricChip(
                    label = "Camera",
                    value = if (state.cameraStreamOnline) "LIVE" else "Idle",
                    accent = if (state.cameraStreamOnline) EmeraldSuccess else SaffronGold,
                    modifier = Modifier.weight(1f)
                )
                StackMetricChip(
                    label = "Screen",
                    value = if (state.screenShareOnline) "LIVE" else "Idle",
                    accent = if (state.screenShareOnline) EmeraldSuccess else ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                StackMetricChip(
                    label = "Inspections",
                    value = "${state.totalInspections}",
                    accent = NeonViolet,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.agents.forEach { ag ->
                    FilterChip(
                        selected = selectedAgentId == ag.id,
                        onClick = { selectedAgentId = ag.id },
                        modifier = Modifier.testTag("vision_select_${ag.id}"),
                        label = { Text(ag.role.title) }
                    )
                }
            }

            OutlinedTextField(
                value = promptInput,
                onValueChange = { promptInput = it },
                label = { Text("Vision Agent question or task") },
                placeholder = { Text("e.g., Read price tag, detect objects, or guide next screen tap") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vision_prompt_input")
            )

            AnimatedVisibility(visible = state.isInspecting) {
                LinearProgressIndicator(color = SaffronGold, modifier = Modifier.fillMaxWidth())
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onRunInspection(selectedAgentId, promptInput)
                        promptInput = ""
                    },
                    enabled = !state.isInspecting,
                    colors = ButtonDefaults.buttonColors(containerColor = SaffronGold, contentColor = MidnightIndigo),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("vision_inspect_now_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Vision Agent")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Inspect Frame Now", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenCameraScreen,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("vision_open_camera_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = "Open Camera", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Camera")
                }
            }
        }
    }

    state.agents.forEach { ag ->
        val tint = if (ag.activeNow) EmeraldSuccess else if (ag.enabled) ElectricCyan else SaffronGold
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${ag.role.title} (${ag.inspectionsCount} runs)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = ag.role.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint
                    )
                    Text(
                        text = ag.lastInsight,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = ag.enabled,
                    onCheckedChange = { onToggleAgent(ag.id, it) },
                    modifier = Modifier.testTag("vision_switch_${ag.id}")
                )
            }
        }
    }

    if (state.observations.isNotEmpty()) {
        Text(
            text = "Recent Visual Insights",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.observations.take(6).forEach { obs ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${obs.agentTitle} • ${obs.sourceLabel} (${obs.latencyMs}ms)",
                            style = MaterialTheme.typography.labelMedium,
                            color = SaffronGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatRuntimeClock(obs.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = obs.insight,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun MastraWorkflowPanel(
    state: MastraWorkflowState,
    onRunWorkflow: (String, String) -> Unit
) {
    var topicInput by rememberSaveable { mutableStateOf("") }
    var selectedWfId by rememberSaveable { mutableStateOf("mastra_voice_action") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(NeonViolet.copy(alpha = 0.7f), EmeraldSuccess.copy(alpha = 0.7f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AccountTree, contentDescription = "Mastra Workflows", tint = NeonViolet)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mastra Workflow & Memory Network",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.lastRunSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StackMetricChip(
                    label = "Graphs",
                    value = "${state.workflows.size}",
                    accent = NeonViolet,
                    modifier = Modifier.weight(1f)
                )
                StackMetricChip(
                    label = "Eval Avg",
                    value = "${state.avgEvalScore}%",
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                StackMetricChip(
                    label = "Mem Thread",
                    value = "${state.activeThreadMemoryCount}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = topicInput,
                onValueChange = { topicInput = it },
                label = { Text("Workflow goal or context") },
                placeholder = { Text("e.g., Check Lahore weather & petrol price, save to memory") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mastra_topic_input")
            )

            AnimatedVisibility(visible = state.isExecuting) {
                LinearProgressIndicator(color = NeonViolet, modifier = Modifier.fillMaxWidth())
            }

            Button(
                onClick = {
                    val q = topicInput.trim().ifBlank { "Run health check and daily summary" }
                    onRunWorkflow(selectedWfId, q)
                    topicInput = ""
                },
                enabled = !state.isExecuting,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("mastra_run_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Execute Mastra Workflow")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Execute Mastra Graph", fontWeight = FontWeight.Bold)
            }
        }
    }

    state.workflows.forEach { wf ->
        val selected = selectedWfId == wf.id
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (selected) Color(0xFF1B1646) else Color(0xFF141132)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (selected) EmeraldSuccess.copy(alpha = 0.65f) else NeonViolet.copy(alpha = 0.35f),
                    RoundedCornerShape(18.dp)
                )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = wf.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${wf.description} • Eval ${wf.evalScore}/100",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess
                        )
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { selectedWfId = wf.id },
                        modifier = Modifier.testTag("mastra_select_${wf.id}"),
                        label = { Text(if (selected) "Selected" else "Select") }
                    )
                }

                wf.steps.forEachIndexed { idx, step ->
                    val col = when (step.state) {
                        MastraStepState.COMPLETED -> EmeraldSuccess
                        MastraStepState.RUNNING -> ElectricCyan
                        MastraStepState.FAILED -> LotusCoral
                        MastraStepState.IDLE -> Color.Gray
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(col)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${step.title} [${step.state.label}]",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            if (step.outputPreview.isNotBlank()) {
                                Text(
                                    text = step.outputPreview,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.traces.isNotEmpty()) {
        Text(
            text = "Mastra Execution Traces & Evals",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.traces.take(6).forEach { trace ->
            val accent = if (trace.succeeded) EmeraldSuccess else LotusCoral
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${trace.workflowName} • Eval ${trace.evalScore}/100",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${trace.durationMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = trace.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun StackMetricChip(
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

private fun formatRuntimeClock(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
}
