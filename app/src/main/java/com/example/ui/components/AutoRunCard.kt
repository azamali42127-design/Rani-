package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.AutoRunState
import com.example.engine.AutoRunStepStatus
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * Single on-screen Auto Run bar + unified result card shown right on the Engines screen.
 * Keeps the user on the same screen, displays Plan, Code & Check, and Sample Picture
 * together with Copy buttons for each part plus Copy All and Read Aloud.
 */
@Composable
fun AutoRunCard(
    state: AutoRunState,
    previewBitmap: Bitmap?,
    isLiveCallActive: Boolean,
    onStartAutoRun: (String) -> Unit,
    onConfirmBigAction: () -> Unit,
    onCancelBigAction: () -> Unit,
    onReadSummaryAloud: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var commandInput by rememberSaveable { mutableStateOf(state.command) }
    var copiedSection by remember(state.lastUpdatedMs) { mutableStateOf<String?>(null) }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedSection = label
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141033)),
        border = BorderStroke(
            1.dp,
            if (state.isRunning) ElectricCyan else NeonViolet.copy(alpha = 0.55f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Auto Run",
                        tint = ElectricCyan
                    )
                    Column {
                        Text(
                            text = "Auto Run",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Master picks & runs all needed engines on its own",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Mic status",
                        tint = if (isLiveCallActive) EmeraldSuccess else ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isLiveCallActive) "Call live" else "Mic free",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLiveCallActive) EmeraldSuccess else Color.White
                    )
                }
            }

            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("Type a command, e.g. make a login page") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_run_command_input")
            )

            Button(
                onClick = { onStartAutoRun(commandInput) },
                enabled = !state.isRunning && commandInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MidnightIndigo
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("auto_run_button")
            ) {
                if (state.isRunning) {
                    CircularProgressIndicator(
                        color = MidnightIndigo,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Running steps automatically…", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Auto Run", fontWeight = FontWeight.Bold)
                }
            }

            // Big action confirmation (money, delete, public posting)
            AnimatedVisibility(visible = state.awaitingBigActionConfirmation) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF281326),
                    border = BorderStroke(1.dp, LotusCoral),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Confirm Big Action (${state.pendingBigActionReason.orEmpty()})",
                            style = MaterialTheme.typography.titleSmall,
                            color = LotusCoral,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onConfirmBigAction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSuccess,
                                    contentColor = MidnightIndigo
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auto_run_confirm_big_action")
                            ) {
                                Text("Confirm & Run", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onCancelBigAction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auto_run_cancel_big_action")
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }

            // Step status list (shows sleep/awake/done/self-fixed/failed live)
            if (state.steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.steps.forEachIndexed { idx, step ->
                        val color = when (step.status) {
                            AutoRunStepStatus.DONE -> EmeraldSuccess
                            AutoRunStepStatus.FIXED_ON_RETRY -> ElectricCyan
                            AutoRunStepStatus.RUNNING -> NeonViolet
                            AutoRunStepStatus.FAILED -> CrimsonAlert
                            AutoRunStepStatus.SLEEPING -> Color(0xFF94A3B8)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1A153E),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${step.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = step.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (step.failureReason != null) {
                                    Text(
                                        text = "Why it failed: ${step.failureReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CrimsonAlert
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Single unified final result card (Plan + Code + Sample Picture + Copy buttons + Read Aloud)
            AnimatedVisibility(visible = state.hasCompletedRun) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E0B24),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_run_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Finished Result: ${state.command}",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.Bold
                        )

                        if (state.failedSteps.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF2E1220),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = "Failed step",
                                        tint = CrimsonAlert,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = state.failedSteps.joinToString("\n"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Part 1: Plan
                        if (state.planText.isNotBlank()) {
                            AutoRunResultSection(
                                title = "Plan & Design",
                                text = state.planText,
                                isMonospace = false,
                                isCopied = copiedSection == "Plan",
                                copyTag = "auto_run_copy_plan",
                                onCopy = { copyToClipboard("Plan", state.planText) }
                            )
                        }

                        // Part 2: Code & Code Agent Check
                        if (state.codeText.isNotBlank()) {
                            AutoRunResultSection(
                                title = "Kotlin Code & Check",
                                text = state.codeText,
                                isMonospace = true,
                                isCopied = copiedSection == "Code",
                                copyTag = "auto_run_copy_code",
                                onCopy = { copyToClipboard("Code", state.codeText) }
                            )
                        }

                        // Part 3: Sample Picture
                        if (previewBitmap != null || state.imageLabel.isNotBlank() || state.imageError != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sample Picture",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val picCopyText = state.imageLabel.ifBlank {
                                        state.imagePrompt.ifBlank { state.imageError.orEmpty() }
                                    }
                                    OutlinedButton(
                                        onClick = { copyToClipboard("Picture", picCopyText) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("auto_run_copy_image")
                                    ) {
                                        Icon(
                                            imageVector = if (copiedSection == "Picture") Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy picture details",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (copiedSection == "Picture") "Copied" else "Copy")
                                    }
                                }
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap.asImageBitmap(),
                                        contentDescription = "Sample design picture for ${state.command}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                                if (state.imageError != null) {
                                    Text(
                                        text = "Picture could not be created: ${state.imageError}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CrimsonAlert
                                    )
                                } else if (state.imageLabel.isNotBlank()) {
                                    Text(
                                        text = state.imageLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Copy All + Read Aloud
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { copyToClipboard("All", state.fullCopyText) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSuccess,
                                    contentColor = MidnightIndigo
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auto_run_copy_all")
                            ) {
                                Icon(
                                    imageVector = if (copiedSection == "All") Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy all results",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (copiedSection == "All") "Copied All" else "Copy All", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onReadSummaryAloud(state.summaryText) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auto_run_read_summary")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Read summary aloud",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Read Summary")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoRunResultSection(
    title: String,
    text: String,
    isMonospace: Boolean,
    isCopied: Boolean,
    copyTag: String,
    onCopy: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                onClick = onCopy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(copyTag)
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy $title",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isCopied) "Copied" else "Copy")
            }
        }
        SelectionContainer {
            Text(
                text = text,
                style = if (isMonospace) {
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF19143B))
                    .padding(10.dp)
            )
        }
    }
}
