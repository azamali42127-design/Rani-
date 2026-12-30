package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CommandCentreStateMapper
import com.example.engine.CommandModuleState
import com.example.engine.CoreIntelligenceNode
import com.example.engine.MemoryHubSummary
import com.example.ui.theme.AmberWaiting
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SlateOffline

fun moduleStateColor(state: CommandModuleState): Color = when (state) {
    CommandModuleState.RUNNING -> EmeraldSuccess
    CommandModuleState.WAITING -> AmberWaiting
    CommandModuleState.COMPLETED -> EmeraldSuccess
    CommandModuleState.IDLE -> Color.White.copy(alpha = 0.28f)
    CommandModuleState.ERROR -> CrimsonAlert
    CommandModuleState.OFFLINE -> SlateOffline
}

fun moduleStateIcon(state: CommandModuleState): ImageVector = when (state) {
    CommandModuleState.RUNNING -> Icons.Rounded.PlayArrow
    CommandModuleState.WAITING -> Icons.Rounded.HourglassTop
    CommandModuleState.COMPLETED -> Icons.Rounded.CheckCircle
    CommandModuleState.IDLE -> Icons.Rounded.RadioButtonUnchecked
    CommandModuleState.ERROR -> Icons.Rounded.ErrorOutline
    CommandModuleState.OFFLINE -> Icons.Rounded.CloudOff
}

fun engineModuleIcon(id: String): ImageVector = when (id) {
    CommandCentreStateMapper.ID_NLU -> Icons.Rounded.GraphicEq
    CommandCentreStateMapper.ID_CONTEXT -> Icons.Rounded.Memory
    CommandCentreStateMapper.ID_DIALOGUE -> Icons.Rounded.Forum
    CommandCentreStateMapper.ID_RESPONSE -> Icons.Rounded.AutoAwesome
    CommandCentreStateMapper.ID_ACTION -> Icons.Rounded.Hub
    else -> Icons.Rounded.Psychology
}

