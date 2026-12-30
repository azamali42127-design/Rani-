package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.CollectiveMemoryDashboardState
import com.example.engine.DiagnosticHealthState
import com.example.engine.ManagedServerStatus
import com.example.engine.MasterMindLearningState
import com.example.engine.SelfDiagnosticSnapshot
import com.example.engine.SystemIntelligenceState
import com.example.engine.ThreeServerHealth
import com.example.engine.ThreeServerRole
import com.example.engine.ThreeServerState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SaffronGold

@Composable
fun SystemIntelligenceDashboardCard(
    state: SystemIntelligenceState,
    onProbeAllServers: () -> Unit,
    onSaveSixthServerUrl: (String) -> Unit,
    onReadUpdateReport: () -> Unit,
    threeServerState: ThreeServerState = ThreeServerState(),
    learningState: MasterMindLearningState = MasterMindLearningState(),
    onCheckThreeServers: () -> Unit = {},
    onUpdateThreeServerUrl: (ThreeServerRole, String) -> Unit = { _, _ -> },
    onToggleLearningPermission: (Boolean) -> Unit = {},
    onApproveLearnedEntry: (String) -> Unit = {},
    onDeleteLearnedEntry: (String) -> Unit = {},
    onClearLearnedEntries: () -> Unit = {},
    onAddLearningPreference: (String) -> Unit = {},
    onBuildReasoningPlan: (String) -> Unit = {},
    selfDiagnosticState: SelfDiagnosticSnapshot? = null,
    onRunSelfDiagnostic: () -> Unit = {},
    collectiveMemoryState: CollectiveMemoryDashboardState = CollectiveMemoryDashboardState(),
    onRunCollectiveMemoryCheck: () -> Unit = {},
    onConsolidateCollectiveMemory: () -> Unit = {},
    onResolveCollectiveConflict: (Long, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var slot6Input by rememberSaveable { mutableStateOf("") }
    var editServerRole by rememberSaveable { mutableStateOf<String?>(null) }
    var editServerUrlInput by rememberSaveable { mutableStateOf("") }
    var learningInput by rememberSaveable { mutableStateOf("") }

    val statusColor = when {
        state.overallStatus.startsWith("HEALTHY") -> EmeraldSuccess
        state.overallStatus.startsWith("DEGRADED") -> SaffronGold
        state.overallStatus == "OFFLINE" -> LotusCoral
        else -> ElectricCyan
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF100E2A)),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(ElectricCyan.copy(alpha = 0.65f), NeonViolet.copy(alpha = 0.55f))
                ),
                shape = RoundedCornerShape(22.dp)
            )
            .testTag("system_intelligence_dashboard_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(statusColor.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HealthAndSafety,
                            contentDescription = "System Intelligence Dashboard",
                            tint = statusColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rani Siyani Intelligence",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.overallStatus} • ${state.appVersionLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("intelligence_dashboard_toggle")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse Intelligence Dashboard" else "Expand Intelligence Dashboard",
                        tint = ElectricCyan
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onProbeAllServers,
                    enabled = !state.isProbing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MidnightIndigo
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("intelligence_probe_servers_btn")
                ) {
                    if (state.isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MidnightIndigo
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Checking...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check 6 Servers", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onReadUpdateReport,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("intelligence_read_updates_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Read update report aloud",
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Updates", color = Color.White)
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Honest Module Status Row
                    Text(
                        text = "Ecosystem Truth Matrix",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusChipLine("Small Rani AI Engines", "${state.smallRaniAiEnginesCount} tabs", EmeraldSuccess)
                        StatusChipLine("Creator Engines", "${state.creatorEnginesCount} agents", EmeraldSuccess)
                        StatusChipLine(
                            "Remote Shared Registry",
                            if (state.remoteSharedEnginesCount > 0) "${state.remoteSharedEnginesCount} discovered" else "Probe server",
                            if (state.remoteSharedEnginesCount > 0) ElectricCyan else SaffronGold
                        )
                        StatusChipLine("RDI Module", state.rdiStatus, if (state.rdiStatus == "NOT_INSTALLED") SaffronGold else EmeraldSuccess)
                        StatusChipLine("R-Filter Module", state.rFilterStatus, if (state.rFilterStatus == "NOT_INSTALLED") SaffronGold else EmeraldSuccess)
                        StatusChipLine("Master Mind 138 Spec", state.masterMind138Status, SaffronGold)
                        StatusChipLine("Room Admin Connector", state.roomAdminConnectorStatus, SaffronGold)
                        StatusChipLine("Voiceprint Biometrics", state.voiceBiometricModelStatus, SaffronGold)
                        StatusChipLine("WebRTC Call Failover", threeServerState.webrtcStatus, SaffronGold)
                    }

                    // 9-Area 4-State Self-Diagnostic Matrix
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Self-Diagnostic (9 Areas)",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onRunSelfDiagnostic,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonViolet,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("self_diagnostic_run_btn")
                        ) {
                            Text("Self-Diagnostic", fontWeight = FontWeight.Bold)
                        }
                    }
                    selfDiagnosticState?.let { diag ->
                        val overallCol = when (diag.overall) {
                            DiagnosticHealthState.WORKING -> EmeraldSuccess
                            DiagnosticHealthState.DEGRADED -> SaffronGold
                            DiagnosticHealthState.PENDING -> ElectricCyan
                            DiagnosticHealthState.FAILED -> LotusCoral
                        }
                        Text(
                            text = diag.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = overallCol,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("self_diagnostic_summary")
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.testTag("self_diagnostic_rows")
                        ) {
                            diag.rows.forEach { row ->
                                val rowCol = when (row.status) {
                                    DiagnosticHealthState.WORKING -> EmeraldSuccess
                                    DiagnosticHealthState.DEGRADED -> SaffronGold
                                    DiagnosticHealthState.PENDING -> ElectricCyan
                                    DiagnosticHealthState.FAILED -> LotusCoral
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF17143A), RoundedCornerShape(10.dp))
                                        .border(1.dp, rowCol.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = row.area,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = row.status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rowCol,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = row.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (diag.problemReports.isNotEmpty()) {
                            Text(
                                text = "Detected Problem Reports (${diag.problemReports.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = LotusCoral,
                                fontWeight = FontWeight.Bold
                            )
                            diag.problemReports.take(4).forEach { report ->
                                val repCol = when (report.finalStatus) {
                                    DiagnosticHealthState.WORKING -> EmeraldSuccess
                                    DiagnosticHealthState.DEGRADED -> SaffronGold
                                    DiagnosticHealthState.PENDING -> ElectricCyan
                                    DiagnosticHealthState.FAILED -> LotusCoral
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF1B1230),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, repCol.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${report.severity} • ${report.finalStatus.label}: ${report.problem}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = repCol,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Cause: ${report.possibleCause}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Solution: ${report.bestSolution}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Verify: ${report.verification}",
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

                    // Five-Layer Collective Memory Section
                    CollectiveMemorySection(
                        state = collectiveMemoryState,
                        onRunCheck = onRunCollectiveMemoryCheck,
                        onConsolidate = onConsolidateCollectiveMemory,
                        onResolveConflict = onResolveCollectiveConflict
                    )

                    // Three-Server Architecture Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Three-Server Architecture",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = onCheckThreeServers,
                            enabled = !threeServerState.isChecking,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("three_server_check_btn")
                        ) {
                            if (threeServerState.isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricCyan
                                )
                            } else {
                                Text("Check 3 Servers", color = ElectricCyan)
                            }
                        }
                    }
                    Text(
                        text = threeServerState.lastCooperationSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = threeServerState.mediaSessionContinuityNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = SaffronGold
                    )
                    threeServerState.servers.forEach { sNode ->
                        val sCol = when (sNode.health) {
                            ThreeServerHealth.ONLINE -> EmeraldSuccess
                            ThreeServerHealth.OFFLINE -> LotusCoral
                            else -> SaffronGold
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF17143A),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, sCol.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sNode.role.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = sNode.health.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sCol,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${sNode.url.ifBlank { "Not configured" }} • Load ${sNode.activeInFlight}/${sNode.maxCapacity}" +
                                        if (sNode.lastHttpCode > 0) " • HTTP ${sNode.lastHttpCode} (${sNode.latencyMs}ms)" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (sNode.cooperationNote.isNotBlank() || sNode.metricsNote.isNotBlank()) {
                                    Text(
                                        text = listOf(sNode.cooperationNote, sNode.metricsNote)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (sNode.lastError.isNotBlank()) {
                                    Text(
                                        text = sNode.lastError,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LotusCoral,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (editServerRole == sNode.role.name) {
                                                editServerRole = null
                                            } else {
                                                editServerRole = sNode.role.name
                                                editServerUrlInput = sNode.url
                                            }
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("three_server_edit_${sNode.id}")
                                    ) {
                                        Text(
                                            text = if (editServerRole == sNode.role.name) "Cancel" else "Edit URL",
                                            color = ElectricCyan
                                        )
                                    }
                                }
                                if (editServerRole == sNode.role.name) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = editServerUrlInput,
                                            onValueChange = { editServerUrlInput = it },
                                            placeholder = { Text("https://server.example.com") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("three_server_url_input_${sNode.id}")
                                        )
                                        Button(
                                            onClick = {
                                                onUpdateThreeServerUrl(sNode.role, editServerUrlInput)
                                                editServerRole = null
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ElectricCyan,
                                                contentColor = MidnightIndigo
                                            ),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("three_server_save_${sNode.id}")
                                        ) {
                                            Text("Save", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (threeServerState.logs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "3-Server Failover & Audit Log (${threeServerState.logs.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                            threeServerState.logs.take(3).forEach { log ->
                                Text(
                                    text = "• [${log.serverRole}] ${log.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.verified) EmeraldSuccess else SaffronGold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Permission-Based Learning & Memory Control
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF17143A), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = "Permission-based learning",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Permission-Based Learning",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Saved: ${learningState.entries.size} • Secrets blocked: ${learningState.blockedSensitiveAttempts}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = learningState.learningEnabled,
                            onCheckedChange = onToggleLearningPermission,
                            modifier = Modifier.testTag("learning_permission_switch")
                        )
                    }
                    OutlinedTextField(
                        value = learningInput,
                        onValueChange = { learningInput = it },
                        placeholder = { Text("Add preference or test reasoning prompt...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("learning_input_field")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (learningInput.isNotBlank()) {
                                    onAddLearningPreference(learningInput)
                                    learningInput = ""
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("learning_save_pref_btn")
                        ) {
                            Text("Save Pref", color = ElectricCyan)
                        }
                        OutlinedButton(
                            onClick = {
                                if (learningInput.isNotBlank()) {
                                    onBuildReasoningPlan(learningInput)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("learning_build_plan_btn")
                        ) {
                            Text("Plan Steps", color = SaffronGold)
                        }
                    }
                    learningState.lastPlan?.let { plan ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF17143A),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Last Plan • ${plan.detectedLanguage.label} • ${plan.recommendedEngine}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaffronGold,
                                    fontWeight = FontWeight.Bold
                                )
                                plan.steps.forEach { step ->
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (learningState.entries.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            learningState.entries.take(3).forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF17143A), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${entry.category} • ${if (entry.approvedByOwner) "Approved" else "Pending"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (entry.approvedByOwner) EmeraldSuccess else SaffronGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = entry.content,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                textDirection = com.example.ui.UrduRtlUtils.resolveTextDirection(entry.content)
                                            ),
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!entry.approvedByOwner) {
                                        OutlinedButton(
                                            onClick = { onApproveLearnedEntry(entry.id) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("OK", color = EmeraldSuccess)
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteLearnedEntry(entry.id) },
                                        modifier = Modifier.testTag("learning_delete_${entry.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete learned entry",
                                            tint = LotusCoral
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    onClick = onClearLearnedEntries,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("learning_clear_all_btn")
                                ) {
                                    Text("Clear Memory", color = LotusCoral)
                                }
                            }
                        }
                    }

                    // 6-Server Coordination Table
                    Text(
                        text = "Six-Server Coordination",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    state.servers.forEach { node ->
                        val col = when (node.status) {
                            ManagedServerStatus.ONLINE -> EmeraldSuccess
                            ManagedServerStatus.OFFLINE, ManagedServerStatus.AUTH_ERROR -> LotusCoral
                            else -> SaffronGold
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF17143A),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, col.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = when (node.status) {
                                        ManagedServerStatus.ONLINE -> Icons.Rounded.CloudDone
                                        ManagedServerStatus.OFFLINE, ManagedServerStatus.AUTH_ERROR -> Icons.Rounded.CloudOff
                                        else -> Icons.Rounded.WarningAmber
                                    },
                                    contentDescription = node.status.label,
                                    tint = col,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = node.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (node.url.isBlank()) node.roleLabel else node.url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (node.lastError.isNotBlank()) {
                                        Text(
                                            text = node.lastError,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LotusCoral,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = node.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = col,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (node.lastHttpCode > 0) {
                                        Text(
                                            text = "HTTP ${node.lastHttpCode} • ${node.lastLatencyMs}ms",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optional 6th server URL entry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = slot6Input,
                            onValueChange = { slot6Input = it },
                            placeholder = { Text("https://server6.example.com") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("intelligence_slot6_input")
                        )
                        OutlinedButton(
                            onClick = {
                                if (slot6Input.isNotBlank()) {
                                    onSaveSixthServerUrl(slot6Input)
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("intelligence_slot6_save_btn")
                        ) {
                            Text("Save #6")
                        }
                    }

                    // Proactive Recommendations
                    if (state.recommendations.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SaffronGold, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Proactive Recommendations (${state.recommendations.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = SaffronGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        state.recommendations.take(4).forEach { rec ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF17143A),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "P${rec.priority}: ${rec.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = rec.whyNeeded,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (rec.needsApkRebuild) "Needs APK rebuild after approval" else "No APK rebuild needed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }
                    }

                    // Recent Diagnoses & Repairs
                    if (state.repairHistory.isNotEmpty() || state.recentDiagnoses.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Recent Repairs & Errors (${state.repairHistory.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        state.repairHistory.take(4).forEach { rep ->
                            val col = if (rep.verifiedSuccess) EmeraldSuccess else LotusCoral
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF17143A),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${rep.errorCode} • ${rep.component} (${rep.verificationResult})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = col,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = rep.repairAction,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChipLine(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF17143A), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        Text(text = value, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
    }
}
