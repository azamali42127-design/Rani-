package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ai.AiUiState
import com.example.ai.LiveSearchResult
import com.example.ai.LiveTranslateCatalog
import com.example.ai.QuotaCooldownState
import com.example.ai.RaniGeminiRepository.BilingualTransformMode
import com.example.auth.AuthUserProfile
import com.example.data.RaniLanguage
import com.example.data.RaniSettings
import com.example.data.VoiceMessageEntity
import com.example.engine.BilingualTranscriptionState
import com.example.engine.DrivingTelemetryState
import com.example.network.NetworkReconnectEvent
import com.example.service.LiveStreamState
import com.example.ui.components.AllActionsBoxDialog
import com.example.ui.components.BilingualTranscriptionDialog
import com.example.ui.components.NetworkAndStreamDialog
import com.example.ui.components.UnifiedSettingsDialog
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import java.io.File
import java.util.Locale

@Composable
fun VoiceHomeScreen(
    settings: RaniSettings,
    streamState: LiveStreamState,
    isStreamingAudio: Boolean,
    isSpeaking: Boolean,
    isMuted: Boolean,
    hasMicPermission: Boolean,
    micPermanentlyDenied: Boolean,
    isNetworkConnected: Boolean,
    networkLabel: String,
    reconnectAttempts: Int,
    liveUserTranscript: String,
    liveAssistantTranscript: String,
    micLevel: Float,
    voiceAiState: AiUiState,
    recentMessages: List<VoiceMessageEntity>,
    liveSearchResult: LiveSearchResult?,
    isLiveSearching: Boolean,
    liveSearchError: String?,
    liveStreamError: String? = null,
    quotaCooldown: QuotaCooldownState? = null,
    vadSpeechActive: Boolean = false,
    wakeStandbyActive: Boolean = false,
    onToggleMuteOrStart: () -> Unit,
    onToggleWakeStandby: () -> Unit = {},
    onReconnectNow: () -> Unit,
    onGrantMicPermissionClick: () -> Unit,
    onToggleDriveMode: (Boolean) -> Unit,
    onSelectLanguage: (RaniLanguage) -> Unit,
    onCycleLanguage: () -> Unit,
    onToggleAutoLanguageSwitch: (Boolean) -> Unit,
    onToggleAlwaysListening: (Boolean) -> Unit,
    onToggleLiveTranslate: (Boolean) -> Unit = {},
    onSelectLiveTranslateTarget: (String) -> Unit = {},
    onSendTextPrompt: (String) -> Unit,
    onPerformGoogleSearch: (String) -> Unit,
    onClearGoogleSearch: () -> Unit,
    onSearchPlacesMaps: (String) -> Unit = {},
    onReplayVoice: (String) -> Unit,
    onOpenAgents: () -> Unit,
    onOpenImageStudio: () -> Unit,
    onOpenDocsCoach: () -> Unit = {},
    onEditMessageImage: (String) -> Unit = {},
    onSaveMessageImage: (String) -> Unit = {},
    onShareMessageImage: (String) -> Unit = {},
    onOpenCamera: () -> Unit,
    onOpenMapsQuick: () -> Unit,
    onOpenCallQuick: () -> Unit,
    onOpenAlarmQuick: () -> Unit,
    onStartLiveCall: () -> Unit,
    authUser: AuthUserProfile? = null,
    isGoogleAuthLoading: Boolean = false,
    onGoogleSignInClick: () -> Unit = {},
    onEmailSignInClick: () -> Unit = {},
    onMobileSignInClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSignOutClick: () -> Unit = {},
    bargeInEnabled: Boolean = true,
    bargeInCount: Int = 0,
    sessionResumedCount: Int = 0,
    totalDisconnects: Int = 0,
    totalReconnects: Int = 0,
    networkHandoffCount: Int = 0,
    pendingQueueSize: Int = 0,
    networkEvents: List<NetworkReconnectEvent> = emptyList(),
    drivingState: DrivingTelemetryState = DrivingTelemetryState(),
    bilingualState: BilingualTranscriptionState = BilingualTranscriptionState(),
    onToggleBargeIn: (Boolean) -> Unit = {},
    onInterruptSpeech: () -> Unit = {},
    onConvertBilingualTranscript: (BilingualTransformMode) -> Unit = {},
    onSaveTranscriptNote: (String, String) -> Unit = { _, _ -> },
    onOpenDrivingTools: () -> Unit = {},
    onStopDrivingTrip: () -> Unit = {},
    onUpdateProactivePolicy: (Int, Int, Int) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var typedText by remember { mutableStateOf("") }
    var showSearchPanel by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showActionsBox by remember { mutableStateOf(false) }
    var showUnifiedSettings by remember { mutableStateOf(false) }
    var showLiveTranslateDialog by remember { mutableStateOf(false) }
    var liveTranslateSearch by remember { mutableStateOf("") }
    var showNetworkStreamDialog by remember { mutableStateOf(false) }
    var showBilingualDialog by remember { mutableStateOf(false) }

    val uriHandler = LocalUriHandler.current
    val lang = settings.language

    if (showActionsBox) {
        AllActionsBoxDialog(
            isMuted = isMuted,
            onOpenLiveCall = onStartLiveCall,
            onOpenImageStudio = onOpenImageStudio,
            onOpenGoogleSearch = { showSearchPanel = true },
            onOpenDocsCoach = onOpenDocsCoach,
            onOpenBilingualStudio = { showBilingualDialog = true },
            onOpenCamera = onOpenCamera,
            onOpenPlaces = { onSearchPlacesMaps("near me") },
            onOpenMaps = onOpenMapsQuick,
            onOpenCall = onOpenCallQuick,
            onOpenAlarm = onOpenAlarmQuick,
            onOpenDrivingTools = onOpenDrivingTools,
            onOpenAgents = onOpenAgents,
            onToggleMuteOrStart = onToggleMuteOrStart,
            onReconnectNow = onReconnectNow,
            onDismiss = { showActionsBox = false }
        )
    }

    if (showUnifiedSettings) {
        UnifiedSettingsDialog(
            settings = settings,
            authUser = authUser,
            isGoogleAuthLoading = isGoogleAuthLoading,
            isNetworkConnected = isNetworkConnected,
            networkLabel = networkLabel,
            bargeInEnabled = bargeInEnabled,
            bargeInCount = bargeInCount,
            wakeStandbyActive = wakeStandbyActive,
            pendingQueueSize = pendingQueueSize,
            onSelectLanguage = onSelectLanguage,
            onToggleAutoLanguageSwitch = onToggleAutoLanguageSwitch,
            onToggleAlwaysListening = onToggleAlwaysListening,
            onToggleWakeStandby = onToggleWakeStandby,
            onToggleBargeIn = onToggleBargeIn,
            onOpenLiveTranslatePicker = { showLiveTranslateDialog = true },
            onOpenNetworkTimeline = { showNetworkStreamDialog = true },
            onToggleDriveMode = onToggleDriveMode,
            onOpenDrivingTools = onOpenDrivingTools,
            onGoogleSignInClick = onGoogleSignInClick,
            onEmailSignInClick = onEmailSignInClick,
            onMobileSignInClick = onMobileSignInClick,
            onAccountClick = onAccountClick,
            onSignOutClick = onSignOutClick,
            onUpdateProactivePolicy = onUpdateProactivePolicy,
            onDismiss = { showUnifiedSettings = false }
        )
    }

    if (showNetworkStreamDialog) {
        NetworkAndStreamDialog(
            streamState = streamState,
            isNetworkConnected = isNetworkConnected,
            networkLabel = networkLabel,
            reconnectAttempts = reconnectAttempts,
            sessionResumedCount = sessionResumedCount,
            totalDisconnects = totalDisconnects,
            totalReconnects = totalReconnects,
            networkHandoffCount = networkHandoffCount,
            pendingQueueSize = pendingQueueSize,
            bargeInEnabled = bargeInEnabled,
            bargeInCount = bargeInCount,
            isSpeaking = isSpeaking,
            networkEvents = networkEvents,
            onToggleBargeIn = onToggleBargeIn,
            onInterruptSpeech = onInterruptSpeech,
            onReconnectNow = onReconnectNow,
            onDismiss = { showNetworkStreamDialog = false }
        )
    }

    if (showBilingualDialog) {
        BilingualTranscriptionDialog(
            state = bilingualState,
            onConvert = onConvertBilingualTranscript,
            onSpeakText = onReplayVoice,
            onSaveToNotes = onSaveTranscriptNote,
            onDismiss = { showBilingualDialog = false }
        )
    }

    if (showLiveTranslateDialog) {
        Dialog(onDismissRequest = { showLiveTranslateDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MidnightIndigo,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, ElectricCyan, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Translate (75+ Languages)",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { showLiveTranslateDialog = false },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                    Button(
                        onClick = { onToggleLiveTranslate(!settings.liveTranslateEnabled) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (settings.liveTranslateEnabled) EmeraldSuccess else Color(0xFF1D1344),
                            contentColor = if (settings.liveTranslateEnabled) MidnightIndigo else ElectricCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("live_translate_mode_toggle")
                    ) {
                        Text(
                            text = if (settings.liveTranslateEnabled) {
                                "Live Translate ON → ${settings.liveTranslateTarget}"
                            } else {
                                "Turn ON Live Translate"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = liveTranslateSearch,
                        onValueChange = { liveTranslateSearch = it },
                        placeholder = { Text("Search 75+ languages (Urdu, Arabic, French…)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_translate_search_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiveTranslateCatalog.filter(liveTranslateSearch).forEach { opt ->
                            FilterChip(
                                selected = settings.liveTranslateTarget.equals(opt.name, ignoreCase = true),
                                onClick = {
                                    onSelectLiveTranslateTarget(opt.name)
                                    onToggleLiveTranslate(true)
                                    showLiveTranslateDialog = false
                                },
                                label = { Text("${opt.name} • ${opt.nativeName}") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    val statusText = when {
        quotaCooldown != null -> when (lang) {
            RaniLanguage.HINDI -> "कोटा सीमा • ${quotaCooldown.remainingSeconds}s बाद (${quotaCooldown.resumeTimeText})"
            RaniLanguage.ENGLISH -> "QUOTA PAUSED • ${quotaCooldown.remainingSeconds}s (${quotaCooldown.resumeTimeText})"
            RaniLanguage.URDU -> "کوٹہ حد • ${quotaCooldown.remainingSeconds}s بعد (${quotaCooldown.resumeTimeText})"
        }
        streamState == LiveStreamState.QUOTA_EXCEEDED -> "API QUOTA EXCEEDED • PLEASE WAIT"
        !hasMicPermission -> when (lang) {
            RaniLanguage.HINDI -> "माइक्रोफ़ोन अनुमति दें"
            RaniLanguage.ENGLISH -> "TAP TO ALLOW MICROPHONE"
            RaniLanguage.URDU -> "مائیکروفون کی اجازت دیں"
        }
        streamState == LiveStreamState.ERROR -> when (lang) {
            RaniLanguage.HINDI -> "लाइव ऑडियो त्रुटि • पुनः प्रयास करें"
            RaniLanguage.ENGLISH -> "LIVE AUDIO ERROR • TAP TO RETRY"
            RaniLanguage.URDU -> "لائیو آڈیو ایرر • دوبارہ کوشش کریں"
        }
        streamState == LiveStreamState.WAITING_FOR_NETWORK || !isNetworkConnected ->
            "OFFLINE • AUTO-RECONNECT ARMED ($networkLabel)"
        streamState == LiveStreamState.RECONNECTING ->
            "AUTO-RECONNECTING (#${reconnectAttempts + 1})…"
        streamState == LiveStreamState.CONNECTING ->
            "CONNECTING LIVE AUDIO…"
        streamState == LiveStreamState.MUTED || isMuted -> when (lang) {
            RaniLanguage.HINDI -> "माइक बंद है • टैप करें"
            RaniLanguage.ENGLISH -> "MIC MUTED • TAP TO TALK"
            RaniLanguage.URDU -> "مائیک بند ہے • بولنے کے لیے دبائیں"
        }
        wakeStandbyActive -> "STANDBY • SAY “HEY RANI” / “اے رانی”"
        isSpeaking -> "SPEAKING • BARGE-IN READY"
        streamState == LiveStreamState.CONNECTED_STREAMING || isStreamingAudio -> when {
            vadSpeechActive -> "LISTENING • URDU / ENGLISH"
            else -> when (lang) {
                RaniLanguage.HINDI -> "लाइव माइक चालू • बोलें"
                RaniLanguage.ENGLISH -> "LIVE MIC READY • SPEAK NATURALLY"
                RaniLanguage.URDU -> "لائیو مائیک آن ہے • براہِ راست بولیں"
            }
        }
        voiceAiState is AiUiState.Loading -> "THINKING…"
        else -> when (lang) {
            RaniLanguage.HINDI -> "शुरू करने के लिए दबाएँ"
            RaniLanguage.ENGLISH -> "TAP TO START VOICE"
            RaniLanguage.URDU -> "وائس شروع کرنے کے لیے دبائیں"
        }
    }

    val defaultGreeting = com.example.ai.RaniCorePersona.voiceGreeting(lang)

    val latestReply = recentMessages.firstOrNull { !it.isUser }
    val displayedAssistantText = liveAssistantTranscript.ifBlank { latestReply?.text ?: defaultGreeting }
    val displayedUserText = liveUserTranscript.ifBlank { recentMessages.firstOrNull { it.isUser }?.text.orEmpty() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MidnightIndigo, Color(0xFF0A081E), MidnightIndigo)
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal Clean Top Bar: Logo/Status + [All Actions Box] + [Unified Settings]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_rani_logo),
                        contentDescription = "Rani AI Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, ElectricCyan, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "RANI AI",
                            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.4.sp),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${lang.shortLabel} • $networkLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isNetworkConnected) EmeraldSuccess else LotusCoral,
                            modifier = Modifier.clickable(onClick = onCycleLanguage)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF17133D),
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showActionsBox = true }
                            .testTag("open_actions_box_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = "Open all buttons box",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Box",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF17133D),
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, NeonViolet.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showUnifiedSettings = true }
                            .testTag("open_home_settings_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open all settings and plugins",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clean Static Claude-Style Voice Button (Zero blinking, zero recording background graphic)
            ClaudeStyleVoiceButton(
                streamState = streamState,
                isStreamingAudio = isStreamingAudio,
                isMuted = isMuted,
                isThinking = voiceAiState is AiUiState.Loading ||
                    streamState == LiveStreamState.CONNECTING ||
                    streamState == LiveStreamState.RECONNECTING,
                isSpeaking = isSpeaking,
                onClick = onToggleMuteOrStart
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.7.sp),
                color = when {
                    quotaCooldown != null || streamState == LiveStreamState.QUOTA_EXCEEDED -> LotusCoral
                    !hasMicPermission || !isNetworkConnected -> LotusCoral
                    streamState == LiveStreamState.CONNECTED_STREAMING && !isMuted -> EmeraldSuccess
                    streamState == LiveStreamState.MUTED || isMuted -> LotusCoral
                    isSpeaking -> ElectricCyan
                    else -> NeonViolet
                },
                textAlign = TextAlign.Center
            )

            AnimatedVisibility(visible = isSpeaking) {
                FilterChip(
                    selected = true,
                    onClick = onInterruptSpeech,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("voice_home_interrupt_pill"),
                    label = { Text("Tap to Interrupt (Barge-In)") },
                    leadingIcon = {
                        Icon(Icons.Rounded.PanTool, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LotusCoral,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White
                    )
                )
            }

            if (!hasMicPermission) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onGrantMicPermissionClick,
                    colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = Color.White),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("grant_mic_permission_inline_button")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (micPermanentlyDenied) "Open Mic Settings" else "Allow Microphone")
                }
            }

            AnimatedVisibility(visible = quotaCooldown != null) {
                quotaCooldown?.let { cooldown ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF281124),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .border(1.5.dp, LotusCoral, RoundedCornerShape(18.dp))
                            .testTag("quota_cooldown_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = "Quota retry timer", tint = LotusCoral)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = cooldown.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onReplayVoice(cooldown.message) },
                                modifier = Modifier.testTag("quota_cooldown_speak_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Speak retry time", tint = ElectricCyan)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = drivingState.isTripActive || settings.driveModeEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E1D33),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .border(1.dp, EmeraldSuccess.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        .testTag("voice_home_driving_strip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (drivingState.isTripActive) {
                                    "Driving: ${drivingState.activeTripTitle} • ${String.format(Locale.US, "%.1f km/h", drivingState.currentSpeedKmh)}"
                                } else {
                                    "Drive Mode ON"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldSuccess,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.2f km • Fuel %.2f L • Total %.0f",
                                    drivingState.activeDistanceKm,
                                    drivingState.activeEstimatedFuelLiters,
                                    drivingState.totals.totalExpense
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (drivingState.isTripActive) {
                                FilterChip(selected = true, onClick = onStopDrivingTrip, label = { Text("Stop") })
                            }
                            FilterChip(selected = true, onClick = onOpenDrivingTools, label = { Text("Telemetry") })
                        }
                    }
                }
            }

            // Grounded Google Live Search Panel (Only visible when opened or active)
            AnimatedVisibility(
                visible = showSearchPanel || isLiveSearching || liveSearchResult != null || !liveSearchError.isNullOrBlank()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF0E162B),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .border(1.dp, EmeraldSuccess.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                        .testTag("google_search_panel")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Google Live Search", style = MaterialTheme.typography.labelLarge, color = EmeraldSuccess)
                            IconButton(
                                onClick = {
                                    showSearchPanel = false
                                    onClearGoogleSearch()
                                },
                                modifier = Modifier.testTag("close_google_search_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close Google Search", tint = Color.White)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Weather, news, scores…") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    if (searchQuery.isNotBlank()) onPerformGoogleSearch(searchQuery)
                                }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("google_search_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { if (searchQuery.isNotBlank()) onPerformGoogleSearch(searchQuery) },
                                enabled = !isLiveSearching && searchQuery.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("google_search_submit_button")
                            ) {
                                if (isLiveSearching) {
                                    CircularProgressIndicator(color = MidnightIndigo, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Rounded.Search, contentDescription = "Search Live")
                                }
                            }
                        }
                        if (!liveSearchError.isNullOrBlank()) {
                            Text(liveSearchError, style = MaterialTheme.typography.bodySmall, color = LotusCoral)
                        }
                        if (liveSearchResult != null) {
                            Text(liveSearchResult.answerText, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = true,
                                    onClick = { onSearchPlacesMaps(liveSearchResult.query) },
                                    label = { Text("Maps") },
                                    leadingIcon = { Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                                liveSearchResult.sources.take(3).forEach { src ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { try { uriHandler.openUri(src.uri) } catch (_: Exception) {} },
                                        label = { Text(src.domain.ifBlank { src.title }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if ((voiceAiState is AiUiState.Error || streamState == LiveStreamState.ERROR || !liveStreamError.isNullOrBlank()) && quotaCooldown == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = (voiceAiState as? AiUiState.Error)?.message ?: liveStreamError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Clean Dedicated Chat Box Interface (Conversation + Live Captions + Direct Chat Input)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF110E29),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.2.dp,
                        Brush.linearGradient(listOf(ElectricCyan.copy(alpha = 0.5f), NeonViolet.copy(alpha = 0.55f))),
                        RoundedCornerShape(24.dp)
                    )
                    .testTag("home_clean_chat_box")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Chat Box Header Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Chat",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1B1642),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showBilingualDialog = true }
                                    .testTag("chat_bilingual_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Subtitles, contentDescription = "Transcript studio", tint = EmeraldSuccess, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = bilingualState.liveAssistantProfile.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            if (displayedAssistantText.isNotBlank() && latestReply != null) {
                                IconButton(
                                    onClick = { onReplayVoice(displayedAssistantText) },
                                    modifier = Modifier.testTag("replay_voice_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = "Replay spoken response",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                        }
                    }

                    // User Bubble
                    if (displayedUserText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF19224A),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = ElectricCyan.copy(alpha = 0.2f)) {
                                    Text(
                                        text = bilingualState.liveUserProfile.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = displayedUserText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Assistant Bubble (Written Answer + Copy + Read Aloud)
                    val answerContext = LocalContext.current
                    var answerCopied by remember(displayedAssistantText) { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF161238),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("written_answer_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = displayedAssistantText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val badge = latestReply?.actionBadge
                            if (!badge.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "✓ $badge",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (displayedAssistantText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val cm = answerContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Rani AI Answer", displayedAssistantText))
                                            answerCopied = true
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF1E2A4A),
                                            contentColor = ElectricCyan
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("copy_answer_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy answer", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (answerCopied) "Copied ✓" else "Copy")
                                    }
                                    Button(
                                        onClick = { onReplayVoice(displayedAssistantText) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF19323C),
                                            contentColor = EmeraldSuccess
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("read_aloud_answer_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Read answer aloud", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Read Aloud")
                                    }
                                }
                            }
                        }
                    }

                    // Recent Generated Images inside Chat (only when images exist)
                    val recentImageMessages = remember(recentMessages) {
                        recentMessages.filter { !it.imagePath.isNullOrBlank() && File(it.imagePath).exists() }.take(4)
                    }
                    AnimatedVisibility(visible = recentImageMessages.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentImageMessages.forEachIndexed { idx, msg ->
                                val path = msg.imagePath.orEmpty()
                                val bmp = remember(path) { BitmapFactory.decodeFile(path) }
                                if (bmp != null) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF18143B),
                                        modifier = Modifier
                                            .width(156.dp)
                                            .border(1.dp, ElectricCyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    ) {
                                        Column(modifier = Modifier.padding(6.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(104.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            ) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = msg.text,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                IconButton(
                                                    onClick = { onEditMessageImage(path) },
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .background(MidnightIndigo.copy(alpha = 0.85f), CircleShape)
                                                        .testTag("chat_image_edit_$idx")
                                                ) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit image", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceEvenly
                                            ) {
                                                IconButton(onClick = { onSaveMessageImage(path) }) {
                                                    Icon(Icons.Rounded.Download, contentDescription = "Save image", tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(onClick = { onShareMessageImage(path) }) {
                                                    Icon(Icons.Rounded.Share, contentDescription = "Share image", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Clean Always-Ready Chat Input Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onOpenImageStudio,
                            modifier = Modifier.testTag("chat_create_edit_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Create or edit image",
                                tint = NeonViolet
                            )
                        }
                        OutlinedTextField(
                            value = typedText,
                            onValueChange = { typedText = it },
                            placeholder = {
                                Text(
                                    when (lang) {
                                        RaniLanguage.HINDI -> "यहाँ लिखें…"
                                        RaniLanguage.ENGLISH -> "Message Rani AI…"
                                        RaniLanguage.URDU -> "یہاں لکھیں…"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                focusedContainerColor = Color(0xFF0C0A20),
                                unfocusedContainerColor = Color(0xFF0C0A20)
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (typedText.isNotBlank()) {
                                        onSendTextPrompt(typedText)
                                        typedText = ""
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_fallback_text_input")
                        )
                        IconButton(
                            onClick = {
                                if (typedText.isNotBlank()) {
                                    onSendTextPrompt(typedText)
                                    typedText = ""
                                }
                            },
                            modifier = Modifier
                                .background(
                                    if (typedText.isNotBlank()) ElectricCyan else Color(0xFF1D1942),
                                    CircleShape
                                )
                                .testTag("send_text_prompt_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (typedText.isNotBlank()) MidnightIndigo else ElectricCyan
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ClaudeStyleVoiceButton(
    streamState: LiveStreamState,
    isStreamingAudio: Boolean,
    isMuted: Boolean,
    isThinking: Boolean,
    isSpeaking: Boolean,
    onClick: () -> Unit
) {
    val activeLiveStream = !isMuted && isStreamingAudio && streamState == LiveStreamState.CONNECTED_STREAMING
    val borderColor = when {
        isMuted -> LotusCoral.copy(alpha = 0.7f)
        activeLiveStream -> Color(0xFFD97757)
        isSpeaking -> Color(0xFFD97757)
        else -> Color(0xFF4A4856)
    }
    val containerColor = when {
        isMuted -> Color(0xFF281722)
        activeLiveStream -> Color(0xFF2A211F)
        else -> Color(0xFF1E1D26)
    }
    val iconColor = when {
        isMuted -> LotusCoral
        activeLiveStream || isSpeaking -> Color(0xFFE58C6F)
        else -> Color(0xFFE6E4EC)
    }
    val buttonLabel = when {
        isThinking -> "Working…"
        isMuted -> "Mic Off"
        isSpeaking -> "Speaking"
        activeLiveStream -> "Listening"
        else -> "Voice"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(32.dp),
            color = containerColor,
            border = BorderStroke(1.2.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .height(64.dp)
                .widthIn(min = 188.dp)
                .testTag("big_microphone_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isThinking) {
                    CircularProgressIndicator(
                        color = iconColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = when {
                            isMuted -> Icons.Rounded.MicOff
                            activeLiveStream -> Icons.Rounded.GraphicEq
                            else -> Icons.Rounded.Mic
                        },
                        contentDescription = if (isMuted) "Unmute microphone" else "Toggle microphone",
                        tint = iconColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFF3F2F7)
                )
            }
        }
    }
}
