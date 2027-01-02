package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.ai.AiUiState
import com.example.ai.InlineGeneratedImageOverlay
import com.example.ai.LiveSearchResult
import com.example.ai.QuotaCooldownState
import com.example.ai.RaniCorePersona
import com.example.data.RaniLanguage
import com.example.data.RaniTaskRecord
import com.example.data.RaniTaskStatus
import com.example.data.VoiceMessageEntity
import com.example.engine.WorkflowSnapshot
import com.example.engine.DesignAgentCard
import com.example.engine.DesignTeamState
import com.example.engine.WorkflowStage
import com.example.service.LiveStreamState
import com.example.ui.components.AssistantFormattedMessage
import com.example.ui.components.DedicatedChatView
import com.example.ui.components.DesignTeamOutputPanel
import com.example.ui.components.ErrorProblemReport
import com.example.ui.components.InScreenWebAndVideoViewer
import com.example.ui.components.WorkflowProgressPill
import com.example.ui.components.extractSafeUrlsFromText
import com.example.ui.components.isDirectVideoUrl
import com.example.ui.components.shortDomainLabel
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

private const val VOICE_STAGE_TAG = "RaniVoiceStageScreen"

private enum class StageFocus {
    IN_APP_WEB,
    IMAGE_RESULT,
    DESIGN_RESULT,
    DEDICATED_CHAT,
    LIVE_VIDEO_FEED,
    SEARCH_RESULT,
    UNSEEN_TASK_RESULT,
    CONVERSATION
}

/**
 * Clean, spacious Claude/ChatGPT Voice Mode interface:
 * - Top bar: tiny status dot/label + ONE small Menu icon in the corner.
 * - Center stage: ONE big focal element at a time, huge driving-readable text.
 * - Full-width result boxes with small Copy & Read Aloud tucked INSIDE the top-right corner.
 * - Images, videos, and links open directly inside this screen.
 */
