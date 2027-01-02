package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.sp
import com.example.auth.AuthUserProfile
import com.example.engine.CommandCentreActivityItem
import com.example.engine.CommandCentreStateMapper
import com.example.engine.CommandCentreTaskItem
import com.example.engine.CommandCentreUiSnapshot
import com.example.engine.CommandModuleState
import com.example.engine.CommandTaskState
import com.example.engine.CoreIntelligenceNode
import com.example.engine.EngineTeamTalkState
import com.example.ui.components.CommandCentreAuthCard
import com.example.ui.components.CommandCentreGraphCard
import com.example.ui.components.engineModuleIcon
import com.example.ui.components.moduleStateColor
import com.example.ui.components.moduleStateIcon
import com.example.ui.theme.AmberWaiting
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

@Composable
fun CommandCentreScreen(
    snapshot: CommandCentreUiSnapshot,
    teamState: EngineTeamTalkState,
    isLiveCallActive: Boolean,
    hasOverlayPermission: Boolean,
    isFloatingBarRunning: Boolean,
    onSyncBigRani: () -> Unit,
    onOpenVoiceChat: () -> Unit,
    onOpenMemory: () -> Unit,
    onRunServerCheckTeam: () -> Unit,
    onRunAllEnginesTest: () -> Unit,
    onSimulateCrashRepair: () -> Unit,
    onToggleFloatingBar: () -> Unit,
    onApproveBigAction: (Boolean) -> Unit,
    authUser: AuthUserProfile? = null,
    isLoginFormVisible: Boolean = false,
    isAuthSubmitting: Boolean = false,
    authError: String? = null,
    onToggleLoginForm: (Boolean) -> Unit = {},
    onSignInEmailPassword: (email: String, password: String) -> Unit = { _, _ -> },
    onSignOut: () -> Unit = {},
    onAuthStatusMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var expandedEngineId by remember { mutableStateOf<String?>(null) }
    var showTeamTools by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF07061A), Color(0xFF0D0B2B), Color(0xFF08071E))
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .testTag("command_centre_screen"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Live Big Rani Connection Header + Quick Return to Voice/Chat
            item {
                val br = snapshot.bigRani
                val brColor = moduleStateColor(br.overallState)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF14183B),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .border(1.dp, brColor.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .testTag("big_rani_connection_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(brColor)
                            )
                            Text(
                                text = "Big Rani: ${br.statusLabel}" +
                                    if (br.latencyMs > 0L) " • ${br.latencyMs}ms" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onSyncBigRani,
                            enabled = !br.isSyncing,
                            modifier = Modifier.testTag("command_centre_sync_btn")
                        ) {
                            if (br.isSyncing) {
                                CircularProgressIndicator(
                                    color = ElectricCyan,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync Big Rani status",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = onOpenVoiceChat,
                            shape = RoundedCornerShape(999.dp),
                            color = ElectricCyan.copy(alpha = 0.14f),
                            modifier = Modifier
                                .height(48.dp)
                                .border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                .testTag("command_centre_voice_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (isLiveCallActive) EmeraldSuccess else ElectricCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isLiveCallActive) "Call On" else "Voice",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isLiveCallActive) EmeraldSuccess else ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 1b. Firebase Authentication Login / Sign Out Card
            item {
                CommandCentreAuthCard(
                    authUser = authUser,
                    isLoginFormVisible = isLoginFormVisible,
                    isSubmitting = isAuthSubmitting,
                    authError = authError,
                    onToggleLoginForm = onToggleLoginForm,
                    onSignInClick = onSignInEmailPassword,
                    onSignOutClick = onSignOut,
                    onStatusMessage = onAuthStatusMessage
                )
            }

            // 2. Main Conversation Memory Hub + Live Engine Connections Graph
            item {
                CommandCentreGraphCard(
                    memoryHub = snapshot.memoryHub,
                    fiveEngines = snapshot.fiveEngines,
                    onMemoryHubClick = onOpenMemory,
                    onEngineNodeClick = { node ->
                        expandedEngineId = if (expandedEngineId == node.id) null else node.id
                    }
                )
            }

            // 3. Pending Big-Action Approval Banner (preserved from v1.20)
            teamState.pendingApproval?.let { pending ->
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF281629)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, AmberWaiting, RoundedCornerShape(18.dp))
                            .testTag("big_action_approval_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Approval Needed: ${pending.actionTitle}",
                                style = MaterialTheme.typography.titleSmall,
                                color = AmberWaiting,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = pending.command,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onApproveBigAction(false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("big_action_cancel_btn")
                                ) {
                                    Text("Cancel", color = Color.White)
                                }
                                Button(
                                    onClick = { onApproveBigAction(true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldSuccess,
                                        contentColor = MidnightIndigo
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("big_action_approve_btn")
                                ) {
                                    Text("Approve", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 4. Five Intelligence Engines (Separate Visual Nodes)
            item {
                SectionHeader(
                    title = "Five Intelligence Engines",
                    trailing = "${snapshot.runningEnginesCount} running • ${snapshot.offlineEnginesCount} offline"
                )
            }
            items(snapshot.fiveEngines, key = { it.id }) { node ->
                EngineModuleCard(
                    node = node,
                    expanded = expandedEngineId == node.id,
                    onClick = {
                        expandedEngineId = if (expandedEngineId == node.id) null else node.id
                    }
                )
            }

            // 5. Active Tasks (Waiting, Running, Completed, Error)
            item {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeader(
                    title = "Active Tasks",
                    trailing = "${snapshot.activeTasks.size} real"
                )
            }
            if (snapshot.activeTasks.isEmpty()) {
                item {
                    EmptyStateCard(
                        text = "No active tasks right now. Tasks from voice, chat, or Big Rani appear here automatically."
                    )
                }
            } else {
                items(snapshot.activeTasks.take(12), key = { it.id }) { task ->
                    TaskStatusCard(task)
                }
            }

            // 6. Activity Log (Real Timestamped Events Only)
            item {
                Spacer(modifier = Modifier.height(2.dp))
                SectionHeader(
                    title = "Activity Log",
                    trailing = "${snapshot.activityLog.size} events"
                )
            }
            if (snapshot.activityLog.isEmpty()) {
                item {
                    EmptyStateCard(
                        text = "No activity recorded yet. Tap Sync or talk to Chhoti Rani to see live timestamped events."
                    )
                }
            } else {
                items(snapshot.activityLog.take(20), key = { it.id }) { entry ->
                    ActivityLogRow(entry)
                }
            }

            // 7. Preserved Team Tools, Diagnostics & Floating Bar Controls (compact expandable section)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF12102C),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTeamTools = !showTeamTools }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .testTag("command_centre_tools_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Diagnostics & Floating Bar",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${teamState.countBadgeText} • Backend: ${snapshot.bigRani.enginesEndpointNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (showTeamTools) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showTeamTools) "Collapse tools" else "Expand tools",
                                tint = ElectricCyan
                            )
                        }

                        AnimatedVisibility(visible = showTeamTools) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onRunServerCheckTeam,
                                        enabled = !teamState.isTeamSessionActive,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = MidnightIndigo
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("team_check_server_btn")
                                    ) {
                                        Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Check Server", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Button(
                                        onClick = onRunAllEnginesTest,
                                        enabled = !teamState.isTeamSessionActive,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NeonViolet,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("team_test_all_btn")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Test All", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onSimulateCrashRepair,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("team_auto_repair_btn")
                                    ) {
                                        Icon(Icons.Rounded.Build, contentDescription = null, tint = AmberWaiting, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Auto-Repair", color = AmberWaiting, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onToggleFloatingBar,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("floating_bar_toggle_btn")
                                    ) {
                                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                !hasOverlayPermission -> "Allow Bar"
                                                isFloatingBarRunning -> "Hide Bar"
                                                else -> "Float Bar"
                                            },
                                            color = ElectricCyan,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Text(
                                    text = "Last sync: ${CommandCentreStateMapper.formatTimestamp(snapshot.bigRani.lastSyncMs)} • /api/memory: ${snapshot.bigRani.memoryEndpointNote} • /api/team-talk: ${snapshot.bigRani.teamTalkEndpointNote}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = Color.White.copy(alpha = 0.62f)
                                )
                                if (teamState.lastFullTestSummary.isNotBlank()) {
                                    Text(
                                        text = teamState.lastFullTestSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSuccess,
                                        modifier = Modifier.testTag("command_centre_test_summary")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = ElectricCyan,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun EngineModuleCard(
    node: CoreIntelligenceNode,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val col = moduleStateColor(node.state)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF131032),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (node.state == CommandModuleState.RUNNING || node.state == CommandModuleState.ERROR) 1.3.dp else 1.dp,
                color = col.copy(alpha = if (node.state == CommandModuleState.IDLE) 0.25f else 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("engine_node_${node.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(col.copy(alpha = 0.14f))
                        .border(1.dp, col.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                ) {
                    Icon(
                        imageVector = engineModuleIcon(node.id),
                        contentDescription = null,
                        tint = col,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = node.mappedEngineIds,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = col.copy(alpha = 0.16f),
                    modifier = Modifier.border(1.dp, col.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = moduleStateIcon(node.state),
                            contentDescription = node.state.label,
                            tint = col,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = node.state.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = col,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                text = node.detail,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = if (expanded) 4 else 2,
                overflow = TextOverflow.Ellipsis
            )
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = node.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                    Text(
                        text = "Source: ${node.sourceLabel} • Updated: ${CommandCentreStateMapper.formatTimestamp(node.lastUpdatedMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = ElectricCyan.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskStatusCard(task: CommandCentreTaskItem) {
    val col = when (task.state) {
        CommandTaskState.RUNNING -> EmeraldSuccess
        CommandTaskState.WAITING -> AmberWaiting
        CommandTaskState.COMPLETED -> EmeraldSuccess
        CommandTaskState.ERROR -> CrimsonAlert
    }
    val icon = when (task.state) {
        CommandTaskState.RUNNING -> Icons.Rounded.Refresh
        CommandTaskState.WAITING -> Icons.Rounded.HourglassTop
        CommandTaskState.COMPLETED -> Icons.Rounded.CheckCircle
        CommandTaskState.ERROR -> Icons.Rounded.ErrorOutline
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141132),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, col.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
            .testTag("task_item_${task.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = task.state.label, tint = col, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${task.sourceLabel} • ${task.engineLabel} • ${task.detail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.state == CommandTaskState.ERROR) CrimsonAlert else Color.White.copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = col.copy(alpha = 0.16f)
            ) {
                Text(
                    text = task.state.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = col,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ActivityLogRow(entry: CommandCentreActivityItem) {
    val col = moduleStateColor(entry.state)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF12102C),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, col.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(col)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${entry.source} • ${entry.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = col,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = CommandCentreStateMapper.formatTimestamp(entry.timestampMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.55f)
                    )
                }
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyStateCard(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF100E26),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        )
    }
}
