package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.engine.DailyReportSnapshot
import com.example.engine.ExtendedCapabilityEntry
import com.example.engine.ExtendedRegistryUiState
import com.example.engine.RegistryItemKind
import com.example.engine.VerifiedModuleStatus
import com.example.engine.WebsiteWatcherState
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
 * Displays all 11 Part-1 Engines (6 new, 5 reused) and all 14 Part-2 Agents
 * (new profiles + reused existing engines) with honest real-test statuses only.
 * Browser Use, Playwright & Skyvern are explicitly kept on Big Rani's server only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtendedEnginesPanel(
    registryState: ExtendedRegistryUiState,
    watcherState: WebsiteWatcherState,
    dailyReportState: DailyReportSnapshot,
    onRunRealChecks: () -> Unit,
    onAutoRouteCommand: (String) -> Unit,
    onAddWatcherUrl: (String) -> Unit,
    onRemoveWatcherUrl: (String) -> Unit,
    onCheckWatcherUrlsNow: () -> Unit,
    onGenerateDailyReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    var showAgents by rememberSaveable { mutableStateOf(false) }
    var routeInput by rememberSaveable { mutableStateOf("") }
    var watcherUrlInput by rememberSaveable { mutableStateOf("") }

    val engines = registryState.entries.filter { it.kind == RegistryItemKind.ENGINE }
    val agents = registryState.entries.filter { it.kind == RegistryItemKind.AGENT }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .testTag("extended_engines_panel"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = VelvetSurface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .testTag("extended_engines_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Extended Engines and Agents",
                        tint = ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Extended Engines (11) & Agents (14)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${registryState.newEnginesCount} new • ${registryState.reusedEnginesCount} reused • ${registryState.testedOkCount} verified/monitor",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse panel" else "Expand panel",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Summary chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusCountPill("New Eng: ${registryState.newEnginesCount}", NeonViolet)
                        StatusCountPill("Reused Eng: ${registryState.reusedEnginesCount}", ElectricCyan)
                        StatusCountPill("OK/Mon: ${registryState.testedOkCount}", EmeraldSuccess)
                        StatusCountPill("Needs Setup: ${registryState.needsSetupCount}", AmberWaiting)
                    }

                    Text(
                        text = registryState.lastCheckSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )

                    // Real checks button
                    Button(
                        onClick = onRunRealChecks,
                        enabled = !registryState.isRunningChecks,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("extended_run_real_checks_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonViolet)
                    ) {
                        if (registryState.isRunningChecks) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Running Real Tests…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run Real Checks")
                        }
                    }

                    // Master auto-route input (never asks user which engine)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = routeInput,
                            onValueChange = { routeInput = it },
                            placeholder = { Text("Ask Master (auto-picks engine)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extended_route_input")
                        )
                        Button(
                            onClick = {
                                val cmd = routeInput.trim()
                                if (cmd.isNotEmpty()) {
                                    onAutoRouteCommand(cmd)
                                    routeInput = ""
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("extended_route_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Auto-route command",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Route")
                        }
                    }
                    Text(
                        text = registryState.lastRouteNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )

                    HorizontalDivider(color = OutlineNight.copy(alpha = 0.5f))

                    // Toggle Engines / Agents list
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAgents = false },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("extended_tab_engines"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (!showAgents) VelvetSurfaceHigh else Color.Transparent,
                                contentColor = if (!showAgents) ElectricCyan else InkMuted
                            )
                        ) {
                            Text("Engines (${engines.size})", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { showAgents = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("extended_tab_agents"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (showAgents) VelvetSurfaceHigh else Color.Transparent,
                                contentColor = if (showAgents) ElectricCyan else InkMuted
                            )
                        ) {
                            Text("Agents (${agents.size})", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    val activeList = if (showAgents) agents else engines
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeList.forEach { entry ->
                            ExtendedEntryRow(entry)
                        }
                    }

                    HorizontalDivider(color = OutlineNight.copy(alpha = 0.5f))

                    // Website Change Watcher (lightweight HTTPS SHA-256 hash watcher)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VelvetSurfaceHigh, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Website Change Watcher (Always On • HTTPS)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = watcherState.lastSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = watcherUrlInput,
                                onValueChange = { watcherUrlInput = it },
                                placeholder = { Text("https://example.com") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("watcher_url_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val clean = watcherUrlInput.trim()
                                    if (clean.isNotEmpty()) {
                                        onAddWatcherUrl(clean)
                                        watcherUrlInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("watcher_add_url_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Add")
                            }
                        }
                        watcherState.targets.forEach { target ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${target.status.label} • changes: ${target.changeCount}" +
                                            if (target.lastError.isNotBlank()) " • ${target.lastError}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColorFor(target.status),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveWatcherUrl(target.url) },
                                    modifier = Modifier.testTag("watcher_remove_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove watched URL",
                                        tint = InkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onCheckWatcherUrlsNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("watcher_check_now_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check URLs")
                        }
                    }

                    // Daily Report Engine
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VelvetSurfaceHigh, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Summarize,
                                    contentDescription = null,
                                    tint = NeonViolet,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Daily Report Engine",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = onGenerateDailyReport,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_report_build_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Build Report")
                            }
                        }
                        if (dailyReportState.reportText.isNotBlank()) {
                            Text(
                                text = dailyReportState.reportText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                            )
                        } else {
                            Text(
                                text = "Sleeping — tap Build Report to compile live telemetry.",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }

                    // Explicit exclusion notice
                    Surface(
                        color = SlateOffline.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Exclusion policy",
                                tint = InkMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = registryState.excludedPolicyNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtendedEntryRow(entry: ExtendedCapabilityEntry) {
    val stColor = statusColorFor(entry.status)
    val badgeColor = if (entry.isReused) ElectricCyan else NeonViolet
    val icon = when (entry.status) {
        VerifiedModuleStatus.PASSED_TEST -> Icons.Rounded.CheckCircle
        VerifiedModuleStatus.ALWAYS_ON_MONITOR -> Icons.Rounded.AutoAwesome
        VerifiedModuleStatus.NEEDS_PERMISSION,
        VerifiedModuleStatus.NEEDS_API_KEY,
        VerifiedModuleStatus.NO_TARGETS -> Icons.Rounded.WarningAmber
        VerifiedModuleStatus.FAILED -> Icons.Rounded.ErrorOutline
        VerifiedModuleStatus.SLEEPING,
        VerifiedModuleStatus.WORKING_NOW,
        VerifiedModuleStatus.NOT_TESTED -> Icons.Rounded.Bedtime
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(VelvetSurfaceHigh, RoundedCornerShape(10.dp))
            .border(1.dp, stColor.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = entry.status.label,
                    tint = stColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                color = stColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = entry.status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = stColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniTag(if (entry.isReused) "REUSED" else "NEW", badgeColor)
            MiniTag(if (entry.alwaysOn) "Always On" else "Sleep", if (entry.alwaysOn) EmeraldSuccess else SlateOffline)
            Text(
                text = entry.implementationRef,
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (entry.detail.isNotBlank()) {
            Text(
                text = entry.detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusCountPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MiniTag(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.18f),
        shape = RoundedCornerShape(5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

private fun statusColorFor(status: VerifiedModuleStatus): Color = when (status) {
    VerifiedModuleStatus.PASSED_TEST -> EmeraldSuccess
    VerifiedModuleStatus.ALWAYS_ON_MONITOR -> ElectricCyan
    VerifiedModuleStatus.WORKING_NOW -> NeonViolet
    VerifiedModuleStatus.NEEDS_PERMISSION,
    VerifiedModuleStatus.NEEDS_API_KEY,
    VerifiedModuleStatus.NO_TARGETS -> AmberWaiting
    VerifiedModuleStatus.FAILED -> CrimsonAlert
    VerifiedModuleStatus.SLEEPING,
    VerifiedModuleStatus.NOT_TESTED -> SlateOffline
}
