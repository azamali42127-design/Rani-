package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.auth.RaniAuthManager
import com.example.auth.configureAppCheck
import com.example.auth.toUserProfile
import com.example.phone.PhoneActionExecutor
import com.example.ui.NavDestination
import com.example.ui.RaniViewModel
import com.example.ui.components.AllActionsBoxDialog
import com.example.ui.components.AuthDialogTab
import com.example.ui.components.AuthOptionsDialog
import com.example.ui.components.BilingualTranscriptionDialog
import com.example.ui.components.LiveRoomPanel
import com.example.ui.components.PermissionOnboardingDialog
import com.example.ui.components.RealTimeErrorReportDialog
import com.example.ui.components.UnifiedSettingsDialog
import com.example.ui.components.buildFullErrorReportText
import com.example.ui.components.VoiceMenuSheet
import com.example.ui.components.VoiceModeDock
import com.example.ui.components.hasMicrophonePermission
import com.example.ui.components.openAppPermissionSettings
import com.example.ui.components.requiredRuntimePermissions
import com.example.ui.screens.AgentsStudioScreen
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.DocsCoachScreen
import com.example.ui.screens.EnginesHubScreen
import com.example.ui.screens.FiveNewEnginesPanel
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.OtpVerificationScreen
import com.example.ui.screens.PhoneToolsScreen
import com.example.ui.screens.RaniVoiceStageScreen
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.RaniAiTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private const val ROUTE_AUTH_OTP = "auth_otp"
private const val ROUTE_HOME = "home"

private enum class PendingMicAction {
    NONE,
    CONTINUOUS_STREAM,
    DRIVE_MODE,
    LIVE_CALL,
    RECORD_AUDIO
}

