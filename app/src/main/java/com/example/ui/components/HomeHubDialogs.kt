package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.auth.AuthUserProfile
import com.example.data.RaniLanguage
import com.example.data.RaniSettings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * Separate dedicated Box containing all action & feature buttons so the Home Page stays ultra-clean.
 */
@Composable
fun AllActionsBoxDialog(
    isMuted: Boolean,
    onOpenLiveCall: () -> Unit,
    onOpenImageStudio: () -> Unit,
    onOpenGoogleSearch: () -> Unit,
    onOpenDocsCoach: () -> Unit,
    onOpenBilingualStudio: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenMaps: () -> Unit,
    onOpenCall: () -> Unit,
    onOpenAlarm: () -> Unit,
    onOpenDrivingTools: () -> Unit,
    onOpenAgents: () -> Unit,
    onToggleMuteOrStart: () -> Unit,
    onReconnectNow: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MidnightIndigo,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                .testTag("all_actions_box_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Widgets, contentDescription = null, tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "All Actions & Tools Box",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close actions box", tint = Color.White)
                    }
                }

                ActionGroupHeader("AI Studio & Live Multimodal")
                ActionGridRow(
                    ActionItem("Live Call", Icons.Rounded.VideoCall, ElectricCyan, "box_live_call") {
                        onDismiss(); onOpenLiveCall()
                    },
                    ActionItem("Create / Edit", Icons.Rounded.AutoFixHigh, NeonViolet, "open_image_studio_button") {
                        onDismiss(); onOpenImageStudio()
                    },
                    ActionItem("Live Search", Icons.Rounded.Search, EmeraldSuccess, "google_search_button") {
                        onDismiss(); onOpenGoogleSearch()
                    }
                )
                ActionGridRow(
                    ActionItem("Docs Coach", Icons.Rounded.School, NeonViolet, "chip_docs_coach") {
                        onDismiss(); onOpenDocsCoach()
                    },
                    ActionItem("Urdu+EN", Icons.Rounded.Subtitles, ElectricCyan, "open_bilingual_transcript_chip") {
                        onDismiss(); onOpenBilingualStudio()
                    },
                    ActionItem("Camera", Icons.Rounded.CameraAlt, ElectricCyan, "chip_camera") {
                        onDismiss(); onOpenCamera()
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                ActionGroupHeader("Phone, Maps & Engines")
                ActionGridRow(
                    ActionItem("Telemetry", Icons.Rounded.Speed, EmeraldSuccess, "box_driving_telemetry") {
                        onDismiss(); onOpenDrivingTools()
                    },
                    ActionItem("Places", Icons.Rounded.Place, EmeraldSuccess, "chip_places_maps") {
                        onDismiss(); onOpenPlaces()
                    },
                    ActionItem("Maps Route", Icons.Rounded.Map, ElectricCyan, "chip_maps") {
                        onDismiss(); onOpenMaps()
                    }
                )
                ActionGridRow(
                    ActionItem("Phone Call", Icons.Rounded.Call, ElectricCyan, "chip_call") {
                        onDismiss(); onOpenCall()
                    },
                    ActionItem("Alarm", Icons.Rounded.Alarm, NeonViolet, "chip_alarm") {
                        onDismiss(); onOpenAlarm()
                    },
                    ActionItem("10 Engines", Icons.Rounded.AutoAwesome, NeonViolet, "chip_agents") {
                        onDismiss(); onOpenAgents()
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                ActionGroupHeader("Audio Stream")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onToggleMuteOrStart(); onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("chip_stream_mute")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (isMuted) LotusCoral else EmeraldSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isMuted) "Unmute Mic" else "Mute Mic", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onReconnectNow(); onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("chip_reconnect")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reconnect", maxLines = 1)
                    }
                }
            }
        }
    }
}

