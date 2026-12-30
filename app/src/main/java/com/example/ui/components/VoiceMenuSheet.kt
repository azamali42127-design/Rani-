package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.RaniTaskRecord
import com.example.data.RaniTaskStatus
import com.example.engine.WorkflowSnapshot
import com.example.service.VoiceRecordingItem
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * Single compact menu sheet opened from the top-right corner icon.
 * Houses Images, Docs, Engines, Tools, Box, Settings, Search, Live Call controls, Recordings, and Text Input.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceMenuSheet(
    isLiveCallActive: Boolean,
    isCameraShareEnabled: Boolean,
    isScreenShareEnabled: Boolean,
    speakerphoneEnabled: Boolean,
    noiseCancellationEnabled: Boolean,
    activeAudioEffectsLabel: String,
    bargeInEnabled: Boolean,
    proactiveVisionEnabled: Boolean,
    recordings: List<VoiceRecordingItem>,
    playingRecordingPath: String?,
    activeWorkflow: WorkflowSnapshot = WorkflowSnapshot(),
    raniTasks: List<RaniTaskRecord> = emptyList(),
    onOpenTaskUrlInApp: (String) -> Unit = {},
    onMarkTaskSeen: (String) -> Unit = {},
    onDeleteTask: (String) -> Unit = {},
    onSendTextPrompt: (String) -> Unit,
    onSearchQuery: (String) -> Unit,
    onOpenVoiceHome: () -> Unit,
    onOpenImages: () -> Unit,
    onOpenDocs: () -> Unit,
    onOpenEngines: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenActionsBox: () -> Unit,
    onOpenBilingual: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFiveNewEngines: () -> Unit = {},
    onOpenCommandCentre: () -> Unit = {},
    onToggleCameraShare: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleSpeakerphone: () -> Unit,
    onToggleNoiseCancellation: () -> Unit,
    onToggleBargeIn: () -> Unit,
    onToggleProactiveVision: () -> Unit,
    onOpenRoomPanel: () -> Unit,
    onReconnectNow: () -> Unit,
    onPlayRecording: (VoiceRecordingItem) -> Unit,
    onShareRecording: (VoiceRecordingItem) -> Unit,
    onDeleteRecording: (VoiceRecordingItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var messageText by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF100E22),
        contentColor = Color.White,
        modifier = Modifier.testTag("top_corner_menu_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Menu",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            // Type message or live search inside the menu (keeps main screen 100% clean)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    placeholder = { Text("Rani ko likh kar bolen…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedContainerColor = Color(0xFF0A0917),
                        unfocusedContainerColor = Color(0xFF0A0917)
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (messageText.isNotBlank()) {
                            onSendTextPrompt(messageText.trim())
                            messageText = ""
                            onDismiss()
                        }
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_message_input")
                )
                Surface(
                    onClick = {
                        if (messageText.isNotBlank()) {
                            onSendTextPrompt(messageText.trim())
                            messageText = ""
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = ElectricCyan,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("menu_message_send")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message",
                        tint = MidnightIndigo,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    placeholder = { Text("Google Live Search…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldSuccess,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedContainerColor = Color(0xFF0A0917),
                        unfocusedContainerColor = Color(0xFF0A0917)
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (searchText.isNotBlank()) {
                            onSearchQuery(searchText.trim())
                            searchText = ""
                            onDismiss()
                        }
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_search_input")
                )
                Surface(
                    onClick = {
                        if (searchText.isNotBlank()) {
                            onSearchQuery(searchText.trim())
                            searchText = ""
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldSuccess,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("menu_search_submit")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search web",
                        tint = MidnightIndigo,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.09f))

            MenuSectionHeader("Screens & Tools")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MenuTile("Voice", Icons.Rounded.Mic, ElectricCyan, "menu_nav_voice", Modifier.weight(1f)) {
                    onDismiss(); onOpenVoiceHome()
                }
                MenuTile("Images", Icons.Rounded.AutoFixHigh, NeonViolet, "menu_nav_images", Modifier.weight(1f)) {
                    onDismiss(); onOpenImages()
                }
                MenuTile("Docs", Icons.Rounded.Description, EmeraldSuccess, "menu_nav_docs", Modifier.weight(1f)) {
                    onDismiss(); onOpenDocs()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MenuTile("Engines", Icons.Rounded.AutoAwesome, ElectricCyan, "menu_nav_engines", Modifier.weight(1f)) {
                    onDismiss(); onOpenEngines()
                }
                MenuTile("Tools", Icons.Rounded.Build, EmeraldSuccess, "menu_nav_tools", Modifier.weight(1f)) {
                    onDismiss(); onOpenTools()
                }
                MenuTile("Camera", Icons.Rounded.CameraAlt, NeonViolet, "menu_nav_camera", Modifier.weight(1f)) {
                    onDismiss(); onOpenCamera()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MenuTile("Box", Icons.Rounded.Widgets, ElectricCyan, "menu_open_box", Modifier.weight(1f)) {
                    onDismiss(); onOpenActionsBox()
                }
                MenuTile("Urdu+EN", Icons.Rounded.Subtitles, EmeraldSuccess, "menu_open_bilingual", Modifier.weight(1f)) {
                    onDismiss(); onOpenBilingual()
                }
                MenuTile("Settings", Icons.Rounded.Settings, LotusCoral, "menu_open_settings", Modifier.weight(1f)) {
                    onDismiss(); onOpenSettings()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MenuTile("Command", Icons.Rounded.Hub, ElectricCyan, "menu_nav_command_centre", Modifier.weight(1f)) {
                    onDismiss(); onOpenCommandCentre()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MenuTile("Security & Rooms (21–25)", Icons.Rounded.Shield, ElectricCyan, "menu_open_five_engines", Modifier.weight(1f)) {
                    onDismiss(); onOpenFiveNewEngines()
                }
            }

            if (isLiveCallActive) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
                MenuSectionHeader("Live Call Controls")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isCameraShareEnabled,
                        onClick = { onToggleCameraShare(); onDismiss() },
                        label = { Text(if (isCameraShareEnabled) "Cam ON" else "Camera") },
                        leadingIcon = {
                            Icon(
                                if (isCameraShareEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF103742), selectedLabelColor = EmeraldSuccess),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isScreenShareEnabled,
                        onClick = { onToggleScreenShare(); onDismiss() },
                        label = { Text(if (isScreenShareEnabled) "Stop Screen" else "Screen") },
                        leadingIcon = {
                            Icon(
                                if (isScreenShareEnabled) Icons.AutoMirrored.Rounded.StopScreenShare else Icons.AutoMirrored.Rounded.ScreenShare,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF103742), selectedLabelColor = ElectricCyan),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = speakerphoneEnabled,
                        onClick = onToggleSpeakerphone,
                        label = { Text(if (speakerphoneEnabled) "Speaker" else "Earpiece") },
                        leadingIcon = {
                            Icon(
                                if (speakerphoneEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = noiseCancellationEnabled,
                        onClick = onToggleNoiseCancellation,
                        label = { Text(if (noiseCancellationEnabled) activeAudioEffectsLabel else "FX OFF", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = bargeInEnabled,
                        onClick = onToggleBargeIn,
                        label = { Text(if (bargeInEnabled) "Barge-In ON" else "Barge-In OFF") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = proactiveVisionEnabled,
                        onClick = onToggleProactiveVision,
                        label = { Text(if (proactiveVisionEnabled) "Vision ON" else "Vision OFF") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { onDismiss(); onOpenRoomPanel() },
                        label = { Text("Room (2)") },
                        leadingIcon = { Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    if (isCameraShareEnabled) {
                        FilterChip(
                            selected = false,
                            onClick = onFlipCamera,
                            label = { Text("Flip Cam") },
                            leadingIcon = { Icon(Icons.Rounded.Cameraswitch, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { onReconnectNow(); onDismiss() },
                        label = { Text("Reconnect") },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
            MenuSectionHeader("Workflow State & Workers")
            WorkflowMonitorSection(snapshot = activeWorkflow)

            HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
            MenuSectionHeader("Tasks • rani_tasks (${raniTasks.size})")

            if (raniTasks.isEmpty()) {
                Text(
                    text = "Abhi koi background task nahi hai. Kaam bolte hi yahan pending/running/done/failed dikhega.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f)
                )
            } else {
                raniTasks.take(10).forEach { task ->
                    val statusColor = when (task.statusEnum) {
                        RaniTaskStatus.DONE -> EmeraldSuccess
                        RaniTaskStatus.FAILED -> LotusCoral
                        RaniTaskStatus.RUNNING -> ElectricCyan
                        RaniTaskStatus.PENDING -> NeonViolet
                    }
                    val statusIcon = when (task.statusEnum) {
                        RaniTaskStatus.DONE -> Icons.Rounded.CheckCircleOutline
                        RaniTaskStatus.FAILED -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.HourglassTop
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF191632),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("menu_task_row_${task.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = task.status,
                                    tint = statusColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${task.status.uppercase()} • ${task.selectedEngine}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!task.seenByUser && (task.statusEnum == RaniTaskStatus.DONE || task.statusEnum == RaniTaskStatus.FAILED)) {
                                    Text(
                                        text = "NEW",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSuccess,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = task.prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detail = when (task.statusEnum) {
                                RaniTaskStatus.FAILED -> "Wajah: ${task.errorMessage.orEmpty().ifBlank { "Unknown error" }}"
                                RaniTaskStatus.DONE -> task.resultSummary.orEmpty().take(160)
                                RaniTaskStatus.RUNNING -> "Server: ${task.serverUsed ?: "background"}"
                                RaniTaskStatus.PENDING -> "Kaam shuru kar diya hai, pending hai."
                            }
                            if (detail.isNotBlank()) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (task.statusEnum == RaniTaskStatus.FAILED) LotusCoral else Color.White.copy(alpha = 0.72f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val url = task.resultUrl
                                if (!url.isNullOrBlank() && url.startsWith("https://")) {
                                    IconButton(onClick = { onOpenTaskUrlInApp(url); onDismiss() }) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInBrowser,
                                            contentDescription = "Open result in screen",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (!task.seenByUser && (task.statusEnum == RaniTaskStatus.DONE || task.statusEnum == RaniTaskStatus.FAILED)) {
                                    IconButton(onClick = { onMarkTaskSeen(task.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircleOutline,
                                            contentDescription = "Mark seen",
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteTask(task.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete task",
                                        tint = LotusCoral.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.09f))
            MenuSectionHeader("Recordings (${recordings.size})")

            if (recordings.isEmpty()) {
                Text(
                    text = "Neeche Record button dabane par yahan audio save hogi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f)
                )
            } else {
                recordings.take(8).forEach { rec ->
                    val isPlaying = playingRecordingPath == rec.path
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF191632),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${rec.sizeKb} KB • WAV",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                            IconButton(onClick = { onPlayRecording(rec) }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Stop playback" else "Play recording",
                                    tint = if (isPlaying) LotusCoral else EmeraldSuccess
                                )
                            }
                            IconButton(onClick = { onShareRecording(rec) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share recording",
                                    tint = ElectricCyan
                                )
                            }
                            IconButton(onClick = { onDeleteRecording(rec) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete recording",
                                    tint = LotusCoral.copy(alpha = 0.85f)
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
private fun MenuSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = ElectricCyan.copy(alpha = 0.9f),
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun MenuTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF191632),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
        modifier = modifier
            .height(74.dp)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}