@Composable
fun RaniVoiceStageScreen(
    language: RaniLanguage,
    streamState: LiveStreamState,
    isStreamingAudio: Boolean,
    isSpeaking: Boolean,
    isMuted: Boolean,
    isLiveCallActive: Boolean,
    liveCallSeconds: Int,
    isRecording: Boolean,
    recordingSeconds: Int,
    hasMicPermission: Boolean,
    micPermanentlyDenied: Boolean,
    isNetworkConnected: Boolean,
    liveUserTranscript: String,
    liveAssistantTranscript: String,
    micLevel: Float,
    voiceAiState: AiUiState,
    recentMessages: List<VoiceMessageEntity>,
    liveSearchResult: LiveSearchResult?,
    isLiveSearching: Boolean,
    liveSearchError: String?,
    quotaCooldown: QuotaCooldownState?,
    vadSpeechActive: Boolean,
    liveStreamError: String? = null,
    liveCloseDiagnostic: String? = null,
    activeLiveModel: String = "gemini-3.1-flash-live-preview",
    liveDiagnostics: com.example.network.LiveModelDiagnostics? = null,
    onRetryLiveCall: () -> Unit = {},
    inlineImageOverlay: InlineGeneratedImageOverlay?,
    activeInAppUrl: String?,
    isCameraShareEnabled: Boolean,
    isScreenShareEnabled: Boolean,
    cameraLensFacing: Int,
    sharedScreenBitmap: Bitmap?,
    unseenTopTask: RaniTaskRecord? = null,
    designTeamState: DesignTeamState = DesignTeamState(),
    activeWorkflow: WorkflowSnapshot = WorkflowSnapshot(),
    showWorkflowBanner: Boolean = true,
    errorReports: List<ErrorProblemReport> = emptyList(),
    onOpenErrorReports: () -> Unit = {},
    onSendChatMessage: (String) -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
    onDismissWorkflowBanner: () -> Unit = {},
    onCopyDesignCard: (DesignAgentCard) -> Unit = {},
    onCopyAllDesigns: () -> Unit = {},
    onDismissDesigns: () -> Unit = {},
    onMarkTaskSeen: (String) -> Unit = {},
    onOpenMenu: () -> Unit,
    onOpenCommandCentre: () -> Unit = {},
    onGrantMicPermission: () -> Unit,
    onReplayVoice: (String) -> Unit,
    onOpenUrlInApp: (String) -> Unit,
    onCloseUrlInApp: () -> Unit,
    onClearSearch: () -> Unit,
    onCopyImage: () -> Unit,
    onSaveImage: () -> Unit,
    onShareImage: () -> Unit,
    onEditImage: () -> Unit,
    onDismissImage: () -> Unit,
    onRegisterCameraFrameProvider: ((() -> Bitmap?)?) -> Unit,
    onFlipCamera: () -> Unit,
    onAnalyzeVisualNow: () -> Unit,
    onInspectObjectNow: () -> Unit,
    onSendFrameToChat: () -> Unit = {},
    onInterruptSpeech: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasCameraPermission = remember(isCameraShareEnabled) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    var showDedicatedChat by remember { mutableStateOf(false) }
    BackHandler(enabled = showDedicatedChat) {
        showDedicatedChat = false
    }

    // Decide ONE big focal item to show in the center stage
    val focus = when {
        !activeInAppUrl.isNullOrBlank() -> StageFocus.IN_APP_WEB
        inlineImageOverlay != null -> StageFocus.IMAGE_RESULT
        designTeamState.cards.isNotEmpty() -> StageFocus.DESIGN_RESULT
        showDedicatedChat -> StageFocus.DEDICATED_CHAT
        (isCameraShareEnabled && hasCameraPermission) || isScreenShareEnabled -> StageFocus.LIVE_VIDEO_FEED
        isLiveSearching || liveSearchResult != null || !liveSearchError.isNullOrBlank() -> StageFocus.SEARCH_RESULT
        unseenTopTask != null -> StageFocus.UNSEEN_TASK_RESULT
        else -> StageFocus.CONVERSATION
    }

    val latestReply = remember(recentMessages) { recentMessages.firstOrNull { !it.isUser }?.text.orEmpty() }
    val latestUser = remember(recentMessages) { recentMessages.firstOrNull { it.isUser }?.text.orEmpty() }
    val assistantText = liveAssistantTranscript.ifBlank { latestReply.ifBlank { RaniCorePersona.voiceGreeting(language) } }
    val userCaption = liveUserTranscript.ifBlank { latestUser }

    val callTimer = remember(liveCallSeconds) {
        val m = (liveCallSeconds / 60).toString().padStart(2, '0')
        val s = (liveCallSeconds % 60).toString().padStart(2, '0')
        "$m:$s"
    }
    val recTimer = remember(recordingSeconds) {
        val m = (recordingSeconds / 60).toString().padStart(2, '0')
        val s = (recordingSeconds % 60).toString().padStart(2, '0')
        "$m:$s"
    }

    val statusDotColor = when {
        isRecording -> CrimsonAlert
        streamState == LiveStreamState.ERROR || streamState == LiveStreamState.QUOTA_EXCEEDED -> CrimsonAlert
        quotaCooldown != null || !isNetworkConnected -> LotusCoral
        streamState == LiveStreamState.CONNECTING || streamState == LiveStreamState.RECONNECTING -> ElectricCyan
        !isMuted && (isStreamingAudio || streamState == LiveStreamState.CONNECTED_STREAMING) -> EmeraldSuccess
        isLiveCallActive -> ElectricCyan
        isSpeaking -> ElectricCyan
        else -> NeonViolet
    }

    val statusLabel = when {
        isRecording && isLiveCallActive -> "Live $callTimer • Rec $recTimer"
        isRecording -> "Recording • $recTimer"
        quotaCooldown != null -> "Quota • ${quotaCooldown.remainingSeconds}s"
        streamState == LiveStreamState.QUOTA_EXCEEDED -> "Quota Exceeded"
        !isNetworkConnected -> "Offline • Reconnecting"
        !hasMicPermission -> "Allow Mic"
        streamState == LiveStreamState.ERROR -> "Live Error • Tap Retry"
        streamState == LiveStreamState.CONNECTING -> "Connecting Live…"
        streamState == LiveStreamState.RECONNECTING -> "Reconnecting Live…"
        isLiveCallActive && isMuted -> "Live $callTimer • Muted"
        isLiveCallActive && isStreamingAudio -> "Live Call • $callTimer"
        isLiveCallActive -> "Live Call • $callTimer"
        isSpeaking -> "Rani bol rahi hai"
        voiceAiState is AiUiState.Loading -> "Soch rahi hai…"
        !isMuted && vadSpeechActive -> "Sun rahi hai…"
        !isMuted && isStreamingAudio -> "Listening"
        else -> "Rani"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF060510), Color(0xFF0D0B1D), Color(0xFF060510))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Ultra-minimal Top Bar: Status indicator (left) + ONE small Menu icon (right corner)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFEAE8F6),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ElectricCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("home_version_badge")
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenCommandCentre,
                        modifier = Modifier.testTag("top_command_centre_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hub,
                            contentDescription = "Open Command Centre",
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenErrorReports,
                        modifier = Modifier.testTag("top_error_reports_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ReportProblem,
                                contentDescription = if (errorReports.isEmpty()) "Error reports" else "${errorReports.size} real-time errors",
                                tint = if (errorReports.isEmpty()) Color.White.copy(alpha = 0.6f) else LotusCoral,
                                modifier = Modifier.size(22.dp)
                            )
                            if (errorReports.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = CrimsonAlert,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (errorReports.size > 9) "9+" else "${errorReports.size}",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { showDedicatedChat = !showDedicatedChat },
                        modifier = Modifier.testTag("top_dedicated_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = if (showDedicatedChat) "Close chat" else "Open dedicated chat",
                            tint = if (showDedicatedChat) ElectricCyan else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier.testTag("top_corner_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Open menu",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            if (!hasMicPermission) {
                Button(
                    onClick = onGrantMicPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_mic_permission_inline_button")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (micPermanentlyDenied) "Open Mic Settings" else "Allow Microphone")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (showWorkflowBanner && activeWorkflow.currentStage != WorkflowStage.IDLE) {
                WorkflowProgressPill(
                    snapshot = activeWorkflow,
                    visible = activeWorkflow.isActive ||
                        activeWorkflow.currentStage == WorkflowStage.FAILED ||
                        activeWorkflow.currentStage == WorkflowStage.COMPLETED,
                    onInspectDetails = onOpenMenu,
                    onDismiss = onDismissWorkflowBanner,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Visible Live Voice Error Card (shows exact failure immediately instead of spinning forever)
            if (quotaCooldown == null && (streamState == LiveStreamState.ERROR || !liveStreamError.isNullOrBlank()) && hasMicPermission) {
                val errText = liveStreamError.orEmpty().ifBlank { "Live audio connection failed." }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF33111C),
                    border = BorderStroke(1.dp, LotusCoral.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_voice_error_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ReportProblem,
                                    contentDescription = "Live call error",
                                    tint = LotusCoral,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Live Audio Error ($activeLiveModel)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = LotusCoral,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    val fullText = buildString {
                                        liveDiagnostics?.let { appendLine(it.formatForClipboard()) }
                                        append(liveCloseDiagnostic?.takeIf { it.isNotBlank() } ?: errText)
                                    }.trim()
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Rani Live Error", fullText))
                                    onCopyFeedback("Full live error copied")
                                },
                                modifier = Modifier.testTag("live_voice_error_copy_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy live error",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (liveDiagnostics != null) {
                            Text(
                                text = "Primary: ${liveDiagnostics.primaryModel} • Backup: ${liveDiagnostics.backupModel}" +
                                    (liveDiagnostics.lastCloseCode?.let { " • Close $it" }.orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SelectionContainer {
                            Text(
                                text = errText,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFE4EC),
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRetryLiveCall,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MidnightIndigo
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("live_voice_error_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Live", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onOpenErrorReports,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4F1D2C),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("live_voice_error_details_button")
                            ) {
                                Text("Details")
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // ONE BIG CENTER STAGE (edge-to-edge full width)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when (focus) {
                    StageFocus.IN_APP_WEB -> {
                        InScreenWebAndVideoViewer(
                            url = activeInAppUrl.orEmpty(),
                            onClose = onCloseUrlInApp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    StageFocus.IMAGE_RESULT -> {
                        inlineImageOverlay?.let { overlay ->
                            FullWidthImageResult(
                                overlay = overlay,
                                onCopy = onCopyImage,
                                onSave = onSaveImage,
                                onShare = onShareImage,
                                onEdit = onEditImage,
                                onDismiss = onDismissImage,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    StageFocus.DESIGN_RESULT -> {
                        DesignTeamOutputPanel(
                            state = designTeamState,
                            onCopyCard = onCopyDesignCard,
                            onCopyAll = onCopyAllDesigns,
                            onDismiss = onDismissDesigns,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    StageFocus.DEDICATED_CHAT -> {
                        DedicatedChatView(
                            messages = recentMessages,
                            errorReports = errorReports,
                            isThinking = voiceAiState is AiUiState.Loading,
                            onSendMessage = onSendChatMessage,
                            onOpenErrorReports = onOpenErrorReports,
                            onReplayVoice = onReplayVoice,
                            onCopyFeedback = onCopyFeedback,
                            onClose = { showDedicatedChat = false },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    StageFocus.LIVE_VIDEO_FEED -> {
                        FullWidthLiveVideoFeed(
                            isCameraShareEnabled = isCameraShareEnabled && hasCameraPermission,
                            cameraLensFacing = cameraLensFacing,
                            sharedScreenBitmap = sharedScreenBitmap,
                            lifecycleOwner = lifecycleOwner,
                            onRegisterCameraFrameProvider = onRegisterCameraFrameProvider,
                            onFlipCamera = onFlipCamera,
                            onAnalyzeVisualNow = onAnalyzeVisualNow,
                            onInspectObjectNow = onInspectObjectNow,
                            onSendFrameToChat = onSendFrameToChat,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    StageFocus.SEARCH_RESULT -> {
                        FullWidthSearchResult(
                            result = liveSearchResult,
                            isLoading = isLiveSearching,
                            errorMessage = liveSearchError,
                            onReplayVoice = onReplayVoice,
                            onOpenUrlInApp = onOpenUrlInApp,
                            onClose = onClearSearch,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    StageFocus.UNSEEN_TASK_RESULT -> {
                        unseenTopTask?.let { task ->
                            FullWidthTaskResult(
                                task = task,
                                onReplayVoice = onReplayVoice,
                                onOpenUrlInApp = onOpenUrlInApp,
                                onMarkSeen = { onMarkTaskSeen(task.id) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    StageFocus.CONVERSATION -> {
                        val isErrorState = streamState == LiveStreamState.ERROR || streamState == LiveStreamState.QUOTA_EXCEEDED
                        ConversationVoiceStage(
                            assistantText = assistantText,
                            userCaption = userCaption,
                            recentMessages = recentMessages,
                            micLevel = micLevel,
                            isSpeaking = isSpeaking,
                            isListening = !isMuted && !isErrorState && (isStreamingAudio || streamState == LiveStreamState.CONNECTED_STREAMING),
                            isThinking = !isErrorState && (
                                voiceAiState is AiUiState.Loading ||
                                    streamState == LiveStreamState.CONNECTING ||
                                    streamState == LiveStreamState.RECONNECTING
                                ),
                            errorMessage = (voiceAiState as? AiUiState.Error)?.message
                                ?: if (streamState == LiveStreamState.ERROR) liveStreamError else null,
                            onReplayVoice = onReplayVoice,
                            onInterruptSpeech = onInterruptSpeech,
                            onOpenUrlInApp = onOpenUrlInApp,
                            onCopyFeedback = onCopyFeedback,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationVoiceStage(
    assistantText: String,
    userCaption: String,
    recentMessages: List<VoiceMessageEntity>,
    micLevel: Float,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    errorMessage: String?,
    onReplayVoice: (String) -> Unit,
    onInterruptSpeech: () -> Unit,
    onOpenUrlInApp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copied by remember(assistantText) { mutableStateOf(false) }
    val links = remember(assistantText) { extractSafeUrlsFromText(assistantText) }
    // Show the latest sent image/screen directly inside the chat box
    val latestInlineImageMessage = remember(recentMessages) {
        recentMessages.firstOrNull { !it.imagePath.isNullOrBlank() }
    }
    val latestInlineBitmap = remember(latestInlineImageMessage?.imagePath) {
        val path = latestInlineImageMessage?.imagePath
        if (path.isNullOrBlank()) null
        else runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }

    val transition = rememberInfiniteTransition(label = "voiceOrb")
    val breath by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isSpeaking) 900 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBreath"
    )
    val orbScale = when {
        isSpeaking -> breath
        isListening -> (1f + (micLevel.coerceIn(0f, 1f) * 0.24f)).coerceAtMost(1.22f)
        else -> 1f
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Calm Claude/ChatGPT-style breathing orb (compact when inline image is inside chat)
        val orbSize = if (latestInlineBitmap != null) 78.dp else 118.dp
        Box(
            modifier = Modifier
                .size(orbSize)
                .scale(orbScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = when {
                            isSpeaking -> listOf(Color(0xFFFFFFFF), ElectricCyan, NeonViolet.copy(alpha = 0.55f))
                            isListening -> listOf(Color(0xFFC8FFF4), EmeraldSuccess, ElectricCyan.copy(alpha = 0.5f))
                            isThinking -> listOf(Color(0xFFF3E8FF), NeonViolet, Color(0xFF281956))
                            else -> listOf(ElectricCyan.copy(alpha = 0.7f), Color(0xFF2E2261), Color(0xFF120F28))
                        }
                    )
                )
                .clickable(enabled = isSpeaking) { onInterruptSpeech() }
                .testTag("voice_mode_orb"),
            contentAlignment = Alignment.Center
        ) {
            if (isThinking) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        if (userCaption.isNotBlank()) {
            Text(
                text = userCaption,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = 26.sp
                ),
                color = ElectricCyan.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Full-width result box with Copy and Read Aloud tucked INSIDE the top-right corner
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF121024),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("written_answer_card")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 50.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (latestInlineBitmap != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0A0818))
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Image(
                                bitmap = latestInlineBitmap.asImageBitmap(),
                                contentDescription = latestInlineImageMessage?.text ?: "Sent image in chat",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 140.dp, max = 230.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .testTag("chat_inline_sent_image")
                            )
                            latestInlineImageMessage?.actionBadge?.takeIf { it.isNotBlank() }?.let { badge ->
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }

                    AssistantFormattedMessage(
                        text = errorMessage ?: assistantText,
                        isError = errorMessage != null,
                        textFontSize = if (latestInlineBitmap != null) 18.sp else 20.sp,
                        textLineHeight = if (latestInlineBitmap != null) 27.sp else 30.sp,
                        onCopyCodeFeedback = onCopyFeedback
                    )

                    AnimatedVisibility(visible = links.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            links.forEach { url ->
                                InAppLinkChip(url = url, onClick = { onOpenUrlInApp(url) })
                            }
                        }
                    }
                }

                // Small Copy & Read Aloud icons INSIDE the top-right corner of the result box
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Rani AI", assistantText))
                            copied = true
                        },
                        modifier = Modifier.testTag("copy_answer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy result",
                            tint = if (copied) EmeraldSuccess else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onReplayVoice(assistantText) },
                        modifier = Modifier.testTag("read_aloud_answer_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read aloud",
                            tint = ElectricCyan.copy(alpha = 0.85f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullWidthImageResult(
    overlay: InlineGeneratedImageOverlay,
    onCopy: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF100E22),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("inline_image_overlay_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact inner top header with small corner actions inside the result
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = when {
                            overlay.errorMessage != null -> "Image Fail Ho Gayi"
                            overlay.isLoading -> "Free image ban rahi hai…"
                            else -> overlay.providerLabel ?: overlay.statusText
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (overlay.errorMessage != null) LotusCoral else ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (overlay.bitmap != null) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.testTag("inline_image_copy_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy image", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onSave,
                            modifier = Modifier.testTag("inline_image_save_button")
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = "Save image", tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("inline_image_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share image", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("inline_image_studio_button")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Edit image", tint = NeonViolet, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("inline_image_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close image", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            when {
                overlay.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0A0917)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Pollinations → AI Horde",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Live call aur mic chalu hai",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmeraldSuccess
                            )
                        }
                    }
                }
                overlay.bitmap != null -> {
                    Image(
                        bitmap = overlay.bitmap.asImageBitmap(),
                        contentDescription = overlay.englishPrompt ?: overlay.prompt.ifBlank { "Generated Image" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF070610))
                    )
                    // Clear Copy & Save row directly under the image inside the same result frame
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCopy,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onSave,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(LotusCoral.copy(alpha = 0.14f))
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp)
                    ) {
                        Text(
                            text = overlay.errorMessage ?: "Image ban nahi saki.",
                            style = MaterialTheme.typography.titleMedium.copy(lineHeight = 28.sp),
                            color = LotusCoral
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullWidthSearchResult(
    result: LiveSearchResult?,
    isLoading: Boolean,
    errorMessage: String?,
    onReplayVoice: (String) -> Unit,
    onOpenUrlInApp: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copied by remember(result?.answerText) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF100E22),
        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("google_search_panel")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 52.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = EmeraldSuccess)
                        }
                    }
                    !errorMessage.isNullOrBlank() -> {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 30.sp),
                            color = LotusCoral
                        )
                    }
                    result != null -> {
                        Text(
                            text = result.answerText,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color(0xFFF6F5FC)
                        )
                        if (result.sources.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                result.sources.take(5).forEach { src ->
                                    InAppLinkChip(
                                        url = src.uri,
                                        customLabel = src.domain.ifBlank { src.title },
                                        onClick = { onOpenUrlInApp(src.uri) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (result != null) {
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Rani Search", result.answerText))
                        copied = true
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy result", tint = if (copied) EmeraldSuccess else Color.White.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onReplayVoice(result.answerText) }) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Read aloud", tint = ElectricCyan, modifier = Modifier.size(19.dp))
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("close_google_search_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close search result", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun FullWidthLiveVideoFeed(
    isCameraShareEnabled: Boolean,
    cameraLensFacing: Int,
    sharedScreenBitmap: Bitmap?,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onRegisterCameraFrameProvider: ((() -> Bitmap?)?) -> Unit,
    onFlipCamera: () -> Unit,
    onAnalyzeVisualNow: () -> Unit,
    onInspectObjectNow: () -> Unit,
    onSendFrameToChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black)
    ) {
        if (isCameraShareEnabled) {
            val previewView = remember { PreviewView(context) }
            DisposableEffect(cameraLensFacing, lifecycleOwner) {
                onRegisterCameraFrameProvider { previewView.bitmap }
                val future = ProcessCameraProvider.getInstance(context)
                val exec = ContextCompat.getMainExecutor(context)
                future.addListener({
                    try {
                        val provider = future.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val selector = CameraSelector.Builder().requireLensFacing(cameraLensFacing).build()
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    } catch (e: Exception) {
                        Log.e(VOICE_STAGE_TAG, "CameraX bind failed", e)
                    }
                }, exec)
                onDispose {
                    onRegisterCameraFrameProvider(null)
                    try {
                        future.get().unbindAll()
                    } catch (_: Exception) {
                    }
                }
            }
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            IconButton(
                onClick = onFlipCamera,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(Icons.Rounded.Cameraswitch, contentDescription = "Flip camera", tint = Color.White)
            }
        } else if (sharedScreenBitmap != null) {
            Image(
                bitmap = sharedScreenBitmap.asImageBitmap(),
                contentDescription = "Shared Screen",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = "Screen share live hai…",
                style = MaterialTheme.typography.titleLarge,
                color = ElectricCyan,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSendFrameToChat,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier.height(48.dp).testTag("live_feed_send_to_chat_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Chat", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onAnalyzeVisualNow,
                colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ask AI")
            }
            Button(
                onClick = onInspectObjectNow,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Inspect")
            }
        }
    }
}

@Composable
private fun FullWidthTaskResult(
    task: RaniTaskRecord,
    onReplayVoice: (String) -> Unit,
    onOpenUrlInApp: (String) -> Unit,
    onMarkSeen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isFailed = task.statusEnum == RaniTaskStatus.FAILED
    val accent = if (isFailed) LotusCoral else EmeraldSuccess
    val displayBody = remember(task) {
        if (isFailed) {
            "Kaam fail hua, sir.\nWajah: ${task.errorMessage.orEmpty().ifBlank { "Unknown error" }}"
        } else {
            task.resultSummary.orEmpty().ifBlank { "Kaam ho gaya." }
        }
    }
    var copied by remember(task.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF100E22),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("unseen_task_result_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 54.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isFailed) "FAILED • ${task.selectedEngine}" else "HO GAYA • ${task.selectedEngine}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = task.prompt,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 25.sp),
                    color = ElectricCyan.copy(alpha = 0.9f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displayBody,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 23.sp,
                        lineHeight = 33.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = if (isFailed) LotusCoral else Color(0xFFF6F5FC)
                )
                val url = task.resultUrl
                if (!url.isNullOrBlank() && url.startsWith("https://")) {
                    InAppLinkChip(
                        url = url,
                        customLabel = "Open Result",
                        onClick = { onOpenUrlInApp(url) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Rani Task Result", displayBody))
                        copied = true
                    },
                    modifier = Modifier.testTag("copy_task_result_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy result",
                        tint = if (copied) EmeraldSuccess else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onReplayVoice(displayBody) },
                    modifier = Modifier.testTag("read_aloud_task_result_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Read aloud",
                        tint = ElectricCyan,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onMarkSeen,
                    modifier = Modifier.testTag("mark_task_seen_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Mark seen and dismiss",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InAppLinkChip(
    url: String,
    customLabel: String? = null,
    onClick: () -> Unit
) {
    val isVideo = remember(url) { isDirectVideoUrl(url) }
    val label = remember(url, customLabel) { customLabel?.takeIf { it.isNotBlank() } ?: shortDomainLabel(url) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1B1938),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Rounded.PlayCircle else Icons.Rounded.Language,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
