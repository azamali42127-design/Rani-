package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.AgentManagerState
import com.example.engine.ManagedAgentPriority
import com.example.engine.ManagedAgentStatus
import com.example.engine.MasterControllerState
import com.example.engine.MasterOperatingMode
import com.example.engine.RaniToolCategory
import com.example.engine.ToolCallingState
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
fun AgentManagerPanel(
    state: AgentManagerState,
    onSetMaxConcurrency: (Int) -> Unit,
    onToggleAgentEnabled: (String, Boolean) -> Unit,
    onSetAgentPriority: (String, ManagedAgentPriority) -> Unit,
    onRestartAgent: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onDispatchAgentTask: (String, String) -> Unit
) {
    var selectedAgentId by rememberSaveable { mutableStateOf(state.agents.firstOrNull()?.id ?: "creator_researcher") }
    var taskInput by rememberSaveable { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, NeonViolet.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ManageAccounts, contentDescription = "Agent Manager", tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agent Manager Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.lastPolicyNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ControlMetricChip(
                    label = "Active",
                    value = "${state.activeCount}/${state.agents.size}",
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                ControlMetricChip(
                    label = "Succeeded",
                    value = "${state.totalSucceeded}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                ControlMetricChip(
                    label = "Cap",
                    value = "${state.maxConcurrentAgents}x",
                    accent = SaffronGold,
                    modifier = Modifier.weight(1f)
                )
            }

            // Concurrency Cap Selector
            Text(
                text = "Concurrency Cap (Max Simultaneous Agents)",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(2, 4, 6, 8).forEach { cap ->
                    FilterChip(
                        selected = state.maxConcurrentAgents == cap,
                        onClick = { onSetMaxConcurrency(cap) },
                        modifier = Modifier.testTag("agent_cap_$cap"),
                        label = { Text("${cap}x") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPauseAll,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("agent_pause_all_button")
                ) {
                    Icon(Icons.Rounded.PauseCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pause All")
                }
                Button(
                    onClick = onResumeAll,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("agent_resume_all_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Resume All", fontWeight = FontWeight.Bold)
                }
            }

            // Quick Dispatch Task
            OutlinedTextField(
                value = taskInput,
                onValueChange = { taskInput = it },
                label = { Text("Dispatch task to selected agent…") },
                placeholder = { Text("e.g., Find 5 AI tips or check server health") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_dispatch_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.agents.forEach { agent ->
                    FilterChip(
                        selected = selectedAgentId == agent.id,
                        onClick = { selectedAgentId = agent.id },
                        modifier = Modifier.testTag("select_agent_chip_${agent.id}"),
                        label = { Text(agent.name.removeSuffix(" Agent")) }
                    )
                }
            }

            Button(
                onClick = {
                    val prompt = taskInput.trim().ifBlank { "Run priority check" }
                    onDispatchAgentTask(selectedAgentId, prompt)
                    taskInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("agent_dispatch_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Dispatch Task to Agent", fontWeight = FontWeight.Bold)
            }
        }
    }

    // Managed Agents Fleet
    Text(
        text = "Managed Agents (${state.agents.size})",
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold
    )

    state.agents.forEach { agent ->
        val statusColor = when (agent.status) {
            ManagedAgentStatus.RUNNING -> ElectricCyan
            ManagedAgentStatus.IDLE -> EmeraldSuccess
            ManagedAgentStatus.PAUSED -> SaffronGold
            ManagedAgentStatus.ERROR -> LotusCoral
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${agent.name} • ${agent.category.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${agent.roleTitle} (${agent.status.label} • ${agent.tasksCompleted} done)",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                        Text(
                            text = agent.lastRunSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onRestartAgent(agent.id) },
                        modifier = Modifier.testTag("restart_agent_${agent.id}")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Restart ${agent.name}", tint = ElectricCyan)
                    }
                    Switch(
                        checked = agent.enabled,
                        onCheckedChange = { onToggleAgentEnabled(agent.id, it) },
                        modifier = Modifier.testTag("toggle_agent_${agent.id}")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ManagedAgentPriority.entries.forEach { prio ->
                        FilterChip(
                            selected = agent.priority == prio,
                            onClick = { onSetAgentPriority(agent.id, prio) },
                            modifier = Modifier.testTag("prio_${agent.id}_${prio.name}"),
                            label = { Text(prio.label) }
                        )
                    }
                }
            }
        }
    }

    if (state.logs.isNotEmpty()) {
        Text(
            text = "Recent Agent Dispatches",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.logs.take(10).forEach { log ->
            val accent = if (log.succeeded) EmeraldSuccess else LotusCoral
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${log.agentName} (${log.durationMs}ms)",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatControlClock(log.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(text = log.taskPrompt, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text(text = log.outcome, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun ToolCallingPanel(
    state: ToolCallingState,
    onToggleSafeGuard: (Boolean) -> Unit,
    onToggleAutoOnDemand: (Boolean) -> Unit,
    onToggleToolEnabled: (String, Boolean) -> Unit,
    onToggleCategoryEnabled: (RaniToolCategory, Boolean) -> Unit,
    onInvokeTool: (String, String) -> Unit,
    onRunGeminiToolPrompt: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    var selectedCategory by rememberSaveable { mutableStateOf<RaniToolCategory?>(null) }
    var testArg by rememberSaveable { mutableStateOf("") }
    var geminiToolPrompt by rememberSaveable { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Build, contentDescription = "Tool Calling Engine", tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tool Calling Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.lastExecutionNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ControlMetricChip(
                    label = "Total Calls",
                    value = "${state.totalCalls}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                ControlMetricChip(
                    label = "Avg Latency",
                    value = "${state.avgLatencyMs}ms",
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                ControlMetricChip(
                    label = "Blocked/Err",
                    value = "${state.totalBlocked}/${state.totalFailures}",
                    accent = if (state.totalFailures > 0 || state.totalBlocked > 0) SaffronGold else EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }

            // Auto On-Demand Toggle (Only running tool wakes; rest stay off)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.autoOnDemandMode) ElectricCyan.copy(alpha = 0.14f) else Color(0xFF1A1642),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (state.autoOnDemandMode) ElectricCyan.copy(alpha = 0.6f) else Color.Transparent,
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Auto On-Demand", tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.activeToolName != null) {
                                "Active Only: ${state.activeToolName}"
                            } else {
                                "Auto On-Demand (Active Only • Rest Off)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Wakes only the tool Gemini calls; others stay paused",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.autoOnDemandMode,
                        onCheckedChange = onToggleAutoOnDemand,
                        modifier = Modifier.testTag("tool_auto_ondemand_switch")
                    )
                }
            }

            // Gemini Native Tool-Calling Prompt
            OutlinedTextField(
                value = geminiToolPrompt,
                onValueChange = { geminiToolPrompt = it },
                label = { Text("Ask Gemini to pick & run tools automatically…") },
                placeholder = { Text("e.g., Check weather in Karachi and save memory") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_tool_prompt_input")
            )
            Button(
                onClick = {
                    val q = geminiToolPrompt.trim().ifBlank { "Check system health across all engines" }
                    onRunGeminiToolPrompt(q)
                    geminiToolPrompt = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_gemini_tool_prompt_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run with Gemini Tool Calling", fontWeight = FontWeight.Bold)
            }

            // Safe Guard Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1A1642),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = "Safe Guard", tint = SaffronGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tool Safe Guard",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Blocks phone calls, WhatsApp & smart-home mutations automatically",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.safeGuardEnabled,
                        onCheckedChange = onToggleSafeGuard,
                        modifier = Modifier.testTag("tool_safe_guard_switch")
                    )
                }
            }

            OutlinedTextField(
                value = testArg,
                onValueChange = { testArg = it },
                label = { Text("Optional argument when testing a tool") },
                placeholder = { Text("e.g., today weather in Lahore") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tool_test_arg_input")
            )

            // Category Filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    modifier = Modifier.testTag("tool_cat_all"),
                    label = { Text("All (${state.tools.size})") }
                )
                RaniToolCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        modifier = Modifier.testTag("tool_cat_${cat.name}"),
                        label = { Text(cat.label) }
                    )
                }
            }
        }
    }

    val filteredTools = if (selectedCategory == null) {
        state.tools
    } else {
        state.tools.filter { it.category == selectedCategory }
    }

    if (selectedCategory != null) {
        val cat = selectedCategory!!
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onToggleCategoryEnabled(cat, true) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("enable_tool_cat_button")
            ) {
                Text("Enable ${cat.label}")
            }
            OutlinedButton(
                onClick = { onToggleCategoryEnabled(cat, false) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("disable_tool_cat_button")
            ) {
                Text("Disable ${cat.label}")
            }
        }
    }

    filteredTools.forEach { tool ->
        val accent = if (tool.enabled) ElectricCyan else SaffronGold
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tool.displayName} (${tool.name})",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${tool.category.label} • Calls: ${tool.invocationCount} • Latency: ${tool.lastLatencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        Text(
                            text = "${tool.description} [Args: ${tool.parametersHint}]",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = tool.enabled,
                        onCheckedChange = { onToggleToolEnabled(tool.name, it) },
                        modifier = Modifier.testTag("toggle_tool_${tool.name}")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = { onInvokeTool(tool.name, testArg) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("run_tool_${tool.name}")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Run ${tool.displayName}")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run Tool")
                    }
                }
            }
        }
    }

    // Execution Audit Log
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Tool Execution Logs (${state.executionLogs.size})",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        if (state.executionLogs.isNotEmpty()) {
            IconButton(
                onClick = onClearLogs,
                modifier = Modifier.testTag("clear_tool_logs_button")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear Tool Logs", tint = LotusCoral)
            }
        }
    }

    if (state.executionLogs.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No tool executions yet. Speak to Rani or tap Run Tool above.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    } else {
        state.executionLogs.take(15).forEach { rec ->
            val accent = when {
                rec.blockedByGuard -> SaffronGold
                rec.succeeded -> EmeraldSuccess
                else -> LotusCoral
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${rec.toolName} • ${rec.source} (${rec.latencyMs}ms)",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatControlClock(rec.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Args: ${rec.argumentsSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                    Text(
                        text = rec.resultSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MasterControllerPanel(
    state: MasterControllerState,
    onSelectMode: (MasterOperatingMode) -> Unit,
    onToggleAutoOnDemand: (Boolean) -> Unit,
    onToggleBikeRideMode: (Boolean) -> Unit,
    onToggleEmergencyKillSwitch: (Boolean) -> Unit,
    onExecuteDirective: (String) -> Unit
) {
    var directiveInput by rememberSaveable { mutableStateOf("") }
    val readinessFraction = (state.systemReadinessScore / 100f).coerceIn(0f, 1f)
    val readinessColor = when {
        state.emergencyKillSwitch -> LotusCoral
        state.systemReadinessScore >= 80 -> EmeraldSuccess
        state.systemReadinessScore >= 55 -> SaffronGold
        else -> LotusCoral
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151238)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, readinessColor.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Master Controller", tint = readinessColor)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Master Controller Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.lastDirectiveSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "System Readiness",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${state.systemReadinessScore}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = readinessColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { readinessFraction },
                    color = readinessColor,
                    trackColor = Color(0xFF282252),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ControlMetricChip(
                    label = "Engines",
                    value = "${state.activeEnginesCount}/${state.totalEnginesCount}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                ControlMetricChip(
                    label = "Agents",
                    value = "${state.managedAgentsActive}",
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                ControlMetricChip(
                    label = "Tools",
                    value = "${state.toolsRegisteredCount} (${state.toolsTotalCalls})",
                    accent = NeonViolet,
                    modifier = Modifier.weight(1f)
                )
            }

            // Auto On-Demand System (Only Active Runs, Rest Paused)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.autoOnDemandEnabled) ElectricCyan.copy(alpha = 0.14f) else Color(0xFF1A1642),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (state.autoOnDemandEnabled) ElectricCyan else Color.Transparent,
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Auto On-Demand System", tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto On-Demand System",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Only triggered Gemini tool/agent runs; rest stay off",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.autoOnDemandEnabled,
                        onCheckedChange = onToggleAutoOnDemand,
                        modifier = Modifier.testTag("master_auto_ondemand_switch")
                    )
                }
            }

            // Bike / Ride Auto Mode
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.bikeRideModeActive) EmeraldSuccess.copy(alpha = 0.14f) else Color(0xFF1A1642),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (state.bikeRideModeActive) EmeraldSuccess else Color.Transparent,
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DirectionsBike, contentDescription = "Bike Ride Mode", tint = EmeraldSuccess)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bike / Ride On-Demand Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tracks bike/ride GPS telemetry while keeping background off",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.bikeRideModeActive,
                        onCheckedChange = onToggleBikeRideMode,
                        modifier = Modifier.testTag("master_bike_ride_switch")
                    )
                }
            }

            // Emergency Kill-Switch Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.emergencyKillSwitch) LotusCoral.copy(alpha = 0.2f) else Color(0xFF1A1642),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (state.emergencyKillSwitch) LotusCoral else SaffronGold.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (state.emergencyKillSwitch) Icons.Rounded.ErrorOutline else Icons.Rounded.WarningAmber,
                        contentDescription = "Emergency Kill-Switch",
                        tint = if (state.emergencyKillSwitch) LotusCoral else SaffronGold
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.emergencyKillSwitch) "EMERGENCY KILL-SWITCH ACTIVE" else "Emergency Kill-Switch",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Halts all managed agents, scheduler & risky tool calls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.emergencyKillSwitch,
                        onCheckedChange = onToggleEmergencyKillSwitch,
                        modifier = Modifier.testTag("master_kill_switch")
                    )
                }
            }

            // Operating Modes
            Text(
                text = "Global Operating Mode",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MasterOperatingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.operatingMode == mode,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier.testTag("master_mode_${mode.name}"),
                        label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan,
                            selectedLabelColor = MidnightIndigo
                        )
                    )
                }
            }
            Text(
                text = state.operatingMode.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )

            // Command Pipeline
            OutlinedTextField(
                value = directiveInput,
                onValueChange = { directiveInput = it },
                label = { Text("Issue Master Controller Directive…") },
                placeholder = { Text("e.g., Check server health, search weather, or run creator research") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("master_directive_input")
            )

            Button(
                onClick = {
                    val cmd = directiveInput.trim().ifBlank { "Check system health across all engines" }
                    onExecuteDirective(cmd)
                    directiveInput = ""
                },
                enabled = !state.isProcessingDirective,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("master_execute_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (state.isProcessingDirective) "Executing Directive…" else "Execute Master Directive",
                    fontWeight = FontWeight.Bold
                )
            }

            // Preset Quick Directives
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Check system health",
                    "Run self recovery",
                    "Get driving report",
                    "Research trending AI videos"
                ).forEachIndexed { i, preset ->
                    OutlinedButton(
                        onClick = { onExecuteDirective(preset) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("master_preset_$i")
                    ) {
                        Text(preset)
                    }
                }
            }
        }
    }

    if (state.directiveHistory.isNotEmpty()) {
        Text(
            text = "Master Command History",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        state.directiveHistory.take(15).forEach { rec ->
            val accent = if (rec.succeeded) EmeraldSuccess else LotusCoral
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171336),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (rec.succeeded) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = if (rec.succeeded) "Succeeded" else "Failed",
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${rec.routedTarget} (${rec.modeAtExecution.label})",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = formatControlClock(rec.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(text = rec.directiveText, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(text = rec.outcomeSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ControlMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF191540),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = value, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatControlClock(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
}
