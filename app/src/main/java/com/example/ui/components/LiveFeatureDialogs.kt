package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ai.RaniGeminiRepository.BilingualTransformMode
import com.example.engine.BilingualTranscriptionState
import com.example.network.NetworkReconnectEvent
import com.example.service.LiveStreamState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NetworkAndStreamDialog(
    streamState: LiveStreamState,
    isNetworkConnected: Boolean,
    networkLabel: String,
    reconnectAttempts: Int,
    sessionResumedCount: Int,
    totalDisconnects: Int,
    totalReconnects: Int,
    networkHandoffCount: Int,
    pendingQueueSize: Int,
    bargeInEnabled: Boolean,
    bargeInCount: Int,
    isSpeaking: Boolean,
    networkEvents: List<NetworkReconnectEvent>,
    onToggleBargeIn: (Boolean) -> Unit,
    onInterruptSpeech: () -> Unit,
    onReconnectNow: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MidnightIndigo,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, ElectricCyan, RoundedCornerShape(22.dp))
                .testTag("network_stream_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isNetworkConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = if (isNetworkConnected) EmeraldSuccess else LotusCoral
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Streaming & Auto-Reconnect",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Full-Duplex Voice Streaming & Instant Barge-In Control
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF141133),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Full-Duplex Barge-In (فوری مداخلت)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Interrupt Rani immediately just by speaking ($bargeInCount triggered)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB8C0D9)
                                )
                            }
                            Switch(
                                checked = bargeInEnabled,
                                onCheckedChange = onToggleBargeIn,
                                modifier = Modifier.testTag("dialog_barge_in_switch")
                            )
                        }
                        if (isSpeaking) {
                            Button(
                                onClick = onInterruptSpeech,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LotusCoral,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dialog_interrupt_speech_button")
                            ) {
                                Icon(Icons.Rounded.PanTool, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Interrupt Speech Now (Barge-In)")
                            }
                        }
                    }
                }

                // Network Resilience Metrics
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF101B38),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Transport: $networkLabel • State: ${streamState.name}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isNetworkConnected) EmeraldSuccess else LotusCoral
                        )
                        Text(
                            text = "Resumed Sessions: $sessionResumedCount • Handoffs: $networkHandoffCount • Queued Msgs: $pendingQueueSize",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        Text(
                            text = "Disconnects: $totalDisconnects • Restored: $totalReconnects • Retries: $reconnectAttempts",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB8C0D9)
                        )
                        Button(
                            onClick = onReconnectNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = MidnightIndigo
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dialog_reconnect_now_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reconnect & Flush Queue Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(
                    text = "Background Auto-Reconnect Timeline",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )
                if (networkEvents.isEmpty()) {
                    Text(
                        text = "Connection stable — background Wi-Fi/5G monitor is armed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB8C0D9)
                    )
                } else {
                    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        networkEvents.take(15).forEach { evt ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF15193B),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${fmt.format(Date(evt.timestampMs))} [${evt.transport}] ${evt.detail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (evt.eventType in setOf("DISCONNECTED", "UNAVAILABLE", "OFFLINE")) LotusCoral else EmeraldSuccess,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BilingualTranscriptionDialog(
    state: BilingualTranscriptionState,
    onConvert: (BilingualTransformMode) -> Unit,
    onSpeakText: (String) -> Unit,
    onSaveToNotes: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MidnightIndigo,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, NeonViolet, RoundedCornerShape(22.dp))
                .testTag("bilingual_transcription_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Urdu + English Transcription",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Live Streaming Caption Preview with Code-Switch Tag
                if (state.liveUserText.isNotBlank() || state.liveAssistantText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF141133),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.liveUserText.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = ElectricCyan.copy(alpha = 0.2f)) {
                                        Text(
                                            text = state.liveUserProfile.badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "You: ${state.liveUserText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                            }
                            if (state.liveAssistantText.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = EmeraldSuccess.copy(alpha = 0.2f)) {
                                        Text(
                                            text = state.liveAssistantProfile.badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldSuccess,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "Rani: ${state.liveAssistantText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFE3E8FF)
                                    )
                                }
                            }
                        }
                    }
                }

                // Script Conversion & Cleanup Chips
                Text(
                    text = "AI Code-Switch Refinement & Script Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BilingualTransformMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.selectedMode == mode,
                            onClick = { onConvert(mode) },
                            enabled = !state.isConverting,
                            modifier = Modifier.testTag("bilingual_mode_${mode.name}"),
                            label = { Text(mode.label) }
                        )
                    }
                }

                if (state.isConverting) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricCyan)
                        Text("Formatting Urdu / English transcript…", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                }

                if (state.convertedOutput.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF10243C),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldSuccess.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = state.convertedOutput,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { clipboard.setText(AnnotatedString(state.convertedOutput)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("bilingual_copy_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = { onSaveToNotes("Bilingual Transcript", state.convertedOutput) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("bilingual_save_note_button")
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Save")
                                }
                                IconButton(
                                    onClick = { onSpeakText(state.convertedOutput) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("bilingual_speak_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Speak transcript", tint = EmeraldSuccess)
                                }
                            }
                        }
                    }
                }

                // History Feed with Detected Language/Code-Switch Badges
                Text(
                    text = "Tagged Transcript History",
                    style = MaterialTheme.typography.labelLarge,
                    color = NeonViolet
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.recentTurns.isEmpty()) {
                        Text(
                            text = "Speak in Urdu, English, or mixed Urdu-English to see tagged transcripts here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB8C0D9)
                        )
                    } else {
                        state.recentTurns.take(12).forEach { turn ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF151335),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = turn.speakerLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (turn.isUser) ElectricCyan else EmeraldSuccess,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = NeonViolet.copy(alpha = 0.25f)
                                        ) {
                                            Text(
                                                text = turn.profile.badgeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = turn.text,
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
