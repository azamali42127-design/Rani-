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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.service.LiveStreamState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * Clean Claude/ChatGPT Voice Mode bottom dock containing ONLY three buttons:
 * 1. Mic (Left)
 * 2. Live Call (Center hero)
 * 3. Recording (Right)
 */
@Composable
fun VoiceModeDock(
    streamState: LiveStreamState,
    isStreamingAudio: Boolean,
    isMuted: Boolean,
    isLiveCallActive: Boolean,
    isRecording: Boolean,
    recordingSeconds: Int,
    onMicClick: () -> Unit,
    onLiveCallClick: () -> Unit,
    onRecordClick: () -> Unit,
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Mic Button
        DockCircleButton(
            icon = if (isMuted || !micListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            label = when {
                !isMuted && micListening -> "Mic On"
                else -> "Mic"
            },
            contentDescription = if (isMuted || !micListening) "Turn microphone on" else "Mute microphone",
            size = 64.dp,
            iconSize = 28.dp,
            containerColor = if (micListening) Color(0xFF10343B) else Color(0xFF1A1829),
            borderColor = if (micListening) EmeraldSuccess.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
            iconTint = if (micListening) EmeraldSuccess else Color(0xFFF3F2F8),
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
                    .size(78.dp)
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
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isLiveCallActive) "End Call" else "Live Call",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isLiveCallActive) LotusCoral else Color(0xFFF3F2F8)
            )
        }

        // 3. Recording Button
        DockCircleButton(
            icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
            label = if (isRecording) recTimer else "Record",
            contentDescription = if (isRecording) "Stop audio recording" else "Start audio recording",
            size = 64.dp,
            iconSize = if (isRecording) 28.dp else 26.dp,
            containerColor = if (isRecording) Color(0xFF42121A) else Color(0xFF1A1829),
            borderColor = if (isRecording) CrimsonAlert else Color.White.copy(alpha = 0.16f),
            iconTint = if (isRecording) Color(0xFFFF6B6B) else CrimsonAlert.copy(alpha = 0.9f),
            pulseScale = if (isRecording) pulse else 1f,
            testTag = "dock_record_button",
            onClick = onRecordClick
        )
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
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = Color(0xFFDAD7E8)
        )
    }
}
