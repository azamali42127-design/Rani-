package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.CollectiveMemoryDashboardState
import com.example.engine.DiagnosticHealthState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.SaffronGold

@Composable
fun CollectiveMemorySection(
    state: CollectiveMemoryDashboardState,
    onRunCheck: () -> Unit,
    onConsolidate: () -> Unit,
    onResolveConflict: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val overallCol = when (state.overall) {
        DiagnosticHealthState.WORKING -> EmeraldSuccess
        DiagnosticHealthState.DEGRADED -> SaffronGold
        DiagnosticHealthState.PENDING -> ElectricCyan
        DiagnosticHealthState.FAILED -> LotusCoral
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("collective_memory_section"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "5-Layer Collective Memory",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${state.overall.label} • ${state.storageDriver} • ${state.remoteSyncStatus}",
                    style = MaterialTheme.typography.labelSmall,
                    color = overallCol,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRunCheck,
                enabled = !state.isRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MidnightIndigo
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("collective_memory_check_btn")
            ) {
                Text(if (state.isRunning) "Running..." else "5-Layer Check", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onConsolidate,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("collective_memory_consolidate_btn")
            ) {
                Text("Consolidate", color = SaffronGold)
            }
        }

        if (state.lastConsolidationNote.isNotBlank()) {
            Text(
                text = state.lastConsolidationNote,
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldSuccess
            )
        }

        state.layers.forEach { layer ->
            val col = when (layer.status) {
                DiagnosticHealthState.WORKING -> EmeraldSuccess
                DiagnosticHealthState.DEGRADED -> SaffronGold
                DiagnosticHealthState.PENDING -> ElectricCyan
                DiagnosticHealthState.FAILED -> LotusCoral
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17143A), RoundedCornerShape(10.dp))
                    .border(1.dp, col.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layer.layer.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = layer.detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = layer.status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = col,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (state.openConflicts.isNotEmpty()) {
            Text(
                text = "Open Memory Conflicts (${state.openConflicts.size})",
                style = MaterialTheme.typography.labelMedium,
                color = SaffronGold,
                fontWeight = FontWeight.Bold
            )
            state.openConflicts.take(3).forEach { conflict ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1F1630),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SaffronGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Key: ${conflict.memoryKey}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaffronGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Old: ${conflict.existingContent}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "New: ${conflict.proposedContent}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onResolveConflict(conflict.id, false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("conflict_keep_${conflict.id}")
                            ) {
                                Text("Keep Old", color = Color.White)
                            }
                            Button(
                                onClick = { onResolveConflict(conflict.id, true) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSuccess,
                                    contentColor = MidnightIndigo
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("conflict_accept_${conflict.id}")
                            ) {
                                Text("Accept New", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        state.lastResult?.let { res ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF141835),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Last Run • ${res.language} • ${res.tone} • ${res.selectedEngine} / ${res.selectedAgent}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Verified=${res.verified} • LTM=${res.matchedLongTermMemories.size} • Turns=${res.recentTurnsCount} • BackRef=${res.referencedPreviousTurn}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (res.verified) EmeraldSuccess else LotusCoral
                    )
                    Text(
                        text = res.followUpHint,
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
