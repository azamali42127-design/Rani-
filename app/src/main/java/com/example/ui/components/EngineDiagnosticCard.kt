package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.QuotaCooldownState
import com.example.engine.EngineDiagnosticReport
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shown on EVERY engine screen/panel so the user always sees the 3 mandatory fields:
 * 1. کیا مسئلہ ہے (What is the problem)
 * 2. کیوں ہوا (Why it happened)
 * 3. حل کیا ہے (Easiest solution first)
 * plus the exact quota reset clock time (when quota is exhausted) and the FULL raw error.
 */
@Composable
fun EngineDiagnosticCard(
    engineTitle: String,
    diagnostic: EngineDiagnosticReport?,
    quotaCooldown: QuotaCooldownState?,
    onSendToRani: (EngineDiagnosticReport) -> Unit,
    onClear: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    var copied by remember(diagnostic?.rawError) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val hasError = diagnostic != null
    val hasActiveQuota = quotaCooldown != null || diagnostic?.isQuotaError == true
    val accent = when {
        hasError -> LotusCoral
        hasActiveQuota -> Color(0xFFFFB74D)
        else -> EmeraldSuccess
    }
    val container = when {
        hasError -> Color(0xFF21101C)
        hasActiveQuota -> Color(0xFF241B10)
        else -> Color(0xFF101929)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = if (hasError || hasActiveQuota) 0.55f else 0.30f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("engine_diagnostic_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            hasError -> Icons.Rounded.ErrorOutline
                            hasActiveQuota -> Icons.Rounded.Schedule
                            else -> Icons.Rounded.CheckCircleOutline
                        },
                        contentDescription = if (hasError) "Engine error" else "Engine status",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasError) {
                            "${diagnostic.engineTitle} • ${diagnostic.errorCodeBadge}"
                        } else {
                            "$engineTitle • Diagnostic"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (diagnostic != null) {
                    Text(
                        text = fmt.format(Date(diagnostic.timestampMs)),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (hasActiveQuota) "QUOTA" else "OK",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Active Quota Reset Clock Banner (matches top chat quota banner time)
            val quotaResetClock = quotaCooldown?.resumeTimeText ?: diagnostic?.quotaResumeTimeText
            val quotaRemSecs = quotaCooldown?.remainingSeconds ?: diagnostic?.quotaRemainingSeconds ?: 0L
            AnimatedVisibility(visible = hasActiveQuota && !quotaResetClock.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CrimsonAlert.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, Color(0xFFFFB74D).copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("engine_quota_reset_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Quota reset time",
                            tint = Color(0xFFFFD59E),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = buildString {
                                append("کوٹا دوبارہ چالو ہونے کا وقت: $quotaResetClock")
                                if (quotaRemSecs > 0L) append(" (${quotaRemSecs}s باقی)")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFE6BF)
                        )
                    }
                }
            }

            // 3 Required Diagnostic Fields: کیا مسئلہ ہے • کیوں ہوا • حل کیا ہے
            DiagnosticFieldRow(
                label = "کیا مسئلہ ہے",
                value = when {
                    diagnostic != null -> diagnostic.problemSummary
                    quotaCooldown != null -> "API کوٹا ختم ہے — ${quotaCooldown.resumeTimeText} بجے دوبارہ چالو ہوگا۔"
                    else -> "ابھی کوئی ایرر نہیں ہے۔"
                },
                labelColor = if (hasError || hasActiveQuota) LotusCoral else EmeraldSuccess
            )
            DiagnosticFieldRow(
                label = "کیوں ہوا",
                value = when {
                    diagnostic != null -> diagnostic.whyItHappened
                    quotaCooldown != null -> "ایک وقت میں زیادہ درخواستیں چلی گئیں یا مفت API لمٹ پوری ہو گئی۔"
                    else -> "یہ انجن ابھی نارمل حالت میں ہے۔"
                },
                labelColor = Color(0xFFFFD59E)
            )
            DiagnosticFieldRow(
                label = "حل کیا ہے",
                value = when {
                    diagnostic != null -> diagnostic.easySolution
                    quotaCooldown != null -> "یوں نہیں کہ بار بار retry کریں — ${quotaCooldown.resumeTimeText} بجے تک انتظار کریں یا دوسرا ماڈل/سرور چنیں۔"
                    else -> "اگر کوئی ایرر (400 / کوٹا / نیٹ ورک) آیا تو پورا اصل ایرر اور آسان حل فوراً یہاں اور رانی کے پاس آ جائے گا۔"
                },
                labelColor = ElectricCyan
            )

            // Full Raw Error Box (never hidden behind "pending")
            if (diagnostic != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0714),
                    border = BorderStroke(1.dp, LotusCoral.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "پورا اصل ایرر (Raw Error)",
                            style = MaterialTheme.typography.labelSmall,
                            color = LotusCoral.copy(alpha = 0.9f),
                            fontWeight = FontWeight.Bold
                        )
                        SelectionContainer {
                            Text(
                                text = diagnostic.rawError,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                ),
                                color = Color(0xFFFFE5EC),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Transparent)
                            )
                        }
                    }
                }

                // Actions: Copy • Ask Rani • Clear (all >=48.dp touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val text = buildString {
                                appendLine("${diagnostic.engineTitle} (${diagnostic.errorCodeBadge})")
                                appendLine("کیا مسئلہ ہے: ${diagnostic.problemSummary}")
                                appendLine("کیوں ہوا: ${diagnostic.whyItHappened}")
                                appendLine("حل کیا ہے: ${diagnostic.easySolution}")
                                if (!diagnostic.quotaResumeTimeText.isNullOrBlank()) {
                                    appendLine("کوٹا دوبارہ چالو ہونے کا وقت: ${diagnostic.quotaResumeTimeText}")
                                }
                                append("Raw Error: ${diagnostic.rawError}")
                            }
                            cm?.setPrimaryClip(ClipData.newPlainText("Engine Diagnostic", text))
                            copied = true
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("engine_diag_copy_button")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = "Copy error details",
                            tint = if (copied) EmeraldSuccess else ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (copied) "Copied" else "Copy", maxLines = 1)
                    }

                    Button(
                        onClick = { onSendToRani(diagnostic) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MidnightIndigo
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("engine_diag_send_rani_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send error to Rani",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rani سے پوچھیں", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = { onClear(diagnostic.engineId) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("engine_diag_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear engine error",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticFieldRow(
    label: String,
    value: String,
    labelColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = labelColor
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = Color(0xFFF3F2FA)
        )
    }
}
