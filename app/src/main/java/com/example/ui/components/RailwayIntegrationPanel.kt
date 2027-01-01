package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.EngineDiagnosticResult
import com.example.engine.IntegrationVerdict
import com.example.engine.RailwayIntegrationUiState
import com.example.engine.RailwayTaskStatus
import com.example.ui.theme.AmberWaiting
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.InkMuted
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.OutlineNight
import com.example.ui.theme.SlateOffline
import com.example.ui.theme.VelvetSurface
import com.example.ui.theme.VelvetSurfaceHigh

/**
 * Compact dark M3 status card showing truthful live verdicts for all 14 Railway + Android
 * engine systems, tracked background tasks, and safe WhatsApp Web / Memory Sync controls.
 * Never displays raw tokens or fabricated PASS badges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RailwayIntegrationPanel(
    state: RailwayIntegrationUiState,
    onRunDiagnostics: () -> Unit,
    onSyncMemory: () -> Unit,
    onOpenWhatsAppWeb: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(true) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, NeonViolet.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .testTag("railway_integration_panel"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = VelvetSurface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .testTag("railway_panel_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = "Big Rani Railway Master Integration",
                        tint = NeonViolet,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Big Rani Railway Bridge (14 Engines)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "v${state.backendVersion} • Auth: ${if (state.hasBearerSession) "Signed In" else "Needs Sign-In"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse Railway panel" else "Expand Railway panel",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VerdictPill("PASS: ${state.passCount}", EmeraldSuccess)
                        VerdictPill("Needs Action: ${state.needsActionCount}", AmberWaiting)
                        VerdictPill("FAIL: ${state.failCount}", CrimsonAlert)
                    }

                    Text(
                        text = state.lastSyncSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRunDiagnostics,
                            enabled = !state.isRunningDiagnostics,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("railway_run_14_test_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonViolet)
                        ) {
                            if (state.isRunningDiagnostics) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing…")
                            } else {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test 14 Engines")
                            }
                        }
                        OutlinedButton(
                            onClick = onSyncMemory,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("railway_sync_memory_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Sync, "Sync Memory", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenWhatsAppWeb,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("railway_open_whatsapp_web_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Public, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open WhatsApp Web (External Browser)")
                    }

                    HorizontalDivider(color = OutlineNight.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.engines.forEach { item ->
                            RailwayEngineRow(item)
                        }
                    }

                    if (state.trackedTasks.isNotEmpty()) {
                        HorizontalDivider(color = OutlineNight.copy(alpha = 0.5f))
                        Text(
                            text = "Tracked Tasks (ID • Retry • Timeout Guard)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan
                        )
                        state.trackedTasks.take(5).forEach { task ->
                            val tColor = when (task.status) {
                                RailwayTaskStatus.COMPLETED -> EmeraldSuccess
                                RailwayTaskStatus.RUNNING -> ElectricCyan
                                RailwayTaskStatus.PENDING -> AmberWaiting
                                RailwayTaskStatus.FAILED -> CrimsonAlert
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(VelvetSurfaceHigh, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${task.title} (${task.taskId})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = task.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                VerdictPill("${task.status.label} ${task.attempts}/${task.maxAttempts}", tColor)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailwayEngineRow(item: EngineDiagnosticResult) {
    val color = when (item.verdict) {
        IntegrationVerdict.PASS -> EmeraldSuccess
        IntegrationVerdict.FAIL -> CrimsonAlert
        IntegrationVerdict.NEEDS_AUTH,
        IntegrationVerdict.NEEDS_PERMISSION,
        IntegrationVerdict.NEEDS_BACKEND_ROUTE -> AmberWaiting
        IntegrationVerdict.RUNNING -> ElectricCyan
        IntegrationVerdict.PENDING -> SlateOffline
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(VelvetSurfaceHigh, RoundedCornerShape(10.dp))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = item.engineName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            VerdictPill(item.verdict.label, color)
        }
        Text(
            text = "${item.reusedFrom} — ${item.detail}",
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerdictPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