/**
 * Vertical mobile-responsive Command Centre hero diagram:
 * Main Conversation Memory hub connected by live status-colored animated lines
 * to the five intelligence engine modules.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandCentreGraphCard(
    memoryHub: MemoryHubSummary,
    fiveEngines: List<CoreIntelligenceNode>,
    onMemoryHubClick: () -> Unit,
    onEngineNodeClick: (CoreIntelligenceNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "cc_live_connections")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cc_pulse"
    )
    val glow by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cc_glow"
    )

    val hubColor = moduleStateColor(memoryHub.state)
    val topRow = fiveEngines.take(3)
    val bottomRow = fiveEngines.drop(3).take(2)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0C0A24)),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(hubColor.copy(alpha = 0.55f), ElectricCyan.copy(alpha = 0.25f), NeonViolet.copy(alpha = 0.35f))
                ),
                shape = RoundedCornerShape(24.dp)
            )
            .testTag("command_centre_hub_canvas")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Central Main Conversation Memory Hub
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onMemoryHubClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("main_conversation_memory_hub")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(hubColor.copy(alpha = 0.40f * glow), Color.Transparent)
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .border(2.2.dp, hubColor, CircleShape)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_rani_avatar),
                                contentDescription = "Main Conversation Memory",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF0C0A24),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                                .size(22.dp)
                                .border(1.5.dp, hubColor, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = moduleStateIcon(memoryHub.state),
                                    contentDescription = memoryHub.state.label,
                                    tint = hubColor,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Main Conversation Memory",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = memoryHub.statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = hubColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MemoryStatChip("LTM", "${memoryHub.ltmActive}")
                        MemoryStatChip("Turns", "${memoryHub.turnsCount}")
                        MemoryStatChip("Ctx", "${memoryHub.contextsCount}")
                        MemoryStatChip("Ref", "${memoryHub.reflectionsCount}")
                        MemoryStatChip("Runs", "${memoryHub.orchestrationsCount}")
                        if (memoryHub.openConflictsCount > 0) {
                            MemoryStatChip("Conflicts", "${memoryHub.openConflictsCount}", CrimsonAlert)
                        }
                    }
                }
            }

            // 2. Animated Live Connection Lines: Memory Hub -> Top 3 Engine Nodes
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                val origin = Offset(size.width / 2f, 2f)
                val anchors = listOf(0.165f, 0.50f, 0.835f)
                topRow.forEachIndexed { idx, node ->
                    val target = Offset(size.width * anchors[idx], size.height - 2f)
                    drawConnectionLine(
                        start = origin,
                        end = target,
                        state = node.state,
                        pulse = (pulse + idx * 0.22f) % 1f,
                        glow = glow
                    )
                }
            }

            // 3. Top Row of 3 Intelligence Engines
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topRow.forEach { node ->
                    GraphEngineNodePill(
                        node = node,
                        onClick = { onEngineNodeClick(node) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Animated Live Connection Lines: Memory Bus -> Bottom 2 Engine Nodes
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                val origin = Offset(size.width / 2f, 2f)
                // Central vertical trunk hint
                drawLine(
                    color = hubColor.copy(alpha = 0.28f),
                    start = origin,
                    end = Offset(size.width / 2f, size.height * 0.35f),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
                val trunkBottom = Offset(size.width / 2f, size.height * 0.35f)
                val anchors = listOf(0.25f, 0.75f)
                bottomRow.forEachIndexed { idx, node ->
                    val target = Offset(size.width * anchors[idx], size.height - 2f)
                    drawConnectionLine(
                        start = trunkBottom,
                        end = target,
                        state = node.state,
                        pulse = (pulse + 0.45f + idx * 0.25f) % 1f,
                        glow = glow
                    )
                }
            }

            // 5. Bottom Row of 2 Intelligence Engines
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                bottomRow.forEach { node ->
                    GraphEngineNodePill(
                        node = node,
                        onClick = { onEngineNodeClick(node) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = memoryHub.storageLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))
            // 6. Status Color Legend
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LegendDot("Running", EmeraldSuccess)
                LegendDot("Waiting", AmberWaiting)
                LegendDot("Completed", EmeraldSuccess, completedRing = true)
                LegendDot("Idle", Color.White.copy(alpha = 0.3f))
                LegendDot("Error", CrimsonAlert)
                LegendDot("Offline", SlateOffline)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawConnectionLine(
    start: Offset,
    end: Offset,
    state: CommandModuleState,
    pulse: Float,
    glow: Float
) {
    val color = moduleStateColor(state)
    val dashed = state == CommandModuleState.OFFLINE || state == CommandModuleState.WAITING
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) else null
    val strokeW = when (state) {
        CommandModuleState.RUNNING -> 4.2f
        CommandModuleState.ERROR -> 3.6f
        CommandModuleState.WAITING -> 3.2f
        CommandModuleState.COMPLETED -> 2.8f
        CommandModuleState.OFFLINE -> 2.0f
        CommandModuleState.IDLE -> 1.6f
    }

    drawLine(
        color = color.copy(alpha = if (state == CommandModuleState.IDLE) 0.35f else 0.9f),
        start = start,
        end = end,
        strokeWidth = strokeW,
        cap = StrokeCap.Round,
        pathEffect = effect
    )

    if (state == CommandModuleState.RUNNING || state == CommandModuleState.WAITING) {
        val px = start.x + (end.x - start.x) * pulse
        val py = start.y + (end.y - start.y) * pulse
        drawCircle(color = color.copy(alpha = 0.45f * glow), radius = 10f, center = Offset(px, py))
        drawCircle(color = Color.White, radius = 4.5f, center = Offset(px, py))
    } else if (state == CommandModuleState.ERROR) {
        val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
        drawCircle(color = CrimsonAlert.copy(alpha = 0.35f * glow), radius = 9f, center = mid)
        drawCircle(color = CrimsonAlert, radius = 4.5f, center = mid)
    }

    drawCircle(
        color = color,
        radius = if (state == CommandModuleState.IDLE) 4f else 5.5f,
        center = end
    )
}

@Composable
private fun GraphEngineNodePill(
    node: CoreIntelligenceNode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val col = moduleStateColor(node.state)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141133),
        modifier = modifier
            .height(64.dp)
            .border(
                width = if (node.state == CommandModuleState.RUNNING || node.state == CommandModuleState.ERROR) 1.5.dp else 1.dp,
                color = col.copy(alpha = if (node.state == CommandModuleState.IDLE) 0.25f else 0.72f),
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("graph_node_${node.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = engineModuleIcon(node.id),
                    contentDescription = null,
                    tint = col,
                    modifier = Modifier.size(14.dp)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(col)
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = node.title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
                color = if (node.state == CommandModuleState.OFFLINE) Color.White.copy(alpha = 0.72f) else Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MemoryStatChip(label: String, value: String, accent: Color = ElectricCyan) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF16133A),
        modifier = Modifier.border(0.8.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.65f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color, completedRing: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (completedRing) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(11.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Spacer(modifier = Modifier.width(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}
