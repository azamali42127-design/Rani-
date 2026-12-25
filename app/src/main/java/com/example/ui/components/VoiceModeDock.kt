package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.LiveStreamState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * Voice Mode bottom dock with 7 clear controls:
 * - Upper compact utility strip: Speaker, Camera, Screen Share, and Send Image/File
 * - Lower primary voice row: Mic, Live Call (hero), and Recording
 */
@Composable
fun VoiceModeDock(
    streamState: LiveStreamState,
    isStreamingAudio: Boolean,
    isMuted: Boolean,
    isLiveCallActive: Boolean,
    isRecording: Boolean,
    recordingSeconds: Int,
    speakerphoneEnabled: Boolean,
    isCameraShareEnabled: Boolean,
    isScreenShareEnabled: Boolean,
    onMicClick: () -> Unit,
    onLiveCallClick: () -> Unit,
    onRecordClick: () -> Unit,
    onSpeakerClick: () -> Unit,
    onCameraClick: () -> Unit,
    onScreenShareClick: () -> Unit,
    onAttachClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val micListening = !isMuted && (isStreamingAudio || streamState == LiveStreamState.CONNECTED_STREAMING)
    val recTimer = remember(recordingSeconds) {
        val m = (recordingSeconds / 60).toString().padStart(2, '0')
        val s = (recordingSeconds % 60).toString().padStart(2, '0')
        "$m:$s"
    }

    val pulse = if (isRecording || isLiveCallActive) {
        val transition = rememberInfiniteTransition(label = "dockPulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
        value
    } else {
        1f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Upper Utility Strip: Speaker, Camera, Screen Share, Send Image/File
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF131126).copy(alpha = 0.96f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockUtilityChip(
                    icon = if (speakerphoneEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.Hearing,
                    label = if (speakerphoneEnabled) "Speaker" else "Earpiece",
                    contentDescription = if (speakerphoneEnabled) "Switch from speaker to earpiece" else "Turn speakerphone on",
                    active = speakerphoneEnabled,
                    activeColor = ElectricCyan,
                    testTag = "dock_speaker_button",
                    onClick = onSpeakerClick,
                    modifier = Modifier.weight(1f)
                )
                DockUtilityChip(
                    icon = if (isCameraShareEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    label = if (isCameraShareEnabled) "Cam ON" else "Camera",
                    contentDescription = if (isCameraShareEnabled) "Turn camera off" else "Turn camera on",
                    active = isCameraShareEnabled,
                    activeColor = EmeraldSuccess,
                    testTag = "dock_camera_button",
                    onClick = onCameraClick,
                    modifier = Modifier.weight(1f)
                )
                DockUtilityChip(
                    icon = if (isScreenShareEnabled) {
                        Icons.AutoMirrored.Rounded.StopScreenShare
                    } else {
                        Icons.AutoMirrored.Rounded.ScreenShare
                    },
                    label = if (isScreenShareEnabled) "Sharing" else "Screen",
                    contentDescription = if (isScreenShareEnabled) "Stop screen share" else "Start screen share",
                    active = isScreenShareEnabled,
                    activeColor = NeonViolet,
                    testTag = "dock_screen_share_button",
                    onClick = onScreenShareClick,
                    modifier = Modifier.weight(1f)
                )
                DockUtilityChip(
                    icon = Icons.Rounded.AttachFile,
                    label = "Send",
                    contentDescription = "Send image, screen snapshot, or file to chat",
                    active = false,
                    activeColor = LotusCoral,
                    testTag = "dock_attach_media_button",
                    onClick = onAttachClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Primary Voice Row: Mic, Live Call, Record
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Mic Button
            val isConnecting = streamState == LiveStreamState.CONNECTING || streamState == LiveStreamState.RECONNECTING
            val isError = streamState == LiveStreamState.ERROR
            val showCrossedMic = isMuted || isError || (!micListening && !isConnecting)
            DockCircleButton(
                icon = if (showCrossedMic) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                label = when {
                    isError -> "Retry Mic"
                    isMuted -> "Unmute"
                    micListening -> "Mic On"
                    isConnecting -> "Connecting"
                    else -> "Mic"
                },
                contentDescription = when {
                    isError -> "Microphone error, tap to retry"
                    isMuted -> "Unmute microphone"
                    micListening -> "Mute microphone"
                    isConnecting -> "Connecting microphone"
                    else -> "Turn microphone on"
                },
                size = 60.dp,
                iconSize = 26.dp,
                containerColor = when {
                    isError -> Color(0xFF42121A)
                    micListening -> Color(0xFF10343B)
                    isConnecting -> Color(0xFF1E1A3D)
                    else -> Color(0xFF1A1829)
                },
                borderColor = when {
                    isError -> CrimsonAlert
                    micListening -> EmeraldSuccess.copy(alpha = 0.85f)
                    isConnecting -> ElectricCyan.copy(alpha = 0.7f)
                    else -> Color.White.copy(alpha = 0.16f)
                },
                iconTint = when {
                    isError -> LotusCoral
                    micListening -> EmeraldSuccess
                    isConnecting -> ElectricCyan
                    else -> Color(0xFFF3F2F8)
                },
                pulseScale = 1f,
                testTag = "dock_mic_button",
                onClick = onMicClick
            )

            // 2. Live Call Button (Center Hero)
            val callBrush = if (isLiveCallActive) {
                Brush.linearGradient(listOf(CrimsonAlert, Color(0xFFB91C1C)))
            } else {
                Brush.linearGradient(listOf(ElectricCyan, NeonViolet))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(if (isLiveCallActive) pulse else 1f)
                        .clip(CircleShape)
                        .background(callBrush)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = Color.White),
                            onClick = onLiveCallClick
                        )
                        .testTag("dock_live_call_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLiveCallActive) Icons.Rounded.CallEnd else Icons.Rounded.GraphicEq,
                        contentDescription = if (isLiveCallActive) "End live call" else "Start live call",
                        tint = if (isLiveCallActive) Color.White else MidnightIndigo,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isLiveCallActive) "End Call" else "Live Call",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isLiveCallActive) LotusCoral else Color(0xFFF3F2F8),
                    maxLines = 1
                )
            }

            // 3. Recording Button
            DockCircleButton(
                icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                label = if (isRecording) recTimer else "Record",
                contentDescription = if (isRecording) "Stop audio recording" else "Start audio recording",
                size = 60.dp,
                iconSize = if (isRecording) 26.dp else 24.dp,
                containerColor = if (isRecording) Color(0xFF42121A) else Color(0xFF1A1829),
                borderColor = if (isRecording) CrimsonAlert else Color.White.copy(alpha = 0.16f),
                iconTint = if (isRecording) Color(0xFFFF6B6B) else CrimsonAlert.copy(alpha = 0.9f),
                pulseScale = if (isRecording) pulse else 1f,
                testTag = "dock_record_button",
                onClick = onRecordClick
            )
        }
    }
}

@Composable
private fun DockUtilityChip(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (active) activeColor.copy(alpha = 0.18f) else Color.Transparent,
        border = if (active) BorderStroke(1.dp, activeColor.copy(alpha = 0.65f)) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .height(52.dp)
            .padding(horizontal = 2.dp)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) activeColor else Color(0xFFDAD7E8),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) activeColor else Color(0xFFCBC8DE),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DockCircleButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    size: Dp,
    iconSize: Dp,
    containerColor: Color,
    borderColor: Color,
    iconTint: Color,
    pulseScale: Float,
    testTag: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(1.5.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .size(size)
                .scale(pulseScale)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFDAD7E8),
            maxLines = 1
        )
    }
}
