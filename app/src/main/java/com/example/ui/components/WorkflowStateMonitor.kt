package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.WorkerStatus
import com.example.engine.WorkflowSnapshot
import com.example.engine.WorkflowStage
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.NeonViolet

/**
 * Compact, driving-readable live workflow progress pill shown on the Voice Stage
 * ONLY when a task workflow is actively executing, retrying, using fallback, or failed.
 */
@Composable
fun WorkflowProgressPill(
    snapshot: WorkflowSnapshot,
    visible: Boolean,
    onInspectDetails: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && snapshot.currentStage != WorkflowStage.IDLE,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val accentColor = when {
            snapshot.currentStage == WorkflowStage.FAILED -> LotusCoral
            snapshot.fallbackActive -> Color(0xFFFFB74D)
            snapshot.isRetrying -> Color(0xFFFFD54F)
            snapshot.currentStage == WorkflowStage.COMPLETED -> EmeraldSuccess
            else -> ElectricCyan
        }
        val animatedProgress by animateFloatAsState(
            targetValue = (snapshot.completionPercent / 100f).coerceIn(0f, 1f),
            animationSpec = spring(stiffness = 260f),
            label = "workflowPillProgress"
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141229),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onInspectDetails() }
                .testTag("workflow_progress_pill")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            snapshot.currentStage == WorkflowStage.FAILED -> Icons.Rounded.ErrorOutline
                            snapshot.fallbackActive -> Icons.Rounded.SwapHoriz
                            snapshot.isRetrying -> Icons.Rounded.Refresh
                            snapshot.currentStage == WorkflowStage.COMPLETED -> Icons.Rounded.CheckCircle
                            else -> Icons.Rounded.AutoAwesome
                        },
                        contentDescription = snapshot.currentStage.label,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${snapshot.currentStage.label.uppercase()} • ${snapshot.completionPercent}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (snapshot.isRetrying) {
                        StatusMiniChip(
                            label = "Retry ${snapshot.retryAttempt}/${snapshot.maxRetries}",
                            color = Color(0xFFFFD54F)
                        )
                    } else if (snapshot.fallbackActive) {
                        StatusMiniChip(
                            label = "Fallback",
                            color = Color(0xFFFFB74D)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dismiss_workflow_pill_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss workflow monitor",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 10.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                val statusText = when {
                    !snapshot.activeErrorOrWarning.isNullOrBlank() -> snapshot.activeErrorOrWarning
                    snapshot.activeRouteLabel.isNotBlank() -> "${snapshot.selectedEngine} → ${snapshot.activeRouteLabel}"
                    else -> snapshot.promptPreview
                }
                if (statusText.isNotBlank()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!snapshot.activeErrorOrWarning.isNullOrBlank()) accentColor else Color.White.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full visible State Machine + Worker Pool Monitor shown inside the top-corner Menu sheet.
 */
@Composable
fun WorkflowMonitorSection(
    snapshot: WorkflowSnapshot,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        snapshot.currentStage == WorkflowStage.FAILED -> LotusCoral
        snapshot.fallbackActive -> Color(0xFFFFB74D)
        snapshot.isRetrying -> Color(0xFFFFD54F)
        snapshot.currentStage == WorkflowStage.COMPLETED -> EmeraldSuccess
        snapshot.currentStage == WorkflowStage.IDLE -> NeonViolet
        else -> ElectricCyan
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (snapshot.completionPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 220f),
        label = "workflowMenuProgress"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF191632),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("workflow_monitor_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (snapshot.currentStage == WorkflowStage.IDLE) {
                            "Workflow Idle"
                        } else {
                            "${snapshot.currentStage.label.uppercase()} (${snapshot.currentStage.urduLabel})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    if (snapshot.activeRouteLabel.isNotBlank()) {
                        Text(
                            text = "Route: ${snapshot.activeRouteLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "${snapshot.completionPercent}%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            // Formal Stage Stepper: Parse -> Verify -> Execute -> Response
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val orderedStages = listOf(
                    WorkflowStage.INPUT_PARSING to "Parse",
                    WorkflowStage.VERIFICATION to "Verify",
                    WorkflowStage.EXECUTION to "Execute",
                    WorkflowStage.RESPONSE to "Response"
                )
                orderedStages.forEach { (stage, shortName) ->
                    val reached = snapshot.currentStage == WorkflowStage.COMPLETED ||
                        snapshot.completionPercent >= stage.defaultPct
                    val isCurrent = snapshot.currentStage == stage
                    val chipColor = when {
                        isCurrent && snapshot.currentStage == WorkflowStage.FAILED -> LotusCoral
                        isCurrent -> accentColor
                        reached -> EmeraldSuccess
                        else -> Color.White.copy(alpha = 0.25f)
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = chipColor.copy(alpha = if (isCurrent || reached) 0.18f else 0.06f),
                        border = BorderStroke(1.dp, chipColor.copy(alpha = if (isCurrent) 0.85f else 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = shortName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = chipColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (snapshot.isRetrying || snapshot.fallbackActive || !snapshot.activeErrorOrWarning.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (snapshot.currentStage == WorkflowStage.FAILED) Icons.Rounded.ErrorOutline else Icons.Rounded.WarningAmber,
                            contentDescription = "Active warning or error",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = snapshot.activeErrorOrWarning
                                ?: if (snapshot.fallbackActive) "Fallback server route active" else "Auto-retry ${snapshot.retryAttempt}/${snapshot.maxRetries}",
                            style = MaterialTheme.typography.bodySmall,
                            color = accentColor
                        )
                    }
                }
            }

            if (snapshot.workers.isNotEmpty()) {
                Text(
                    text = "Worker Pool (${snapshot.workers.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.workers.forEach { worker ->
                        val wColor = when (worker.status) {
                            WorkerStatus.DONE -> EmeraldSuccess
                            WorkerStatus.FAILED -> LotusCoral
                            WorkerStatus.FALLBACK -> Color(0xFFFFB74D)
                            WorkerStatus.RETRYING -> Color(0xFFFFD54F)
                            WorkerStatus.RUNNING -> ElectricCyan
                            WorkerStatus.QUEUED -> Color.White.copy(alpha = 0.45f)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF100E22))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(wColor)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = worker.workerName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = worker.note.ifBlank { worker.subTaskTitle },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusMiniChip(
                                label = if (worker.attempt > 1) "${worker.status.label} #${worker.attempt}" else worker.status.label,
                                color = wColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusMiniChip(
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