class MainActivity : ComponentActivity() {
    private var raniViewModelRef: RaniViewModel? = null
    private var latestIncomingAuthLink = mutableStateOf<String?>(null)
    private var latestOpenCommandCentre = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }

        intent?.dataString?.let { link ->
            latestIncomingAuthLink.value = link
        }
        if (intent?.action == com.example.service.RaniFloatingBarService.ACTION_OPEN_COMMAND_CENTRE) {
            latestOpenCommandCentre.value = true
        }

        enableEdgeToEdge()

        setContent {
            val raniViewModel: RaniViewModel = viewModel()
            raniViewModelRef = raniViewModel
            val settings by raniViewModel.settings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.driveModeEnabled) {
                if (settings.driveModeEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            RaniAiTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RaniAppRoot(
                        viewModel = raniViewModel,
                        incomingEmailLink = latestIncomingAuthLink.value,
                        onConsumeIncomingEmailLink = { latestIncomingAuthLink.value = null },
                        openCommandCentreFlag = latestOpenCommandCentre.value,
                        onConsumeOpenCommandCentre = { latestOpenCommandCentre.value = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let { link ->
            latestIncomingAuthLink.value = link
        }
        if (intent.action == com.example.service.RaniFloatingBarService.ACTION_OPEN_COMMAND_CENTRE) {
            latestOpenCommandCentre.value = true
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            raniViewModelRef?.shutdownOnAppClose()
        }
        raniViewModelRef = null
        super.onDestroy()
    }
}

@Composable
private fun RaniAppRoot(
    viewModel: RaniViewModel,
    incomingEmailLink: String?,
    onConsumeIncomingEmailLink: () -> Unit,
    openCommandCentreFlag: Boolean = false,
    onConsumeOpenCommandCentre: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    LaunchedEffect(openCommandCentreFlag) {
        if (openCommandCentreFlag) {
            viewModel.navigateTo(NavDestination.COMMAND_CENTRE)
            onConsumeOpenCommandCentre()
        }
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeNav by viewModel.activeNav.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val isStreamingAudio by viewModel.isStreamingAudio.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isStreamMuted by viewModel.isStreamMuted.collectAsStateWithLifecycle()
    val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
    val isNetworkConnected by viewModel.isNetworkConnected.collectAsStateWithLifecycle()
    val networkLabel by viewModel.networkLabel.collectAsStateWithLifecycle()
    val reconnectAttempts by viewModel.reconnectAttempts.collectAsStateWithLifecycle()
    val activeLiveModel by viewModel.activeLiveModel.collectAsStateWithLifecycle()
    val liveFallbackNotice by viewModel.liveFallbackNotice.collectAsStateWithLifecycle()
    val liveStreamError by viewModel.liveStreamError.collectAsStateWithLifecycle()
    val liveCloseDiagnostic by viewModel.liveCloseDiagnostic.collectAsStateWithLifecycle()
    val liveUserTranscript by viewModel.liveUserTranscript.collectAsStateWithLifecycle()
    val liveAssistantTranscript by viewModel.liveAssistantTranscript.collectAsStateWithLifecycle()
    val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
    val voiceAiState by viewModel.voiceAiState.collectAsStateWithLifecycle()
    val recentMessages by viewModel.recentMessages.collectAsStateWithLifecycle()
    val whatsappMessages by viewModel.whatsappMessages.collectAsStateWithLifecycle()
    val actionBanner by viewModel.actionBanner.collectAsStateWithLifecycle()
    val liveSearchResult by viewModel.liveSearchResult.collectAsStateWithLifecycle()
    val isLiveSearching by viewModel.isLiveSearching.collectAsStateWithLifecycle()
    val liveSearchError by viewModel.liveSearchError.collectAsStateWithLifecycle()
    val liveCallSeconds by viewModel.liveCallSeconds.collectAsStateWithLifecycle()
    val isCameraShareEnabled by viewModel.isCameraShareEnabled.collectAsStateWithLifecycle()
    val isScreenShareEnabled by viewModel.isScreenShareEnabled.collectAsStateWithLifecycle()
    val liveCallCameraLensFacing by viewModel.liveCallCameraLensFacing.collectAsStateWithLifecycle()
    val sharedScreenFrame by viewModel.sharedScreenFrame.collectAsStateWithLifecycle()
    val quotaCooldown by viewModel.quotaCooldown.collectAsStateWithLifecycle()
    val engineDiagnostics by viewModel.engineDiagnostics.collectAsStateWithLifecycle()
    val liveDiagnostics by viewModel.liveDiagnostics.collectAsStateWithLifecycle()
    val studioAttachedImages by viewModel.studioAttachedImages.collectAsStateWithLifecycle()
    val studioGeneratedBitmap by viewModel.studioGeneratedBitmap.collectAsStateWithLifecycle()
    val studioAspectRatio by viewModel.studioAspectRatio.collectAsStateWithLifecycle()
    val studioSelectedModel by viewModel.studioSelectedModel.collectAsStateWithLifecycle()
    val studioResolutionTier by viewModel.studioResolutionTier.collectAsStateWithLifecycle()
    val studioEditMode by viewModel.studioEditMode.collectAsStateWithLifecycle()
    val studioLockConsistency by viewModel.studioLockConsistency.collectAsStateWithLifecycle()
    val studioEditableLayers by viewModel.studioEditableLayers.collectAsStateWithLifecycle()
    val studioImageState by viewModel.studioImageState.collectAsStateWithLifecycle()
    val studioAnalysisText by viewModel.studioAnalysisText.collectAsStateWithLifecycle()
    val proactiveVisionEnabled by viewModel.proactiveVisionEnabled.collectAsStateWithLifecycle()
    val vadSpeechActive by viewModel.vadSpeechActive.collectAsStateWithLifecycle()
    val wakeStandbyActive by viewModel.wakeStandbyActive.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val notesChecklists by viewModel.notesChecklists.collectAsStateWithLifecycle()
    val smartHomeDevices by viewModel.smartHomeDevices.collectAsStateWithLifecycle()
    val flashlightEnabled by viewModel.flashlightEnabled.collectAsStateWithLifecycle()
    val loadedDocName by viewModel.loadedDocName.collectAsStateWithLifecycle()
    val loadedDocMime by viewModel.loadedDocMime.collectAsStateWithLifecycle()
    val loadedDocBitmap by viewModel.loadedDocBitmap.collectAsStateWithLifecycle()
    val docCoachState by viewModel.docCoachState.collectAsStateWithLifecycle()
    val docAnalysisResult by viewModel.docAnalysisResult.collectAsStateWithLifecycle()
    val bargeInEnabled by viewModel.bargeInEnabled.collectAsStateWithLifecycle()
    val bargeInCount by viewModel.bargeInCount.collectAsStateWithLifecycle()
    val noiseCancellationEnabled by viewModel.noiseCancellationEnabled.collectAsStateWithLifecycle()
    val speakerphoneEnabled by viewModel.speakerphoneEnabled.collectAsStateWithLifecycle()
    val activeAudioEffectsLabel by viewModel.activeAudioEffectsLabel.collectAsStateWithLifecycle()
    val sessionResumedCount by viewModel.sessionResumedCount.collectAsStateWithLifecycle()
    val pendingQueueSize by viewModel.pendingQueueSize.collectAsStateWithLifecycle()
    val networkEvents by viewModel.networkEvents.collectAsStateWithLifecycle()
    val totalDisconnects by viewModel.totalDisconnects.collectAsStateWithLifecycle()
    val totalReconnects by viewModel.totalReconnects.collectAsStateWithLifecycle()
    val networkHandoffCount by viewModel.networkHandoffCount.collectAsStateWithLifecycle()
    val drivingState by viewModel.drivingState.collectAsStateWithLifecycle()
    val bilingualState by viewModel.bilingualState.collectAsStateWithLifecycle()
    val inlineImageOverlay by viewModel.inlineImageOverlay.collectAsStateWithLifecycle()
    val activeInAppUrl by viewModel.activeInAppUrl.collectAsStateWithLifecycle()
    val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()
    val isRecordingAudio by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
    val recordingSeconds by viewModel.recordingSeconds.collectAsStateWithLifecycle()
    val savedRecordings by viewModel.savedRecordings.collectAsStateWithLifecycle()
    val raniTasks by viewModel.raniTasks.collectAsStateWithLifecycle()
    val unseenCompletedTasks by viewModel.unseenCompletedTasks.collectAsStateWithLifecycle()
    val pendingBigAction by viewModel.pendingBigAction.collectAsStateWithLifecycle()
    val activeWorkflow by viewModel.activeWorkflow.collectAsStateWithLifecycle()
    val isWorkflowBannerDismissed by viewModel.isWorkflowBannerDismissed.collectAsStateWithLifecycle()
    val designTeamState by viewModel.designTeamState.collectAsStateWithLifecycle()
    val errorReports by viewModel.errorReports.collectAsStateWithLifecycle()
    val playingRecordingPath by viewModel.playingRecordingPath.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val startDestination = remember {
        if (RaniAuthManager.hasActiveOrSsoSession(context)) ROUTE_HOME else ROUTE_AUTH_OTP
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val firebaseAuthUser by RaniAuthManager.observeAuthUser()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser?.toUserProfile())
    val authUser = firebaseAuthUser ?: remember(firebaseAuthUser) {
        RaniAuthManager.getCurrentUserOrSsoProfile(context)
    }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showAttachChooserDialog by remember { mutableStateOf(false) }
    var showRoomPanel by remember { mutableStateOf(false) }
    var showActionsBox by remember { mutableStateOf(false) }
    var showErrorReportDialog by remember { mutableStateOf(false) }
    var showUnifiedSettings by remember { mutableStateOf(false) }
    var showBilingualDialog by remember { mutableStateOf(false) }
    var showFiveEnginesDialog by remember { mutableStateOf(false) }
    val securityGuardState by viewModel.securityGuardState.collectAsStateWithLifecycle()
    val customerFinderState by viewModel.customerFinderState.collectAsStateWithLifecycle()
    val customerDealingState by viewModel.customerDealingState.collectAsStateWithLifecycle()
    val roomVoicesState by viewModel.roomVoicesState.collectAsStateWithLifecycle()
    val roomAdminState by viewModel.roomAdminState.collectAsStateWithLifecycle()
    var authDialogTab by remember { mutableStateOf(AuthDialogTab.OVERVIEW) }
    var isGoogleSignInLoading by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf(PendingMicAction.NONE) }
    var micAskedAtLeastOnce by remember { mutableStateOf(false) }
    var micPermanentlyDenied by remember { mutableStateOf(false) }
    var cameraReturnDestination by remember { mutableStateOf(NavDestination.VOICE) }

    fun showAuthSnackbar(msg: String) {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun navigateDirectToHomeClearingStack() {
        viewModel.markOnboardingBypassComplete()
        navController.navigate(ROUTE_HOME) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun startGoogleSignIn() {
        isGoogleSignInLoading = true
        RaniAuthManager.signInWithGoogle(
            context = context,
            scope = coroutineScope,
            onAuthSuccess = { user ->
                isGoogleSignInLoading = false
                viewModel.markOnboardingBypassComplete()
                showAuthSnackbar("Signed in as ${user.displayName}")
            },
            onAuthError = { msg ->
                isGoogleSignInLoading = false
                showAuthSnackbar(msg)
            },
            onAuthCancelled = {
                isGoogleSignInLoading = false
                showAuthSnackbar("Google Sign-In was cancelled. Please select an account to continue.")
            },
            onBackendSyncWarning = { warning ->
                showAuthSnackbar(warning)
            }
        )
    }

    fun startSignOut() {
        RaniAuthManager.signOut(context, coroutineScope) {
            showAuthSnackbar("Signed out of Rani AI.")
            navController.navigate(ROUTE_AUTH_OTP) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(Unit) {
        if (RaniAuthManager.hasActiveOrSsoSession(context)) {
            viewModel.markOnboardingBypassComplete()
        }
        RaniAuthManager.attemptAutoSignIn(
            context = context,
            scope = coroutineScope,
            onAuthSuccess = {
                viewModel.markOnboardingBypassComplete()
            }
        )
    }

    LaunchedEffect(incomingEmailLink) {
        val link = incomingEmailLink
        if (!link.isNullOrBlank() && Firebase.auth.isSignInWithEmailLink(link)) {
            val savedEmail = RaniAuthManager.getPendingEmail(context)
            if (savedEmail.isNotBlank()) {
                RaniAuthManager.completeEmailLinkSignIn(
                    context = context,
                    email = savedEmail,
                    emailLink = link,
                    scope = coroutineScope,
                    onAuthSuccess = { user ->
                        onConsumeIncomingEmailLink()
                        showAuthSnackbar("Signed in via Email as ${user.displayName}")
                    },
                    onError = { msg ->
                        onConsumeIncomingEmailLink()
                        showAuthSnackbar(msg)
                    }
                )
            } else {
                authDialogTab = AuthDialogTab.EMAIL
                showAuthDialog = true
                onConsumeIncomingEmailLink()
            }
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.startScreenShareWithPermission(result.resultCode, result.data)
    }

    val cameraInlinePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setCameraShareEnabled(true)
            viewModel.navigateTo(NavDestination.VOICE)
        } else {
            val honestMsg = "Honestly sir, Camera permission was denied so I cannot show the live camera feed. You can allow it in Settings anytime."
            showAuthSnackbar(honestMsg)
            viewModel.speakText(honestMsg)
        }
    }

    val pickChatPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.sendPhotoUriToChat(uri)
        }
    }

    val pickChatFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.sendFileUriToChat(uri)
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.markPermissionsPromptShown()
        showPermissionDialog = false
        if (hasMicrophonePermission(context)) {
            micPermanentlyDenied = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionState()
    }

    val singleMicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        micAskedAtLeastOnce = true
        viewModel.refreshPermissionState()
        val granted = results[Manifest.permission.RECORD_AUDIO] ?: hasMicrophonePermission(context)
        if (granted) {
            micPermanentlyDenied = false
            when (pendingMicAction) {
                PendingMicAction.CONTINUOUS_STREAM -> viewModel.startOrResumeContinuousStream()
                PendingMicAction.DRIVE_MODE -> viewModel.toggleDriveMode(true)
                PendingMicAction.LIVE_CALL -> viewModel.startLiveCall()
                PendingMicAction.RECORD_AUDIO -> viewModel.toggleAudioRecording()
                PendingMicAction.NONE -> Unit
            }
        } else {
            val canShowRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
            } ?: true
            micPermanentlyDenied = !canShowRationale
            if (pendingMicAction == PendingMicAction.LIVE_CALL) {
                viewModel.startLiveCall()
                showAuthSnackbar("Allow microphone permission to start Live Voice Call.")
            } else if (pendingMicAction != PendingMicAction.RECORD_AUDIO) {
                viewModel.startOrResumeContinuousStream()
            }
        }
        pendingMicAction = PendingMicAction.NONE
    }

    fun requestMicAndRun(action: PendingMicAction) {
        if (hasMicrophonePermission(context)) {
            when (action) {
                PendingMicAction.CONTINUOUS_STREAM -> viewModel.toggleStreamMute()
                PendingMicAction.DRIVE_MODE -> viewModel.toggleDriveMode(true)
                PendingMicAction.LIVE_CALL -> viewModel.startLiveCall()
                PendingMicAction.RECORD_AUDIO -> viewModel.toggleAudioRecording()
                PendingMicAction.NONE -> Unit
            }
            return
        }
        if (micAskedAtLeastOnce && micPermanentlyDenied) {
            showAuthSnackbar("Enable Microphone in App Settings for Live Call.")
            openAppPermissionSettings(context)
        } else {
            pendingMicAction = action
            val permsToAsk = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                permsToAsk.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            singleMicPermissionLauncher.launch(permsToAsk.toTypedArray())
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.setAppInForeground(true)
        if (hasMicrophonePermission(context)) {
            micPermanentlyDenied = false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.setAppInForeground(false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppStop()
    }

    LaunchedEffect(actionBanner) {
        val msg = actionBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(ROUTE_AUTH_OTP) {
            OtpVerificationScreen(
                incomingEmailLink = incomingEmailLink,
                onConsumeIncomingEmailLink = onConsumeIncomingEmailLink,
                onVerifiedNavigateHome = { user ->
                    showAuthSnackbar("Signed in as ${user.displayName}")
                    navigateDirectToHomeClearingStack()
                },
                onStatusMessage = { msg -> showAuthSnackbar(msg) }
            )
        }

        composable(ROUTE_HOME) {
            BackHandler(
                enabled = !activeInAppUrl.isNullOrBlank() ||
                    inlineImageOverlay != null ||
                    activeNav == NavDestination.IMAGES ||
                    activeNav == NavDestination.DOCS ||
                    activeNav == NavDestination.AGENTS ||
                    activeNav == NavDestination.TOOLS ||
                    activeNav == NavDestination.COMMAND_CENTRE
            ) {
                when {
                    !activeInAppUrl.isNullOrBlank() -> viewModel.closeInAppUrl()
                    inlineImageOverlay != null -> viewModel.dismissInlineImageOverlay()
                    else -> viewModel.navigateTo(NavDestination.VOICE)
                }
            }

            if (showPermissionDialog) {
                PermissionOnboardingDialog(
                    context = context,
                    onGrantAllClick = {
                        permissionsLauncher.launch(requiredRuntimePermissions())
                    },
                    onDismiss = {
                        viewModel.markPermissionsPromptShown()
                        showPermissionDialog = false
                    }
                )
            }

            if (showAuthDialog) {
                AuthOptionsDialog(
                    initialTab = authDialogTab,
                    authUser = authUser,
                    onDismiss = { showAuthDialog = false },
                    onSignedIn = { user ->
                        showAuthSnackbar("Signed in as ${user.displayName}")
                    },
                    onStatusMessage = { msg ->
                        showAuthSnackbar(msg)
                    }
                )
            }

            if (showErrorReportDialog) {
                RealTimeErrorReportDialog(
                    reports = errorReports,
                    liveDiagnostics = liveDiagnostics,
                    onCopyAll = {
                        val text = buildString {
                            appendLine(liveDiagnostics.formatForClipboard())
                            appendLine()
                            append(buildFullErrorReportText(errorReports))
                        }.trim()
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("Rani AI Error Report", text))
                        showAuthSnackbar("Error & live diagnostics copied (${errorReports.size})")
                    },
                    onClear = {
                        viewModel.clearErrorReports()
                        showAuthSnackbar("Error reports cleared")
                    },
                    onDismiss = { showErrorReportDialog = false }
                )
            }

            if (showActionsBox) {
                AllActionsBoxDialog(
                    isMuted = isStreamMuted,
                    onOpenLiveCall = { requestMicAndRun(PendingMicAction.LIVE_CALL) },
                    onOpenImageStudio = { viewModel.navigateTo(NavDestination.IMAGES) },
                    onOpenGoogleSearch = { showMenuSheet = true },
                    onOpenDocsCoach = { viewModel.navigateTo(NavDestination.DOCS) },
                    onOpenBilingualStudio = { showBilingualDialog = true },
                    onOpenCamera = {
                        cameraReturnDestination = activeNav
                        viewModel.navigateTo(NavDestination.CAMERA)
                    },
                    onOpenPlaces = { viewModel.searchLocalPlaces("near me") },
                    onOpenMaps = { viewModel.triggerMaps("near me") },
                    onOpenCall = { viewModel.triggerCall("") },
                    onOpenAlarm = { viewModel.triggerAlarm("07:00", "Rani AI Alarm") },
                    onOpenDrivingTools = { viewModel.navigateTo(NavDestination.TOOLS) },
                    onOpenAgents = { viewModel.navigateTo(NavDestination.AGENTS) },
                    onToggleMuteOrStart = { requestMicAndRun(PendingMicAction.CONTINUOUS_STREAM) },
                    onReconnectNow = { viewModel.triggerAutoReconnect("Actions box reconnect") },
                    onDismiss = { showActionsBox = false }
                )
            }

            if (showUnifiedSettings) {
                UnifiedSettingsDialog(
                    settings = settings,
                    authUser = authUser,
                    isGoogleAuthLoading = isGoogleSignInLoading,
                    isNetworkConnected = isNetworkConnected,
                    networkLabel = networkLabel,
                    bargeInEnabled = bargeInEnabled,
                    bargeInCount = bargeInCount,
                    wakeStandbyActive = wakeStandbyActive,
                    pendingQueueSize = pendingQueueSize,
                    onSelectLanguage = { viewModel.setLanguage(it) },
                    onToggleAutoLanguageSwitch = { viewModel.toggleAutoLanguageSwitch(it) },
                    onToggleAlwaysListening = { enable ->
                        if (enable && !hasMicrophonePermission(context)) {
                            requestMicAndRun(PendingMicAction.CONTINUOUS_STREAM)
                        }
                        viewModel.toggleAlwaysListening(enable)
                    },
                    onToggleWakeStandby = { viewModel.toggleWakeStandby() },
                    onToggleBargeIn = { viewModel.toggleBargeIn(it) },
                    onOpenLiveTranslatePicker = { viewModel.navigateTo(NavDestination.AGENTS) },
                    onOpenNetworkTimeline = { showRoomPanel = true },
                    onToggleDriveMode = { enable ->
                        if (enable && !hasMicrophonePermission(context)) {
                            requestMicAndRun(PendingMicAction.DRIVE_MODE)
                        } else {
                            viewModel.toggleDriveMode(enable)
                        }
                    },
                    onOpenDrivingTools = { viewModel.navigateTo(NavDestination.TOOLS) },
                    onGoogleSignInClick = { startGoogleSignIn() },
                    onEmailSignInClick = {
                        authDialogTab = AuthDialogTab.EMAIL
                        showAuthDialog = true
                    },
                    onMobileSignInClick = {
                        authDialogTab = AuthDialogTab.MOBILE
                        showAuthDialog = true
                    },
                    onAccountClick = {
                        authDialogTab = AuthDialogTab.OVERVIEW
                        showAuthDialog = true
                    },
                    onSignOutClick = { startSignOut() },
                    onUpdateProactivePolicy = { qs, qe, max -> viewModel.setProactivePolicy(qs, qe, max) },
                    onDismiss = { showUnifiedSettings = false }
                )
            }

            if (showBilingualDialog) {
                BilingualTranscriptionDialog(
                    state = bilingualState,
                    onConvert = { viewModel.convertBilingualTranscript(it) },
                    onSpeakText = { viewModel.speakText(it) },
                    onSaveToNotes = { title, body -> viewModel.addNoteOrChecklist(title, body, false) },
                    onDismiss = { showBilingualDialog = false }
                )
            }

            if (showRoomPanel) {
                Dialog(onDismissRequest = { showRoomPanel = false }) {
                    LiveRoomPanel(
                        streamState = streamState,
                        isMuted = isStreamMuted,
                        isStreamingAudio = isStreamingAudio,
                        micLevel = micLevel,
                        isAssistantSpeaking = isSpeaking,
                        activeAudioEffectsLabel = activeAudioEffectsLabel,
                        activeLiveModel = activeLiveModel,
                        liveUserTranscript = liveUserTranscript,
                        liveAssistantTranscript = liveAssistantTranscript,
                        recentMessages = recentMessages,
                        onClose = { showRoomPanel = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (showFiveEnginesDialog) {
                Dialog(onDismissRequest = { showFiveEnginesDialog = false }) {
                    FiveNewEnginesPanel(
                        securityState = securityGuardState,
                        finderState = customerFinderState,
                        dealingState = customerDealingState,
                        roomVoicesState = roomVoicesState,
                        roomAdminState = roomAdminState,
                        onToggleVoiceLock = { viewModel.securityGuardEngine.setOwnerVoiceLockEnabled(it) },
                        onEnrollVoiceSample = { viewModel.recordOwnerVoiceEnrollmentSample() },
                        onTestInjection = { viewModel.testSecurityGuardInjection(it) },
                        onReleaseLockdown = { viewModel.releaseServerLockdown(it) },
                        onRunCustomerFinder = { viewModel.dispatchBackgroundTask("find customer groups for: $it") },
                        onAddManualLead = { p, g, n -> viewModel.customerFinderEngine.addManualLeadPlace(p, g, n) },
                        onSaveDealRules = { viewModel.updateCustomerDealRules(it) },
                        onTestDealInquiry = { viewModel.dispatchBackgroundTask("customer deal inquiry: $it") },
                        onAddRoomParticipant = { name, id, micNo -> viewModel.addRoomParticipant(name, id, micNo) },
                        onSimulateOverlapCallout = {
                            val levels = roomVoicesState.participants.take(3).mapIndexed { idx, p ->
                                p.userId to (0.9f - idx * 0.15f)
                            }.toMap()
                            val callout = viewModel.roomVoicesEngine.updateSpeakingSnapshot(levels)
                            showAuthSnackbar(callout)
                        },
                        onRegisterRoom = { room, adminId -> viewModel.registerPlaceholderRoom(room, adminId) },
                        onSaveAgencyRules = { viewModel.updateRoomAgencyRules(it) },
                        onSubmitSupportTicket = { roomId, lang, msg ->
                            val ticket = viewModel.roomAdminEngine.processRoomSupportOrQuestion(roomId, "User", lang, msg, msg)
                            showAuthSnackbar("${ticket.status}: ${ticket.raniAnswer.take(80)}")
                        },
                        onClose = { showFiveEnginesDialog = false },
                        engineDiagnostics = engineDiagnostics,
                        quotaCooldown = quotaCooldown,
                        onSendErrorToRani = { diag ->
                            showFiveEnginesDialog = false
                            viewModel.askRaniAboutEngineError(diag)
                        },
                        onClearEngineDiagnostic = { engineId -> viewModel.clearEngineDiagnostic(engineId) }
                    )
                }
            }

            if (showMenuSheet) {
                VoiceMenuSheet(
                    isLiveCallActive = isLiveCallActive,
                    isCameraShareEnabled = isCameraShareEnabled,
                    isScreenShareEnabled = isScreenShareEnabled,
                    speakerphoneEnabled = speakerphoneEnabled,
                    noiseCancellationEnabled = noiseCancellationEnabled,
                    activeAudioEffectsLabel = activeAudioEffectsLabel,
                    bargeInEnabled = bargeInEnabled,
                    proactiveVisionEnabled = proactiveVisionEnabled,
                    recordings = savedRecordings,
                    playingRecordingPath = playingRecordingPath,
                    activeWorkflow = activeWorkflow,
                    raniTasks = raniTasks,
                    onOpenTaskUrlInApp = { url ->
                        viewModel.navigateTo(NavDestination.VOICE)
                        viewModel.openUrlInApp(url)
                    },
                    onMarkTaskSeen = { taskId -> viewModel.markRaniTaskSeen(taskId) },
                    onDeleteTask = { taskId -> viewModel.deleteRaniTask(taskId) },
                    onSendTextPrompt = { prompt ->
                        viewModel.navigateTo(NavDestination.VOICE)
                        viewModel.submitVoiceOrTextPrompt(prompt)
                    },
                    onSearchQuery = { query ->
                        viewModel.navigateTo(NavDestination.VOICE)
                        viewModel.performLiveGoogleSearch(query)
                    },
                    onOpenVoiceHome = { viewModel.navigateTo(NavDestination.VOICE) },
                    onOpenImages = { viewModel.navigateTo(NavDestination.IMAGES) },
                    onOpenDocs = { viewModel.navigateTo(NavDestination.DOCS) },
                    onOpenEngines = { viewModel.navigateTo(NavDestination.AGENTS) },
                    onOpenTools = { viewModel.navigateTo(NavDestination.TOOLS) },
                    onOpenCamera = {
                        cameraReturnDestination = if (activeNav == NavDestination.CAMERA) NavDestination.VOICE else activeNav
                        viewModel.navigateTo(NavDestination.CAMERA)
                    },
                    onOpenActionsBox = { showActionsBox = true },
                    onOpenBilingual = { showBilingualDialog = true },
                    onOpenSettings = { showUnifiedSettings = true },
                    onOpenFiveNewEngines = { showFiveEnginesDialog = true },
                    onOpenCommandCentre = { viewModel.navigateTo(NavDestination.COMMAND_CENTRE) },
                    onToggleCameraShare = { viewModel.setCameraShareEnabled(!isCameraShareEnabled) },
                    onFlipCamera = { viewModel.flipLiveCallCamera() },
                    onToggleScreenShare = {
                        if (isScreenShareEnabled) {
                            viewModel.stopScreenShare()
                        } else {
                            val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
                            if (projectionManager != null) {
                                screenShareLauncher.launch(projectionManager.createScreenCaptureIntent())
                            }
                        }
                    },
                    onToggleSpeakerphone = { viewModel.toggleSpeakerphone(!speakerphoneEnabled) },
                    onToggleNoiseCancellation = { viewModel.toggleNoiseCancellation(!noiseCancellationEnabled) },
                    onToggleBargeIn = { viewModel.toggleBargeIn(!bargeInEnabled) },
                    onToggleProactiveVision = { viewModel.toggleProactiveVision(!proactiveVisionEnabled) },
                    onOpenRoomPanel = { showRoomPanel = true },
                    onReconnectNow = { viewModel.triggerAutoReconnect("Menu reconnect") },
                    onPlayRecording = { viewModel.toggleRecordingPlayback(it) },
                    onShareRecording = { viewModel.shareRecording(it) },
                    onDeleteRecording = { viewModel.deleteRecording(it) },
                    onDismiss = { showMenuSheet = false }
                )
            }

            if (showAttachChooserDialog) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showAttachChooserDialog = false },
                    title = { Text("Send directly to Chat") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Choose what to send inside the chat box so Rani can see it and answer:")
                            androidx.compose.material3.Button(
                                onClick = {
                                    showAttachChooserDialog = false
                                    pickChatPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("attach_pick_photo_button")
                            ) {
                                Text("Photo from Gallery")
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    showAttachChooserDialog = false
                                    pickChatFileLauncher.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("attach_pick_file_button")
                            ) {
                                Text("File / PDF / Document")
                            }
                            if (isCameraShareEnabled || isScreenShareEnabled) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = {
                                        showAttachChooserDialog = false
                                        viewModel.sendCurrentScreenOrCameraToChat()
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("attach_capture_live_frame_button")
                                ) {
                                    Text(if (isCameraShareEnabled) "Send Current Camera Frame" else "Send Current Screen")
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        androidx.compose.material3.TextButton(
                            onClick = { showAttachChooserDialog = false }
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }

            pendingBigAction?.let { approval ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { viewModel.dismissPendingBigAction() },
                    title = { Text(approval.title) },
                    text = { Text("${approval.description}\n\n${approval.payload}") },
                    confirmButton = {
                        androidx.compose.material3.Button(
                            onClick = { viewModel.approvePendingBigActionAndRun() },
                            modifier = Modifier.testTag("confirm_big_action_button")
                        ) {
                            Text("Confirm")
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(
                            onClick = { viewModel.dismissPendingBigAction() },
                            modifier = Modifier.testTag("cancel_big_action_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }

            if (activeNav == NavDestination.CAMERA) {
                CameraCaptureScreen(
                    onPhotoCaptured = { uri ->
                        viewModel.onPhotoCaptured(uri)
                        viewModel.navigateTo(cameraReturnDestination)
                    },
                    onRequestCameraPermission = { openAppPermissionSettings(context) },
                    onBack = { viewModel.navigateTo(cameraReturnDestination) }
                )
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
                    bottomBar = {
                        VoiceModeDock(
                            streamState = streamState,
                            isStreamingAudio = isStreamingAudio,
                            isMuted = isStreamMuted,
                            isLiveCallActive = isLiveCallActive,
                            isRecording = isRecordingAudio,
                            recordingSeconds = recordingSeconds,
                            speakerphoneEnabled = speakerphoneEnabled,
                            isCameraShareEnabled = isCameraShareEnabled,
                            isScreenShareEnabled = isScreenShareEnabled,
                            onMicClick = { requestMicAndRun(PendingMicAction.CONTINUOUS_STREAM) },
                            onLiveCallClick = {
                                if (isLiveCallActive) {
                                    viewModel.endLiveCall()
                                } else {
                                    requestMicAndRun(PendingMicAction.LIVE_CALL)
                                }
                            },
                            onRecordClick = {
                                if (isRecordingAudio) {
                                    viewModel.toggleAudioRecording()
                                } else {
                                    requestMicAndRun(PendingMicAction.RECORD_AUDIO)
                                }
                            },
                            onSpeakerClick = { viewModel.toggleSpeakerphone(!speakerphoneEnabled) },
                            onCameraClick = {
                                if (isCameraShareEnabled) {
                                    viewModel.setCameraShareEnabled(false)
                                } else {
                                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.setCameraShareEnabled(true)
                                        viewModel.navigateTo(NavDestination.VOICE)
                                    } else {
                                        cameraInlinePermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                }
                            },
                            onScreenShareClick = {
                                if (isScreenShareEnabled) {
                                    viewModel.stopScreenShare()
                                } else {
                                    val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
                                    if (projectionManager != null) {
                                        screenShareLauncher.launch(projectionManager.createScreenCaptureIntent())
                                    } else {
                                        showAuthSnackbar("Screen share is not available on this device.")
                                    }
                                }
                            },
                            onAttachClick = { showAttachChooserDialog = true }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        val isVoiceStage = activeNav == NavDestination.VOICE || activeNav == NavDestination.LIVE_CALL
                        if (!isVoiceStage) {
                            // Minimal header for secondary screens opened from top-corner Menu
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { viewModel.navigateTo(NavDestination.VOICE) },
                                        modifier = Modifier.testTag("subscreen_back_to_voice")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back to Voice",
                                            tint = Color.White
                                        )
                                    }
                                    Text(
                                        text = when (activeNav) {
                                            NavDestination.IMAGES -> "Images"
                                            NavDestination.DOCS -> "Docs"
                                            NavDestination.AGENTS -> "Engines"
                                            NavDestination.TOOLS -> "Tools"
                                            NavDestination.COMMAND_CENTRE -> "Command Centre"
                                            else -> "Rani"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    if (isLiveCallActive) {
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(if (isStreamMuted) LotusCoral else EmeraldSuccess)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showMenuSheet = true },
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

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (activeNav) {
                                NavDestination.VOICE, NavDestination.LIVE_CALL -> RaniVoiceStageScreen(
                                    language = settings.language,
                                    streamState = streamState,
                                    isStreamingAudio = isStreamingAudio,
                                    isSpeaking = isSpeaking,
                                    isMuted = isStreamMuted,
                                    isLiveCallActive = isLiveCallActive,
                                    liveCallSeconds = liveCallSeconds,
                                    isRecording = isRecordingAudio,
                                    recordingSeconds = recordingSeconds,
                                    hasMicPermission = hasMicPermission,
                                    micPermanentlyDenied = micPermanentlyDenied,
                                    isNetworkConnected = isNetworkConnected,
                                    liveUserTranscript = liveUserTranscript,
                                    liveAssistantTranscript = liveAssistantTranscript,
                                    micLevel = micLevel,
                                    voiceAiState = voiceAiState,
                                    recentMessages = recentMessages,
                                    liveSearchResult = liveSearchResult,
                                    isLiveSearching = isLiveSearching,
                                    liveSearchError = liveSearchError,
                                    quotaCooldown = quotaCooldown,
                                    vadSpeechActive = vadSpeechActive,
                                    liveStreamError = liveStreamError,
                                    liveCloseDiagnostic = liveCloseDiagnostic,
                                    activeLiveModel = activeLiveModel,
                                    liveDiagnostics = liveDiagnostics,
                                    onRetryLiveCall = { requestMicAndRun(PendingMicAction.LIVE_CALL) },
                                    inlineImageOverlay = inlineImageOverlay,
                                    activeInAppUrl = activeInAppUrl,
                                    isCameraShareEnabled = isCameraShareEnabled,
                                    isScreenShareEnabled = isScreenShareEnabled,
                                    cameraLensFacing = liveCallCameraLensFacing,
                                    sharedScreenBitmap = sharedScreenFrame,
                                    unseenTopTask = unseenCompletedTasks.firstOrNull(),
                                    designTeamState = designTeamState,
                                    activeWorkflow = activeWorkflow,
                                    showWorkflowBanner = !isWorkflowBannerDismissed,
                                    errorReports = errorReports,
                                    onOpenErrorReports = { showErrorReportDialog = true },
                                    onSendChatMessage = { viewModel.sendDedicatedChatMessage(it) },
                                    onCopyFeedback = { msg -> showAuthSnackbar(msg) },
                                    onDismissWorkflowBanner = { viewModel.dismissWorkflowBanner() },
                                    onCopyDesignCard = { card ->
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText(card.title, card.copyText))
                                        showAuthSnackbar("${card.agentName} copied!")
                                    },
                                    onCopyAllDesigns = {
                                        val allText = viewModel.designTeamEngine.buildCombinedCopyText()
                                        if (allText.isNotBlank()) {
                                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Rani Design Team Kit", allText))
                                            showAuthSnackbar("All ${designTeamState.cards.size} designs copied!")
                                        }
                                    },
                                    onDismissDesigns = { viewModel.dismissDesignCards() },
                                    onMarkTaskSeen = { taskId -> viewModel.markRaniTaskSeen(taskId) },
                                    onOpenMenu = { showMenuSheet = true },
                                    onOpenCommandCentre = { viewModel.navigateTo(NavDestination.COMMAND_CENTRE) },
                                    onGrantMicPermission = {
                                        if (micPermanentlyDenied) {
                                            openAppPermissionSettings(context)
                                        } else {
                                            requestMicAndRun(PendingMicAction.CONTINUOUS_STREAM)
                                        }
                                    },
                                    onReplayVoice = { viewModel.speakText(it) },
                                    onOpenUrlInApp = { url -> viewModel.openUrlInApp(url) },
                                    onCloseUrlInApp = { viewModel.closeInAppUrl() },
                                    onClearSearch = { viewModel.clearLiveSearchResult() },
                                    onCopyImage = {
                                        inlineImageOverlay?.bitmap?.let { bmp ->
                                            val copied = PhoneActionExecutor.copyBitmapToClipboard(
                                                context,
                                                bmp,
                                                inlineImageOverlay?.prompt.orEmpty().ifBlank { "Rani AI Image" }
                                            )
                                            showAuthSnackbar(copied.statusHindi)
                                        }
                                    },
                                    onSaveImage = {
                                        inlineImageOverlay?.bitmap?.let { bmp ->
                                            val saved = PhoneActionExecutor.saveBitmapToGallery(context, bmp, "RaniAI")
                                            showAuthSnackbar(saved.statusHindi)
                                        }
                                    },
                                    onShareImage = {
                                        inlineImageOverlay?.bitmap?.let { bmp ->
                                            PhoneActionExecutor.shareBitmapImage(
                                                context,
                                                bmp,
                                                inlineImageOverlay?.prompt.orEmpty().ifBlank { "Rani AI Image" }
                                            )
                                        }
                                    },
                                    onEditImage = { viewModel.openInlineImageInStudio() },
                                    onDismissImage = { viewModel.dismissInlineImageOverlay() },
                                    onRegisterCameraFrameProvider = { provider ->
                                        viewModel.registerLiveCallCameraFrameProvider(provider)
                                    },
                                    onFlipCamera = { viewModel.flipLiveCallCamera() },
                                    onAnalyzeVisualNow = { viewModel.analyzeSharedCameraOrScreenNow() },
                                    onInspectObjectNow = { viewModel.inspectLiveObjectNow() },
                                    onSendFrameToChat = { viewModel.sendCurrentScreenOrCameraToChat() },
                                    onInterruptSpeech = { viewModel.interruptSpeechNow() }
                                )

                                NavDestination.IMAGES -> ImageStudioScreen(
                                    attachedImages = studioAttachedImages,
                                    generatedBitmap = studioGeneratedBitmap,
                                    selectedAspectRatio = studioAspectRatio,
                                    selectedModel = studioSelectedModel,
                                    selectedResolution = studioResolutionTier,
                                    selectedEditMode = studioEditMode,
                                    lockSubjectConsistency = studioLockConsistency,
                                    editableLayers = studioEditableLayers,
                                    imageState = studioImageState,
                                    analysisText = studioAnalysisText,
                                    quotaCooldown = quotaCooldown,
                                    onAddPickedPhotos = { uris -> viewModel.addStudioPhotosFromUris(uris) },
                                    onOpenCamera = {
                                        cameraReturnDestination = NavDestination.IMAGES
                                        viewModel.navigateTo(NavDestination.CAMERA)
                                    },
                                    onRemovePhotoAt = { index -> viewModel.removeStudioPhotoAt(index) },
                                    onClearPhotos = { viewModel.clearStudioPhotos() },
                                    onSelectAspectRatio = { ratio -> viewModel.setStudioAspectRatio(ratio) },
                                    onSelectModel = { model -> viewModel.setStudioModel(model) },
                                    onSelectResolution = { tier -> viewModel.setStudioResolution(tier) },
                                    onSelectEditMode = { mode -> viewModel.setStudioEditMode(mode) },
                                    onToggleSubjectConsistency = { lock -> viewModel.toggleStudioSubjectConsistency(lock) },
                                    onToggleLayerVisibility = { id -> viewModel.toggleLayerVisibility(id) },
                                    onUpdateLayerOpacity = { id, opacity -> viewModel.updateLayerOpacity(id, opacity) },
                                    onRemoveLayer = { id -> viewModel.removeLayer(id) },
                                    onFlattenLayers = { viewModel.flattenStudioLayers() },
                                    onAddLayerFromBitmap = { bmp, role, name -> viewModel.addLayerFromBitmap(bmp, role, name) },
                                    onGenerateOrEdit = { prompt -> viewModel.generateOrEditStudioImage(prompt) },
                                    onAnalyzeImages = { prompt -> viewModel.analyzeStudioImagesNow(prompt) },
                                    onUseGeneratedAsInput = { viewModel.useGeneratedImageAsInput() },
                                    onSaveImage = { title -> viewModel.saveGeneratedStudioImage(title) },
                                    onShareImage = { title -> viewModel.shareGeneratedStudioImage(title) },
                                    onClearResult = { viewModel.clearGeneratedStudioImage() }
                                )

                                NavDestination.DOCS -> DocsCoachScreen(
                                    loadedDocName = loadedDocName,
                                    loadedDocMime = loadedDocMime,
                                    loadedDocBitmap = loadedDocBitmap,
                                    docCoachState = docCoachState,
                                    analysisResult = docAnalysisResult,
                                    onPickDocument = { uri -> viewModel.loadDocumentFromUri(uri) },
                                    onOpenCamera = {
                                        cameraReturnDestination = NavDestination.DOCS
                                        viewModel.navigateTo(NavDestination.CAMERA)
                                    },
                                    onRunAnalysis = { mode, targetLang, question ->
                                        viewModel.analyzeLoadedDocument(mode, targetLang, question)
                                    },
                                    onToggleStepDone = { stepNo -> viewModel.toggleCoachStepDone(stepNo) },
                                    onSpeakText = { text -> viewModel.speakText(text) },
                                    onEditImageInStudio = { bmp -> viewModel.openImageForEditing(bmp) }
                                )

                                NavDestination.AGENTS -> RaniAgentsHubRoute(
                                    viewModel = viewModel,
                                    settings = settings,
                                    onOpenVisionCamera = {
                                        cameraReturnDestination = NavDestination.AGENTS
                                        viewModel.navigateTo(NavDestination.CAMERA)
                                    }
                                )

                                NavDestination.TOOLS -> PhoneToolsScreen(
                                    settings = settings,
                                    whatsappMessages = whatsappMessages,
                                    liveSearchResult = liveSearchResult,
                                    isLiveSearching = isLiveSearching,
                                    onSelectLanguage = { viewModel.setLanguage(it) },
                                    onToggleAutoLanguageSwitch = { viewModel.toggleAutoLanguageSwitch(it) },
                                    onToggleAlwaysListening = { enable ->
                                        if (enable && !hasMicrophonePermission(context)) {
                                            requestMicAndRun(PendingMicAction.CONTINUOUS_STREAM)
                                        }
                                        viewModel.toggleAlwaysListening(enable)
                                    },
                                    onToggleWakeWord = { viewModel.toggleWakeWordEnabled(it) },
                                    onToggleDriveMode = { enable ->
                                        if (enable && !hasMicrophonePermission(context)) {
                                            requestMicAndRun(PendingMicAction.DRIVE_MODE)
                                        } else {
                                            viewModel.toggleDriveMode(enable)
                                        }
                                    },
                                    onPerformGoogleSearch = { viewModel.performLiveGoogleSearch(it) },
                                    onMakeCall = { viewModel.triggerCall(it) },
                                    onNavigateMaps = { viewModel.triggerMaps(it) },
                                    onSearchPlacesMaps = { viewModel.searchLocalPlaces(it) },
                                    onOpenCamera = {
                                        cameraReturnDestination = NavDestination.TOOLS
                                        viewModel.navigateTo(NavDestination.CAMERA)
                                    },
                                    onOpenImageStudio = { viewModel.navigateTo(NavDestination.IMAGES) },
                                    onSendWhatsApp = { r, m -> viewModel.triggerWhatsAppSend(r, m) },
                                    onReadWhatsAppAloud = { viewModel.readWhatsAppAloud() },
                                    onSetAlarm = { t, l -> viewModel.triggerAlarm(t, l) },
                                    onSetReminder = { m, t -> viewModel.triggerReminder(m, t) },
                                    onRequestPermissions = { showPermissionDialog = true },
                                    onStartLiveCall = { requestMicAndRun(PendingMicAction.LIVE_CALL) },
                                    memories = memories,
                                    notesChecklists = notesChecklists,
                                    smartHomeDevices = smartHomeDevices,
                                    flashlightEnabled = flashlightEnabled,
                                    onSaveMemory = { title, body -> viewModel.savePersonalMemory(title, body) },
                                    onDeleteMemory = { id -> viewModel.deletePersonalMemory(id) },
                                    onAddNoteOrChecklist = { t, b, isChk -> viewModel.addNoteOrChecklist(t, b, isChk) },
                                    onToggleNoteCompleted = { note -> viewModel.toggleNoteCompleted(note) },
                                    onDeleteNote = { id -> viewModel.deleteNote(id) },
                                    onAddSmartHomeDevice = { n, r, type -> viewModel.addSmartHomeDevice(n, r, type) },
                                    onToggleSmartHomeDevice = { dev -> viewModel.toggleSmartHomeDevice(dev) },
                                    onDeleteSmartHomeDevice = { id -> viewModel.deleteSmartHomeDevice(id) },
                                    onDeviceControl = { cmd -> viewModel.executeDeviceControlCommand(cmd) },
                                    authUser = authUser,
                                    isGoogleAuthLoading = isGoogleSignInLoading,
                                    onGoogleSignInClick = { startGoogleSignIn() },
                                    onEmailSignInClick = {
                                        authDialogTab = AuthDialogTab.EMAIL
                                        showAuthDialog = true
                                    },
                                    onMobileSignInClick = {
                                        authDialogTab = AuthDialogTab.MOBILE
                                        showAuthDialog = true
                                    },
                                    onAccountClick = {
                                        authDialogTab = AuthDialogTab.OVERVIEW
                                        showAuthDialog = true
                                    },
                                    onSignOutClick = { startSignOut() },
                                    drivingState = drivingState,
                                    onRequestLocationPermission = {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    onStartDrivingTrip = { title -> viewModel.startDrivingTrip(title) },
                                    onStopDrivingTrip = { viewModel.stopDrivingTrip() },
                                    onAddManualDistanceKm = { km -> viewModel.addManualDrivingDistanceKm(km) },
                                    onSaveDrivingFuelConfig = { kml, price -> viewModel.saveDrivingFuelConfig(kml, price) },
                                    onLogDrivingExpense = { cat, amt, liters, odo, notes ->
                                        viewModel.logDrivingExpense(cat, amt, liters, odo, notes)
                                    },
                                    onDeleteDrivingExpense = { id -> viewModel.deleteDrivingExpense(id) },
                                    onDeleteDrivingTrip = { id -> viewModel.deleteDrivingTrip(id) },
                                    onGenerateDrivingReport = { viewModel.generateDrivingReport() },
                                    onSpeakText = { text -> viewModel.speakText(text) }
                                )

                                NavDestination.CAMERA -> Unit

                                NavDestination.COMMAND_CENTRE -> com.example.ui.components.CommandCentreRoute(
                                    viewModel = viewModel,
                                    onOpenSettings = { showUnifiedSettings = true },
                                    onStatusMessage = { msg -> showAuthSnackbar(msg) }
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
private fun RaniAgentsHubRoute(
    viewModel: RaniViewModel,
    settings: com.example.data.RaniSettings,
    onOpenVisionCamera: () -> Unit
) {
    val selectedAgentTab by viewModel.selectedAgentIndex.collectAsStateWithLifecycle()
    val agentAiState by viewModel.agentAiState.collectAsStateWithLifecycle()
    val viralTopics by viewModel.viralTopics.collectAsStateWithLifecycle()
    val competitors by viewModel.competitors.collectAsStateWithLifecycle()
    val videoProjects by viewModel.videoProjects.collectAsStateWithLifecycle()
    val avatarPreviewBitmap by viewModel.avatarPreviewBitmap.collectAsStateWithLifecycle()
    val avatarImageState by viewModel.avatarImageState.collectAsStateWithLifecycle()
    val enginesHubMode by viewModel.enginesHubMode.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = enginesHubMode == 0,
                onClick = { viewModel.selectEnginesHubMode(0) },
                modifier = Modifier.testTag("mode_core_engines_chip"),
                label = { Text("All 23 Engines & Tools") }
            )
            FilterChip(
                selected = enginesHubMode == 1,
                onClick = { viewModel.selectEnginesHubMode(1) },
                modifier = Modifier.testTag("mode_creator_agents_chip"),
                label = { Text("Creator Agents (6)") }
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (enginesHubMode == 0) {
                RaniEnginesHubContent(
                    viewModel = viewModel,
                    settings = settings,
                    onOpenVisionCamera = onOpenVisionCamera
                )
            } else {
                AgentsStudioScreen(
                    selectedTab = selectedAgentTab,
                    settings = settings,
                    agentAiState = agentAiState,
                    viralTopics = viralTopics,
                    competitors = competitors,
                    videoProjects = videoProjects,
                    avatarPreviewBitmap = avatarPreviewBitmap,
                    avatarImageState = avatarImageState,
                    onSelectTab = { viewModel.selectAgentTab(it) },
                    onRunResearch = { viewModel.runResearcherAgent(it) },
                    onAddCompetitor = { name, platform -> viewModel.addCompetitor(name, platform) },
                    onDeleteCompetitor = { viewModel.deleteCompetitor(it) },
                    onRunCompetitorCheck = { viewModel.runCompetitorAgent() },
                    onGenerateVideoFromTopic = { viewModel.runVideoGeneratorAgent(it) },
                    onGenerateAvatarFrame = { viewModel.generateAvatarFramePreview(it) },
                    onRunVideoEditing = { viewModel.runVideoEditingAgent(it) },
                    onApproveVideo = { viewModel.approveProject(it) },
                    onReviseVideo = { viewModel.requestRevision(it) },
                    onListenScriptHindi = { viewModel.speakText(it) },
                    onTriggerAutoUpload = { viewModel.triggerAutoUploadShare(it) },
                    onEditAvatarImage = { bmp -> viewModel.openImageForEditing(bmp) }
                )
            }
        }
    }
}

@Composable
private fun RaniEnginesHubContent(
    viewModel: RaniViewModel,
    settings: com.example.data.RaniSettings,
    onOpenVisionCamera: () -> Unit
) {
    val selectedEngineTab by viewModel.selectedEngineTab.collectAsStateWithLifecycle()
    val orchestratorContextStats by viewModel.orchestratorContextStats.collectAsStateWithLifecycle()
    val delegationHistory by viewModel.delegationHistory.collectAsStateWithLifecycle()
    val automationTasks by viewModel.automationTasks.collectAsStateWithLifecycle()
    val isPlanningAutomation by viewModel.isPlanningAutomation.collectAsStateWithLifecycle()
    val activeAutomationTaskId by viewModel.activeAutomationTaskId.collectAsStateWithLifecycle()
    val automationSchedulerEnabled by viewModel.automationSchedulerEnabled.collectAsStateWithLifecycle()
    val monitorSummary by viewModel.monitorSummary.collectAsStateWithLifecycle()
    val monitorIncidents by viewModel.monitorIncidents.collectAsStateWithLifecycle()
    val wakeWordState by viewModel.wakeWordState.collectAsStateWithLifecycle()
    val memoryEngineState by viewModel.memoryEngineState.collectAsStateWithLifecycle()
    val voiceIntelligenceState by viewModel.voiceIntelligenceState.collectAsStateWithLifecycle()
    val agentOrchestrationState by viewModel.agentOrchestrationState.collectAsStateWithLifecycle()
    val mobileAutomationState by viewModel.mobileAutomationState.collectAsStateWithLifecycle()
    val serverManagementState by viewModel.serverManagementState.collectAsStateWithLifecycle()
    val selfRecoveryState by viewModel.selfRecoveryState.collectAsStateWithLifecycle()
    val agentManagerState by viewModel.agentManagerState.collectAsStateWithLifecycle()
    val toolCallingState by viewModel.toolCallingState.collectAsStateWithLifecycle()
    val masterControllerState by viewModel.masterControllerState.collectAsStateWithLifecycle()
    val pipecatState by viewModel.pipecatState.collectAsStateWithLifecycle()
    val visionAgentsState by viewModel.visionAgentsState.collectAsStateWithLifecycle()
    val mastraState by viewModel.mastraState.collectAsStateWithLifecycle()
    val feelingsState by viewModel.feelingsState.collectAsStateWithLifecycle()
    val proactiveState by viewModel.proactiveState.collectAsStateWithLifecycle()
    val autoBuilderState by viewModel.autoBuilderState.collectAsStateWithLifecycle()
    val codeAgentState by viewModel.codeAgentState.collectAsStateWithLifecycle()
    val assistantToolsState by viewModel.assistantToolsState.collectAsStateWithLifecycle()
    val pendingBigAction by viewModel.pendingBigAction.collectAsStateWithLifecycle()
    val drivingState by viewModel.drivingState.collectAsStateWithLifecycle()
    val engineDiagnostics by viewModel.engineDiagnostics.collectAsStateWithLifecycle()
    val quotaCooldown by viewModel.quotaCooldown.collectAsStateWithLifecycle()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EnginesHubScreen(
                        selectedEngineTab = selectedEngineTab,
                        onSelectEngineTab = { viewModel.selectCoreEngineTab(it) },
                        contextStats = orchestratorContextStats,
                        delegationHistory = delegationHistory,
                        automationTasks = automationTasks,
                        isPlanningAutomation = isPlanningAutomation,
                        activeAutomationTaskId = activeAutomationTaskId,
                        schedulerEnabled = automationSchedulerEnabled,
                        monitorSummary = monitorSummary,
                        monitorIncidents = monitorIncidents,
                        wakeWordState = wakeWordState,
                        memoryEngineState = memoryEngineState,
                        voiceIntelligenceState = voiceIntelligenceState,
                        agentOrchestrationState = agentOrchestrationState,
                        defaultNiche = settings.niche,
                        mobileAutomationState = mobileAutomationState,
                        serverManagementState = serverManagementState,
                        availableTextModels = viewModel.serverManagementEngine.availableTextModels,
                        availableLiveModels = viewModel.serverManagementEngine.availableLiveModels,
                        selfRecoveryState = selfRecoveryState,
                        onDelegateTask = { engine, instr -> viewModel.delegateTaskFromOrchestrator(engine, instr) },
                        onCreateAutomation = { goal, interval, delay, runNow ->
                            viewModel.startAutonomousTask(goal, interval, delay, runNow)
                        },
                        onRunOrRetryAutomation = { id -> viewModel.runOrRetryAutomationTask(id) },
                        onDeleteAutomation = { id -> viewModel.deleteAutomationTask(id) },
                        onToggleScheduler = { enabled -> viewModel.toggleAutomationScheduler(enabled) },
                        onSyncPhoneReminder = { mins, label -> viewModel.triggerReminder(mins.toString(), label) },
                        onToggleMonitoring = { enabled -> viewModel.toggleBackgroundMonitoring(enabled) },
                        onRunDiagnosticsNow = { viewModel.runSystemDiagnosticsNow() },
                        onClearIncidents = { viewModel.clearMonitorIncidents() },
                        onToggleWakeEnabled = { enabled -> viewModel.toggleWakeWordEnabled(enabled) },
                        onSetWakeStandby = { standby -> viewModel.setWakeWordStandby(standby) },
                        onWakeSensitivityChange = { thresh -> viewModel.setWakeSensitivity(thresh) },
                        onAddWakePhrase = { phrase -> viewModel.addCustomWakePhrase(phrase) },
                        onRemoveWakePhrase = { phrase -> viewModel.removeCustomWakePhrase(phrase) },
                        onTestWakePhrase = { sample -> viewModel.testWakePhrase(sample) },
                        onWakeNow = { viewModel.wakeRaniNow() },
                        onMemorySearchChange = { q -> viewModel.updateMemorySearchQuery(q) },
                        onSaveEngineMemory = { t, c, cat -> viewModel.saveCategorizedMemory(t, c, cat) },
                        onDeleteEngineMemory = { id -> viewModel.deletePersonalMemory(id) },
                        onExtractMemoriesNow = { viewModel.extractMemoriesFromConversationsNow() },
                        onVoiceRateChange = { r -> viewModel.updateVoiceRate(r) },
                        onVoicePitchChange = { p -> viewModel.updateVoicePitch(p) },
                        onSelectVoiceLanguage = { l -> viewModel.setLanguage(l) },
                        onToggleAutoLanguageSwitch = { a -> viewModel.toggleAutoLanguageSwitch(a) },
                        onTestVoiceSample = { viewModel.testVoiceIntelligenceSample() },
                        onAnalyzeVoiceConversation = { viewModel.analyzeVoiceConversationIntelligenceNow() },
                        onToggleAutoApprovePipeline = { auto -> viewModel.toggleAutoApprovePipeline(auto) },
                        onRunFullSixAgentPipeline = { niche -> viewModel.runFullSixAgentPipeline(niche) },
                        onOpenIndividualCreatorAgent = { idx -> viewModel.openIndividualCreatorAgent(idx) },
                        onRefreshMobileSnapshot = { viewModel.refreshMobileSnapshot() },
                        onRunMobileRoutine = { routine -> viewModel.runMobileRoutine(routine) },
                        onRunMobileQuickAction = { act, arg -> viewModel.runMobileQuickAction(act, arg) },
                        onSelectPrimaryTextModel = { m -> viewModel.selectPrimaryTextModel(m) },
                        onSelectPrimaryLiveModel = { m -> viewModel.selectPrimaryLiveModel(m) },
                        onToggleServerFailover = { f -> viewModel.toggleServerFailover(f) },
                        onProbeAllServers = { host -> viewModel.probeAllServers(host) },
                        onReconnectLiveServer = { viewModel.reconnectLiveServerFromManager() },
                        onResetServerToken = { viewModel.resetServerSessionToken() },
                        onSaveServerBackendConfig = { url, timeoutMs, autoHealth, backupUrl ->
                            viewModel.saveServerBackendConfig(url, timeoutMs, autoHealth, backupUrl)
                        },
                        onSyncServerBackendConfig = { viewModel.syncServerConfigWithBackend() },
                        onVerifyServerTokenRoute = { viewModel.verifyServerTokenRoute() },
                        onTestServerMonitor = { viewModel.testRemoteServerMonitorNow() },
                        onRunRemoteEngineTask = { prompt -> viewModel.runRemoteEngineTaskNow(prompt) },
                        onConfirmRemoteBigAction = { confirmed -> viewModel.confirmRemoteBigActionNow(confirmed) },
                        onSaveCustomLiveModels = { primary, backup -> viewModel.saveCustomLiveModels(primary, backup) },
                        onRefreshLiveModels = { viewModel.refreshLiveModelsFromGoogle() },
                        onToggleAutoRecovery = { enabled -> viewModel.toggleAutoRecovery(enabled) },
                        onRunSelfRecoveryNow = { viewModel.runSelfRecoveryNow() },
                        agentManagerState = agentManagerState,
                        toolCallingState = toolCallingState,
                        masterControllerState = masterControllerState,
                        onSetAgentMaxConcurrency = { cap -> viewModel.setAgentMaxConcurrency(cap) },
                        onToggleManagedAgentEnabled = { id, en -> viewModel.toggleManagedAgentEnabled(id, en) },
                        onSetManagedAgentPriority = { id, pr -> viewModel.setManagedAgentPriority(id, pr) },
                        onRestartManagedAgent = { id -> viewModel.restartManagedAgent(id) },
                        onPauseAllManagedAgents = { viewModel.pauseAllManagedAgents() },
                        onResumeAllManagedAgents = { viewModel.resumeAllManagedAgents() },
                        onDispatchManagedAgentTask = { id, task -> viewModel.dispatchManagedAgentTask(id, task) },
                        onToggleToolSafeGuard = { en -> viewModel.toggleToolSafeGuard(en) },
                        onToggleToolAutoOnDemand = { en -> viewModel.toggleMasterAutoOnDemand(en) },
                        onToggleToolEnabled = { name, en -> viewModel.toggleToolEnabled(name, en) },
                        onToggleToolCategoryEnabled = { cat, en -> viewModel.toggleToolCategoryEnabled(cat, en) },
                        onInvokeTool = { name, arg -> viewModel.invokeToolByName(name, arg) },
                        onRunGeminiToolPrompt = { prompt -> viewModel.runGeminiToolPrompt(prompt) },
                        onClearToolLogs = { viewModel.clearToolExecutionLogs() },
                        onSelectMasterMode = { mode -> viewModel.setMasterOperatingMode(mode) },
                        onToggleMasterAutoOnDemand = { en -> viewModel.toggleMasterAutoOnDemand(en) },
                        onToggleMasterBikeRideMode = { en -> viewModel.toggleMasterBikeRideMode(en) },
                        onToggleMasterKillSwitch = { stopped -> viewModel.toggleMasterEmergencyKillSwitch(stopped) },
                        onExecuteMasterDirective = { cmd -> viewModel.executeMasterDirective(cmd) },
                        pipecatState = pipecatState,
                        visionAgentsState = visionAgentsState,
                        mastraState = mastraState,
                        onTogglePipecatProcessor = { id, en -> viewModel.togglePipecatProcessor(id, en) },
                        onSetPipecatLatencyBudget = { budget -> viewModel.setPipecatLatencyBudget(budget) },
                        onRunPipecatTrace = { viewModel.runPipecatPipelineTrace() },
                        onTriggerPipecatBargeIn = { viewModel.interruptSpeechNow() },
                        onToggleVisionAgent = { id, en -> viewModel.toggleVisionAgent(id, en) },
                        onRunVisionInspection = { id, prompt -> viewModel.runVisionAgentInspection(id, prompt) },
                        onOpenVisionCamera = onOpenVisionCamera,
                        onRunMastraWorkflow = { wfId, topic -> viewModel.runMastraWorkflow(wfId, topic) },
                        feelingsState = feelingsState,
                        proactiveState = proactiveState,
                        autoBuilderState = autoBuilderState,
                        codeAgentState = codeAgentState,
                        codeSupportedLanguages = viewModel.codeAgentEngine.supportedLanguages,
                        onSelectRaniEmotion = { emo -> viewModel.setRaniEmotion(emo) },
                        onToggleFeelingsAdaptiveVoice = { en -> viewModel.toggleFeelingsAdaptiveVoice(en) },
                        onSenseFeelingsDeep = { txt -> viewModel.senseFeelingsDeepNow(txt) },
                        onToggleProactiveAuto = { en -> viewModel.toggleProactiveAuto(en) },
                        onEvaluateProactiveNow = { viewModel.evaluateProactiveContextNow() },
                        onExecuteProactiveSuggestion = { s -> viewModel.executeProactiveSuggestion(s) },
                        onDismissProactiveSuggestion = { id -> viewModel.dismissProactiveSuggestion(id) },
                        onSelectAutoBuildKind = { k -> viewModel.selectAutoBuildKind(k) },
                        onRunAutoBuild = { goal, kind -> viewModel.runAutoBuilderNow(goal, kind) },
                        onSaveAutoBuildToMemory = { art -> viewModel.saveAutoBuildToMemory(art) },
                        onSendAutoBuildToCodeAgent = { art -> viewModel.sendAutoBuildToCodeAgent(art) },
                        onSelectCodeMode = { m -> viewModel.selectCodeAgentMode(m) },
                        onSelectCodeLanguage = { l -> viewModel.selectCodeAgentLanguage(l) },
                        onRunCodeTask = { p, snip, mode, lang -> viewModel.runCodeAgentTaskNow(p, snip, mode, lang) },
                        onSaveCodeToMemory = { rec -> viewModel.saveCodeRecordToMemory(rec) },
                        onToggleFeelingsEnabled = { en -> viewModel.toggleFeelingsEnabled(en) },
                        onUpdateProactivePolicy = { qs, qe, max -> viewModel.setProactivePolicy(qs, qe, max) },
                        onAcknowledgeProactiveUrgent = { viewModel.acknowledgeProactiveUrgentCall() },
                        onStopAutoBuild = { viewModel.stopAutoBuildNow() },
                        onApprovePendingAutoBuild = { viewModel.approveAndRunPendingAutoBuild() },
                        onDismissPendingAutoBuild = { viewModel.dismissPendingAutoBuild() },
                        onScanCodeLogs = { viewModel.scanCodeAgentLogsNow() },
                        onApproveCodeFix = { fixId -> viewModel.approveCodeAgentFix(fixId) },
                        onRollbackCodeBackup = { bakId -> viewModel.rollbackCodeAgentBackup(bakId) },
                        assistantToolsState = assistantToolsState,
                        pendingBigAction = pendingBigAction,
                        totalDrivingDistanceKm = drivingState.totals.totalDistanceKm,
                        onConfirmBigAction = { viewModel.confirmPendingBigAction() },
                        onDismissBigAction = { viewModel.dismissPendingBigAction() },
                        onRunMorningBrief = { route -> viewModel.runMorningBriefNow(route) },
                        onDraftStyledReply = { rec, msg, hint -> viewModel.draftStyledReplyNow(rec, msg, hint) },
                        onApproveSendReply = { draft -> viewModel.approveAndSendReplyDraft(draft) },
                        onAddFollowUpPromise = { person, promise, hrs -> viewModel.addFollowUpPromiseNow(person, promise, hrs) },
                        onCompleteFollowUpPromise = { id -> viewModel.completeFollowUpPromiseNow(id) },
                        onDrivingVoiceAction = { act, sender, txt -> viewModel.handleDrivingModeVoice(act, sender, txt) },
                        onScreenUnknownCall = { caller, reason -> viewModel.screenUnknownCallNow(caller, reason) },
                        onTranslateSpeechHiUrEn = { txt, target -> viewModel.translateSpeechHiUrEnNow(txt, target) },
                        onAddCalendarReminder = { title, mins -> viewModel.triggerReminder(mins, title) },
                        onAddMaintenanceReminder = { veh, task, km -> viewModel.addMaintenanceReminderNow(veh, task, km) },
                        onMarkMaintenanceDone = { id -> viewModel.markMaintenanceDoneNow(id) },
                        onAddVoiceNote = { title, body -> viewModel.addVoiceNoteNow(title, body) },
                        onAddDailyAccount = { title, amt, isInc -> viewModel.addDailyAccountNow(title, amt, isInc) },
                        onToggleLiveTranslate = { en -> viewModel.toggleLiveTranslate(en) },
                        onSelectTranslateSource = { src -> viewModel.setLiveTranslateSource(src) },
                        onSelectTranslateTarget = { tgt -> viewModel.setLiveTranslateTarget(tgt) },
                        onSwapTranslateLanguages = { viewModel.swapLiveTranslateLanguages() },
                        onTranslateHubSpeechNow = { txt, tgt, src -> viewModel.translateSpeechHiUrEnNow(txt, tgt, src) },
                        onTriggerRaniTranslateVoice = { viewModel.submitVoiceOrTextPrompt("Rani, translate") },
                        engineDiagnostics = engineDiagnostics,
                        quotaCooldown = quotaCooldown,
                        onSendErrorToRani = { diag -> viewModel.askRaniAboutEngineError(diag) },
                        onClearEngineDiagnostic = { engineId -> viewModel.clearEngineDiagnostic(engineId) },
                        securityEngineContent = { com.example.ui.components.SecurityEngineRoute(viewModel) },
                        autoRunContent = { com.example.ui.components.AutoRunRoute(viewModel) },
                        systemIntelligenceContent = { com.example.ui.components.SystemIntelligenceDashboardRoute(viewModel) }
                    )
                }
}
