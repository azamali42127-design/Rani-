package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VoiceMessageEntity
import com.example.service.LiveStreamState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * In-call Live Room panel displaying real active session participants (You + Rani AI)
 * and scrollable live chat + active transcription. No placeholder/mock participants.
 */
@Composable
fun LiveRoomPanel(
    streamState: LiveStreamState,
    isMuted: Boolean,
    isStreamingAudio: Boolean,
    micLevel: Float,
    isAssistantSpeaking: Boolean,
    activeAudioEffectsLabel: String,
    activeLiveModel: String,
    liveUserTranscript: String,
    liveAssistantTranscript: String,
    recentMessages: List<VoiceMessageEntity>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val userSpeaking = !isMuted && isStreamingAudio && micLevel > 0.08f
    val userStatus = when {
        isMuted -> "Muted"
        userSpeaking -> "Speaking"
        isStreamingAudio -> "Listening"
        else -> "Standby"
    }
    val assistantStatus = when {
        isAssistantSpeaking -> "Speaking"
        streamState == LiveStreamState.CONNECTED_STREAMING -> "Online"
        streamState == LiveStreamState.RECONNECTING -> "Reconnecting"
        streamState == LiveStreamState.WAITING_FOR_NETWORK -> "Offline"
        streamState == LiveStreamState.CONNECTING -> "Joining"
        else -> "Ready"
    }

    val displayMessages = recentMessages.take(24).reversed()

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MidnightIndigo.copy(alpha = 0.96f),
        modifier = modifier
            .fillMaxSize()
            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
            .testTag("live_room_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Live Room • 2 Active",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("live_room_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close live room panel",
                        tint = ElectricCyan
                    )
                }
            }

            // Real active session participants
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ParticipantTile(
                    name = "You",
                    status = userStatus,
                    subtitle = activeAudioEffectsLabel,
                    isSpeaking = userSpeaking,
                    isMuted = isMuted,
                    isAssistant = false,
                    modifier = Modifier.weight(1f)
                )
                ParticipantTile(
                    name = "Rani AI",
                    status = assistantStatus,
                    subtitle = activeLiveModel.take(18),
                    isSpeaking = isAssistantSpeaking,
                    isMuted = false,
                    isAssistant = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = NeonViolet.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = null,
                    tint = NeonViolet,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Room Chat & Live Transcript",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (displayMessages.isEmpty() && liveUserTranscript.isBlank() && liveAssistantTranscript.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Speak or send a message to start the live room transcript.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(displayMessages, key = { it.id }) { msg ->
                        RoomChatBubble(
                            sender = if (msg.isUser) "You" else "Rani AI",
                            text = msg.text,
                            isUser = msg.isUser,
                            isLiveDraft = false
                        )
                    }
                    if (liveUserTranscript.isNotBlank()) {
                        item(key = "live_user_draft") {
                            RoomChatBubble(
                                sender = "You (live)",
                                text = liveUserTranscript,
                                isUser = true,
                                isLiveDraft = true
                            )
                        }
                    }
                    if (liveAssistantTranscript.isNotBlank()) {
                        item(key = "live_assistant_draft") {
                            RoomChatBubble(
                                sender = "Rani AI (live)",
                                text = liveAssistantTranscript,
                                isUser = false,
                                isLiveDraft = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantTile(
    name: String,
    status: String,
    subtitle: String,
    isSpeaking: Boolean,
    isMuted: Boolean,
    isAssistant: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = when {
        isMuted -> LotusCoral
        isSpeaking -> EmeraldSuccess
        isAssistant -> NeonViolet
        else -> ElectricCyan
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF151034),
        modifier = modifier
            .border(
                width = if (isSpeaking) 1.5.dp else 1.dp,
                color = accent.copy(alpha = if (isSpeaking) 0.9f else 0.35f),
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isMuted -> Icons.Rounded.MicOff
                        isSpeaking -> Icons.Rounded.GraphicEq
                        isAssistant -> Icons.Rounded.AutoAwesome
                        else -> Icons.Rounded.Person
                    },
                    contentDescription = "$name $status",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isMuted && !isAssistant && !isSpeaking) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = EmeraldSuccess.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun RoomChatBubble(
    sender: String,
    text: String,
    isUser: Boolean,
    isLiveDraft: Boolean
) {
    val bg = when {
        isUser && isLiveDraft -> ElectricCyan.copy(alpha = 0.16f)
        isUser -> Color(0xFF143546)
        isLiveDraft -> NeonViolet.copy(alpha = 0.22f)
        else -> Color(0xFF1B1540)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = sender,
            style = MaterialTheme.typography.labelSmall,
            color = if (isUser) ElectricCyan else NeonViolet,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = if (isLiveDraft) 0.92f else 0.88f)
        )
    }
}