private data class ActionItem(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun ActionGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = Color(0xFFB8C0D9),
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun ActionGridRow(first: ActionItem, second: ActionItem, third: ActionItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(first, second, third).forEach { item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF151238),
                modifier = Modifier
                    .weight(1f)
                    .height(78.dp)
                    .border(1.dp, item.tint.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = item.onClick)
                    .testTag(item.tag)
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = item.tint,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Unified organized Settings dialog keeping all plugins, switches, account, network,
 * language, wake word, barge-in, and driving settings in one tidy place.
 */
@Composable
fun UnifiedSettingsDialog(
    settings: RaniSettings,
    authUser: AuthUserProfile?,
    isGoogleAuthLoading: Boolean,
    isNetworkConnected: Boolean,
    networkLabel: String,
    bargeInEnabled: Boolean,
    bargeInCount: Int,
    wakeStandbyActive: Boolean,
    pendingQueueSize: Int,
    onSelectLanguage: (RaniLanguage) -> Unit,
    onToggleAutoLanguageSwitch: (Boolean) -> Unit,
    onToggleAlwaysListening: (Boolean) -> Unit,
    onToggleWakeStandby: () -> Unit,
    onToggleBargeIn: (Boolean) -> Unit,
    onOpenLiveTranslatePicker: () -> Unit,
    onOpenNetworkTimeline: () -> Unit,
    onToggleDriveMode: (Boolean) -> Unit,
    onOpenDrivingTools: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onEmailSignInClick: () -> Unit,
    onMobileSignInClick: () -> Unit,
    onAccountClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onUpdateProactivePolicy: (quietStart: Int, quietEnd: Int, maxPerHour: Int) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MidnightIndigo,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, NeonViolet.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                .testTag("unified_settings_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 600.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Settings & Plugins",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close settings", tint = Color.White)
                    }
                }

                // 1. Account & Sign-In
                AccountSignInCard(
                    authUser = authUser,
                    isGoogleLoading = isGoogleAuthLoading,
                    onGoogleSignInClick = onGoogleSignInClick,
                    onEmailClick = { onDismiss(); onEmailSignInClick() },
                    onMobileClick = { onDismiss(); onMobileSignInClick() },
                    onAccountDetailsClick = { onDismiss(); onAccountClick() },
                    onSignOutClick = onSignOutClick
                )

                // 2. Languages & Live Translate Plugin
                SettingsSectionBox(title = "Language & Translation") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RaniLanguage.entries.forEach { option ->
                            FilterChip(
                                selected = settings.language == option,
                                onClick = { onSelectLanguage(option) },
                                modifier = Modifier.testTag("lang_chip_${option.name}"),
                                label = { Text(option.nativeName, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonViolet,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    SettingsToggleRow(
                        label = "Auto Language Switch (UR / EN / HI)",
                        checked = settings.autoLanguageSwitch,
                        tag = "auto_language_switch_chip",
                        onCheckedChange = onToggleAutoLanguageSwitch
                    )
                    OutlinedButton(
                        onClick = { onDismiss(); onOpenLiveTranslatePicker() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("live_translate_chip")
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (settings.liveTranslateEnabled) {
                                "Live Translate ON → ${settings.liveTranslateTarget}"
                            } else {
                                "Live Translate (75+ Languages)"
                            }
                        )
                    }
                }

                // 3. Voice Streaming, Wake Word & Barge-In Plugins
                SettingsSectionBox(title = "Voice Stream & Wake Plugins") {
                    SettingsToggleRow(
                        label = "Always Stream Mic",
                        checked = settings.alwaysListeningEnabled,
                        tag = "always_listen_toggle_chip",
                        onCheckedChange = onToggleAlwaysListening
                    )
                    SettingsToggleRow(
                        label = "Full-Duplex Barge-In ($bargeInCount triggered)",
                        checked = bargeInEnabled,
                        tag = "voice_home_barge_in_chip",
                        onCheckedChange = onToggleBargeIn
                    )
                    OutlinedButton(
                        onClick = onToggleWakeStandby,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("wake_standby_chip")
                    ) {
                        Icon(Icons.Rounded.Hearing, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (wakeStandbyActive) {
                                "Wake Standby ON (Say Hey Rani)"
                            } else {
                                "Enable VAD Wake Standby (No Blink)"
                            }
                        )
                    }
                }

                // 4. Network Auto-Reconnect & Driving Mode
                SettingsSectionBox(title = "Network & Driving Telemetry") {
                    Button(
                        onClick = { onDismiss(); onOpenNetworkTimeline() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF103742),
                            contentColor = if (isNetworkConnected) EmeraldSuccess else LotusCoral
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("network_reconnect_chip")
                    ) {
                        Icon(
                            imageVector = if (isNetworkConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isNetworkConnected) {
                                "$networkLabel • Auto-Reconnect" + if (pendingQueueSize > 0) " ($pendingQueueSize)" else ""
                            } else {
                                "Offline • Auto-Reconnect Monitor"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    SettingsToggleRow(
                        label = "Background Drive Mode",
                        checked = settings.driveModeEnabled,
                        tag = "drive_mode_toggle",
                        onCheckedChange = onToggleDriveMode
                    )
                    OutlinedButton(
                        onClick = { onDismiss(); onOpenDrivingTools() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_open_telemetry_button")
                    ) {
                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Driving Telemetry & Expenses")
                    }
                }

                // 5. Proactive Quiet Hours & Max Messages/Hour
                SettingsSectionBox(title = "Proactive Quiet Hours & Cap") {
                    Text(
                        text = "Quiet Window: ${settings.proactiveQuietStartHour}:00 – ${settings.proactiveQuietEndHour}:00 • Max: ${settings.proactiveMaxPerHour}/hr",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onUpdateProactivePolicy(
                                    (settings.proactiveQuietStartHour + 1) % 24,
                                    settings.proactiveQuietEndHour,
                                    settings.proactiveMaxPerHour
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_quiet_start_btn")
                        ) {
                            Text("Start: ${settings.proactiveQuietStartHour}h", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                onUpdateProactivePolicy(
                                    settings.proactiveQuietStartHour,
                                    (settings.proactiveQuietEndHour + 1) % 24,
                                    settings.proactiveMaxPerHour
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_quiet_end_btn")
                        ) {
                            Text("End: ${settings.proactiveQuietEndHour}h", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val nextMax = if (settings.proactiveMaxPerHour >= 10) 1 else settings.proactiveMaxPerHour + 1
                                onUpdateProactivePolicy(
                                    settings.proactiveQuietStartHour,
                                    settings.proactiveQuietEndHour,
                                    nextMax
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_proactive_cap_btn")
                        ) {
                            Text("${settings.proactiveMaxPerHour}/hr", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionBox(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141133),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
