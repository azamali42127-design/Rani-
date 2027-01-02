package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ai.AiUiState
import com.example.ai.QuotaCooldownState
import com.example.data.RaniLanguage
import com.example.data.VoiceMessageEntity
import com.example.service.LiveStreamState
import com.example.ui.components.LiveRoomPanel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

private const val TAG = "LiveCallScreen"

@Composable
fun LiveCallScreen(
    language: RaniLanguage,
    callSeconds: Int,
    streamState: LiveStreamState,
    isStreamingAudio: Boolean,
    isSpeaking: Boolean,
    isMuted: Boolean,
    isNetworkConnected: Boolean,
    networkLabel: String,
    reconnectAttempts: Int,
    liveUserTranscript: String,
    liveAssistantTranscript: String,
    isCameraShareEnabled: Boolean,
    isScreenShareEnabled: Boolean,
    cameraLensFacing: Int,
    sharedScreenBitmap: Bitmap?,
    voiceAiState: AiUiState,
    recentMessages: List<VoiceMessageEntity>,
    quotaCooldown: QuotaCooldownState? = null,
    proactiveVisionEnabled: Boolean = true,
    liveTranslateEnabled: Boolean = false,
    liveTranslateSource: String = "Urdu",
    liveTranslateTarget: String = "English",
    activeLiveModel: String = "gemini-4-live",
    liveFallbackNotice: String? = null,
    liveStreamError: String? = null,
    liveCloseDiagnostic: String? = null,
    onOpenErrorReports: () -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
    bargeInEnabled: Boolean = true,
    bargeInCount: Int = 0,
    micLevel: Float = 0f,
    noiseCancellationEnabled: Boolean = true,
    speakerphoneEnabled: Boolean = true,
    activeAudioEffectsLabel: String = "NS • AEC • AGC",
    onToggleBargeIn: (Boolean) -> Unit = {},
    onInterruptSpeech: () -> Unit = {},
    onToggleNoiseCancellation: (Boolean) -> Unit = {},
    onToggleSpeakerphone: (Boolean) -> Unit = {},
    onRegisterCameraFrameProvider: ((() -> Bitmap?)?) -> Unit,
    onToggleMute: () -> Unit,
    onReconnectNow: () -> Unit,
    onToggleCameraShare: (Boolean) -> Unit,
    onFlipCamera: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onToggleProactiveVision: (Boolean) -> Unit = {},
    onInspectObjectNow: () -> Unit = {},
    onCaptureVisualToStudio: () -> Unit = {},
    onAnalyzeVisualNow: () -> Unit,
    onEndCall: () -> Unit,
    onMinimizeCall: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val handleMinimize: () -> Unit = onMinimizeCall ?: onEndCall
    BackHandler(onBack = handleMinimize)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showRoomPanel by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            onToggleCameraShare(true)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    val callTimer = remember(callSeconds) {
        val m = (callSeconds / 60).toString().padStart(2, '0')
        val s = (callSeconds % 60).toString().padStart(2, '0')
        "$m:$s"
    }

    val wavesActive = (!isMuted && isStreamingAudio && streamState == LiveStreamState.CONNECTED_STREAMING) || isSpeaking
    var pulse = 1f
    if (wavesActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "liveCallPulse")
        val animPulse by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        pulse = animPulse
    }

    val latestReply = liveAssistantTranscript.ifBlank {
        recentMessages.firstOrNull { !it.isUser }?.text.orEmpty()
    }

    val statusDotColor = when {
        quotaCooldown != null || streamState == LiveStreamState.QUOTA_EXCEEDED || streamState == LiveStreamState.ERROR -> LotusCoral
        !isNetworkConnected || streamState == LiveStreamState.WAITING_FOR_NETWORK -> LotusCoral
        streamState == LiveStreamState.RECONNECTING || streamState == LiveStreamState.CONNECTING -> NeonViolet
        streamState == LiveStreamState.CONNECTED_STREAMING -> EmeraldSuccess
        else -> ElectricCyan
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MidnightIndigo, Color(0xFF0A071E), MidnightIndigo)
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Live Call Status Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (language) {
                            RaniLanguage.HINDI -> "लाइव कॉल • $callTimer"
                            RaniLanguage.ENGLISH -> "LIVE STREAM • $callTimer"
                            RaniLanguage.URDU -> "لائیو کال • $callTimer"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.sp),
                        color = ElectricCyan
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = handleMinimize,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_call_minimize_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Keep call running and open tools",
                            tint = ElectricCyan
                        )
                    }

                    Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1A143C),
                    modifier = Modifier.border(1.dp, statusDotColor.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                ) {
                    val badgeLabel = when {
                        quotaCooldown != null ->
                            "QUOTA • ${quotaCooldown.remainingSeconds}s (${quotaCooldown.resumeTimeText})"
                        streamState == LiveStreamState.QUOTA_EXCEEDED ->
                            "QUOTA EXCEEDED"
                        streamState == LiveStreamState.ERROR ->
                            "LIVE ERROR"
                        !isNetworkConnected || streamState == LiveStreamState.WAITING_FOR_NETWORK ->
                            "OFFLINE • AUTO-RECONNECT"
                        streamState == LiveStreamState.RECONNECTING ->
                            "RECONNECTING #${reconnectAttempts + 1}"
                        else -> "${language.shortLabel} • $networkLabel LIVE"
                    }
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = isSpeaking || bargeInEnabled,
                    onClick = {
                        if (isSpeaking) {
                            onInterruptSpeech()
                        } else {
                            onToggleBargeIn(!bargeInEnabled)
                        }
                    },
                    modifier = Modifier.testTag("live_call_barge_in_chip"),
                    label = {
                        Text(
                            text = when {
                                isSpeaking -> "Tap to Interrupt"
                                bargeInEnabled -> "Barge-In ON ($bargeInCount)"
                                else -> "Barge-In OFF"
                            },
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (isSpeaking) LotusCoral else Color(0xFF103742),
                        selectedLabelColor = if (isSpeaking) Color.White else ElectricCyan
                    )
                )
                FilterChip(
                    selected = speakerphoneEnabled,
                    onClick = { onToggleSpeakerphone(!speakerphoneEnabled) },
                    modifier = Modifier.testTag("live_call_speaker_chip"),
                    label = {
                        Text(
                            text = if (speakerphoneEnabled) "Speaker" else "Earpiece",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (speakerphoneEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF103742),
                        selectedLabelColor = EmeraldSuccess,
                        selectedLeadingIconColor = EmeraldSuccess
                    )
                )
                FilterChip(
                    selected = noiseCancellationEnabled,
                    onClick = { onToggleNoiseCancellation(!noiseCancellationEnabled) },
                    modifier = Modifier.testTag("live_call_noise_cancel_chip"),
                    label = {
                        Text(
                            text = if (noiseCancellationEnabled) "Audio FX: $activeAudioEffectsLabel" else "Audio FX: OFF",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF103742),
                        selectedLabelColor = ElectricCyan,
                        selectedLeadingIconColor = ElectricCyan
                    )
                )
                FilterChip(
                    selected = showRoomPanel,
                    onClick = { showRoomPanel = !showRoomPanel },
                    modifier = Modifier.testTag("live_call_room_panel_chip"),
                    label = {
                        Text(
                            text = if (showRoomPanel) "Hide Room" else "Room (2)",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonViolet,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = ElectricCyan
                    )
                )
                FilterChip(
                    selected = proactiveVisionEnabled,
                    onClick = { onToggleProactiveVision(!proactiveVisionEnabled) },
                    modifier = Modifier.testTag("live_call_proactive_vision_chip"),
                    label = {
                        Text(
                            if (proactiveVisionEnabled) "Proactive Video: ON" else "Proactive Video: OFF",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF103742),
                        selectedLabelColor = EmeraldSuccess,
                        selectedLeadingIconColor = EmeraldSuccess
                    )
                )
                val isPrimaryLive = activeLiveModel.equals("gemini-4-live", ignoreCase = true)
                val isStableFallback = activeLiveModel.equals("gemini-3.8-live", ignoreCase = true)
                val badgeText = when {
                    isPrimaryLive -> "Gemini 4 Live"
                    isStableFallback -> "Gemini 3.8 Live"
                    else -> "Backup Live (${activeLiveModel.take(14)})"
                }
                FilterChip(
                    selected = true,
                    onClick = {},
                    modifier = Modifier.testTag("live_call_model_badge"),
                    label = {
                        Text(
                            text = badgeText,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (isPrimaryLive) Color(0xFF103742) else Color(0xFF3E2216),
                        selectedLabelColor = if (isPrimaryLive) ElectricCyan else Color(0xFFFFD59E)
                    )
                )
                if (liveTranslateEnabled) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        modifier = Modifier.testTag("live_call_translate_badge"),
                        label = { Text("$liveTranslateSource → $liveTranslateTarget", maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonViolet,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = ElectricCyan
                        )
                    )
                }
            }

            if (!liveFallbackNotice.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF3E2216),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, LotusCoral.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .testTag("live_call_fallback_notice")
                ) {
                    Text(
                        text = liveFallbackNotice,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFDFC2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Live Viewport: Live CameraX Feed OR Shared Screen Preview OR Cyber Avatar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF0D0A24))
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(ElectricCyan.copy(alpha = 0.65f), NeonViolet.copy(alpha = 0.7f))),
                        RoundedCornerShape(28.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isCameraShareEnabled && hasCameraPermission -> {
                        val previewView = remember { PreviewView(context) }

                        DisposableEffect(cameraLensFacing, lifecycleOwner, isCameraShareEnabled) {
                            onRegisterCameraFrameProvider { previewView.bitmap }
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                            val executor = ContextCompat.getMainExecutor(context)
                            val listener = Runnable {
                                try {
                                    val provider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val selector = CameraSelector.Builder()
                                        .requireLensFacing(cameraLensFacing)
                                        .build()
                                    provider.unbindAll()
                                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                                } catch (e: Exception) {
                                    Log.e(TAG, "Live Call CameraX bind failed", e)
                                }
                            }
                            cameraProviderFuture.addListener(listener, executor)
                            onDispose {
                                onRegisterCameraFrameProvider(null)
                                try {
                                    cameraProviderFuture.get().unbindAll()
                                } catch (_: Exception) {
                                }
                            }
                        }

                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = when (language) {
                                        RaniLanguage.HINDI -> "📷 कैमरा 1 FPS लाइव स्ट्रीम"
                                        RaniLanguage.ENGLISH -> "📷 CAMERA STREAMING LIVE"
                                        RaniLanguage.URDU -> "📷 کیمرہ لائیو سٹریم ہو رہا ہے"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldSuccess,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }

                            IconButton(
                                onClick = onFlipCamera,
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                    .testTag("live_call_flip_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Flip Camera",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    isScreenShareEnabled -> {
                        if (sharedScreenBitmap != null) {
                            Image(
                                bitmap = sharedScreenBitmap.asImageBitmap(),
                                contentDescription = "Shared Screen Frame",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ScreenShare,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = when (language) {
                                        RaniLanguage.HINDI -> "स्क्रीन शेयर लाइव स्ट्रीम चालू है"
                                        RaniLanguage.ENGLISH -> "Screen Stream Active"
                                        RaniLanguage.URDU -> "سکرین سٹریم فعال ہے"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ElectricCyan
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.7f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = when (language) {
                                    RaniLanguage.HINDI -> "🖥 स्क्रीन शेयर लाइव — सीधे बात करें या Analyze दबाएँ"
                                    RaniLanguage.ENGLISH -> "🖥 SCREEN STREAMING • Speak naturally or tap Analyze"
                                    RaniLanguage.URDU -> "🖥 سکرین سٹریم لائیو — براہِ راست بولیں یا Analyze دبائیں"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSuccess,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    else -> {
                        Image(
                            painter = painterResource(id = R.drawable.img_rani_cyber_hero),
                            contentDescription = "Rani AI Live Call",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to MidnightIndigo.copy(alpha = 0.25f),
                                        1.0f to MidnightIndigo.copy(alpha = 0.85f)
                                    )
                                )
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(116.dp)
                                    .scale(if (wavesActive) pulse else 1f)
                                    .clip(CircleShape)
                                    .border(3.dp, if (isMuted) LotusCoral else ElectricCyan, CircleShape)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_rani_logo),
                                    contentDescription = "Rani AI Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = when {
                                    quotaCooldown != null -> quotaCooldown.message
                                    streamState == LiveStreamState.QUOTA_EXCEEDED -> when (language) {
                                        RaniLanguage.HINDI -> "API कोटा सीमा पूरी हो गई है। कृपया प्रतीक्षा करें।"
                                        RaniLanguage.ENGLISH -> "API quota reached. Please wait to talk again."
                                        RaniLanguage.URDU -> "API کوٹہ حد پوری ہو گئی ہے۔ براہ کرم انتظار کریں۔"
                                    }
                                    streamState == LiveStreamState.WAITING_FOR_NETWORK || !isNetworkConnected -> when (language) {
                                        RaniLanguage.HINDI -> "नेटवर्क बंद है • ऑटो-रीकनेक्ट प्रतीक्षा में"
                                        RaniLanguage.ENGLISH -> "NETWORK LOST • AUTO-RECONNECT READY"
                                        RaniLanguage.URDU -> "نیٹ ورک منقطع • آٹو ری کنیکٹ تیار ہے"
                                    }
                                    streamState == LiveStreamState.RECONNECTING -> when (language) {
                                        RaniLanguage.HINDI -> "लाइव स्ट्रीम ऑटो-रीकनेक्ट हो रहा है…"
                                        RaniLanguage.ENGLISH -> "AUTO-RECONNECTING LIVE STREAM…"
                                        RaniLanguage.URDU -> "لائیو سٹریم آٹو ری کنیکٹ ہو رہی ہے…"
                                    }
                                    isMuted -> when (language) {
                                        RaniLanguage.HINDI -> "माइक म्यूट है"
                                        RaniLanguage.ENGLISH -> "MICROPHONE MUTED"
                                        RaniLanguage.URDU -> "مائیک میوٹ ہے"
                                    }
                                    isSpeaking -> when (language) {
                                        RaniLanguage.HINDI -> "रानी लाइव बोल रही है (बोलकर रोक सकते हैं)…"
                                        RaniLanguage.ENGLISH -> "RANI SPEAKING LIVE…"
                                        RaniLanguage.URDU -> "رانی لائیو بول رہی ہے…"
                                    }
                                    streamState == LiveStreamState.ERROR -> when (language) {
                                        RaniLanguage.HINDI -> "लाइव कॉल कनेक्ट नहीं हुई — नीचे त्रुटि देखें"
                                        RaniLanguage.ENGLISH -> "LIVE CALL FAILED — SEE ERROR BELOW"
                                        RaniLanguage.URDU -> "لائیو کال کنیکٹ نہیں ہوئی — نیچے ایرر دیکھیں"
                                    }
                                    streamState == LiveStreamState.CONNECTED_STREAMING || isStreamingAudio -> when (language) {
                                        RaniLanguage.HINDI -> "लगातार दो-तरफ़ा ऑडियो चालू है — बोलिए"
                                        RaniLanguage.ENGLISH -> "CONTINUOUS BI-DIRECTIONAL AUDIO LIVE"
                                        RaniLanguage.URDU -> "مسلسل دو طرفہ آڈیو لائیو ہے — بولیں"
                                    }
                                    else -> when (language) {
                                        RaniLanguage.HINDI -> "कनेक्ट हो रहा है…"
                                        RaniLanguage.ENGLISH -> "CONNECTING LIVE STREAM…"
                                        RaniLanguage.URDU -> "کنیکٹ ہو رہا ہے…"
                                    }
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                // Analyze Camera/Screen + Inspect Object + Capture Photo overlay when visual sharing is ON
                if (isCameraShareEnabled || isScreenShareEnabled) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAnalyzeVisualNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonViolet,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("live_call_analyze_visual_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Ask AI", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onInspectObjectNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = MidnightIndigo
                            ),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("live_call_inspect_object_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Inspect", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onCaptureVisualToStudio,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSuccess,
                                contentColor = MidnightIndigo
                            ),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("live_call_capture_photo_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Capture", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (showRoomPanel) {
                    LiveRoomPanel(
                        streamState = streamState,
                        isMuted = isMuted,
                        isStreamingAudio = isStreamingAudio,
                        micLevel = micLevel,
                        isAssistantSpeaking = isSpeaking,
                        activeAudioEffectsLabel = activeAudioEffectsLabel,
                        activeLiveModel = activeLiveModel,
                        liveUserTranscript = liveUserTranscript,
                        liveAssistantTranscript = liveAssistantTranscript,
                        recentMessages = recentMessages,
                        onClose = { showRoomPanel = false },
                        modifier = Modifier.padding(6.dp)
                    )
                }

                if (voiceAiState is AiUiState.Loading ||
                    streamState == LiveStreamState.CONNECTING ||
                    streamState == LiveStreamState.RECONNECTING
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MidnightIndigo.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = ElectricCyan,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (quotaCooldown != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF281124),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, LotusCoral, RoundedCornerShape(18.dp))
                        .testTag("live_call_quota_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Quota retry countdown",
                            tint = LotusCoral,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${quotaCooldown.remainingSeconds}s • ${quotaCooldown.resumeTimeText}",
                                style = MaterialTheme.typography.labelMedium,
                                color = LotusCoral,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = quotaCooldown.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (quotaCooldown == null && (streamState == LiveStreamState.ERROR || !liveStreamError.isNullOrBlank())) {
                val errText = liveStreamError.orEmpty().ifBlank { "Live audio failed to connect." }
                val fullReason = liveCloseDiagnostic?.takeIf { it.isNotBlank() } ?: errText
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF33111C),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, LotusCoral, RoundedCornerShape(18.dp))
                        .testTag("live_call_error_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Live Error ($activeLiveModel)",
                                style = MaterialTheme.typography.labelMedium,
                                color = LotusCoral,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Rani Live Error", fullReason))
                                    onCopyFeedback("Full live error copied")
                                },
                                modifier = Modifier.testTag("live_call_error_copy_btn")
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy live error",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onReconnectNow,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("live_call_error_retry_btn")
                            ) {
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onOpenErrorReports,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F1D2C), contentColor = Color.White),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("live_call_error_details_btn")
                            ) {
                                Text("Details", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Real-time Bi-Directional Transcript Card
            if (liveUserTranscript.isNotBlank() || latestReply.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF120E2C),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (liveUserTranscript.isNotBlank()) {
                            Text(
                                text = "YOU: $liveUserTranscript",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        if (latestReply.isNotBlank()) {
                            Text(
                                text = latestReply,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Bottom 5-Button Continuous Call Controls: Mute, Camera Share, Screen Share, Reconnect, End Call
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF141033),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, NeonViolet.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiveCallControlButton(
                        icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (isMuted) "Unmute" else "Mute",
                        containerColor = if (isMuted) LotusCoral.copy(alpha = 0.85f) else EmeraldSuccess,
                        iconTint = if (isMuted) Color.White else MidnightIndigo,
                        tag = "live_call_mute_button",
                        onClick = onToggleMute
                    )

                    LiveCallControlButton(
                        icon = if (isCameraShareEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        label = "Camera",
                        containerColor = if (isCameraShareEnabled) EmeraldSuccess else Color(0xFF231D4F),
                        iconTint = if (isCameraShareEnabled) MidnightIndigo else Color.White,
                        tag = "live_call_camera_share_button",
                        onClick = {
                            if (isCameraShareEnabled) {
                                onToggleCameraShare(false)
                            } else if (hasCameraPermission) {
                                onToggleCameraShare(true)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )

                    LiveCallControlButton(
                        icon = if (isScreenShareEnabled) Icons.AutoMirrored.Rounded.StopScreenShare else Icons.AutoMirrored.Rounded.ScreenShare,
                        label = "Screen",
                        containerColor = if (isScreenShareEnabled) ElectricCyan else Color(0xFF231D4F),
                        iconTint = if (isScreenShareEnabled) MidnightIndigo else Color.White,
                        tag = "live_call_screen_share_button",
                        onClick = onToggleScreenShare
                    )

                    LiveCallControlButton(
                        icon = Icons.Rounded.Refresh,
                        label = "Reconnect",
                        containerColor = Color(0xFF231D4F),
                        iconTint = ElectricCyan,
                        tag = "live_call_reconnect_button",
                        onClick = onReconnectNow
                    )

                    LiveCallControlButton(
                        icon = Icons.Rounded.CallEnd,
                        label = "End",
                        containerColor = Color(0xFFDC2626),
                        iconTint = Color.White,
                        tag = "live_call_end_button",
                        onClick = onEndCall
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCallControlButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconTint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1
        )
    }
}
