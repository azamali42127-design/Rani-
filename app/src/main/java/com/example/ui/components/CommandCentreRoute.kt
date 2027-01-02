package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.RaniAuthManager
import com.example.auth.toUserProfile
import com.example.engine.CommandCentreStateMapper
import com.example.service.RaniFloatingBarService
import com.example.ui.NavDestination
import com.example.ui.RaniViewModel
import com.example.ui.screens.CommandCentreScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

/**
 * Modular route wrapper for Command Centre keeping MainActivity compact,
 * syncing real status from Big Rani only while visible (battery friendly),
 * wiring inline Firebase Auth Email/Password login & sign-out,
 * and preserving active live call & mic continuity across screen switches.
 */
@Composable
fun CommandCentreRoute(
    viewModel: RaniViewModel,
    onOpenSettings: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val teamState by viewModel.teamTalkState.collectAsStateWithLifecycle()
    val bigRaniState by viewModel.commandCentreBigRaniState.collectAsStateWithLifecycle()
    val syncEvents by viewModel.commandCentreSyncEvents.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentCollectiveLogs.collectAsStateWithLifecycle()
    val memoryState by viewModel.collectiveMemoryEngine.state.collectAsStateWithLifecycle()
    val activeWorkflow by viewModel.activeWorkflow.collectAsStateWithLifecycle()
    val raniTasks by viewModel.raniTasks.collectAsStateWithLifecycle()
    val automationTasks by viewModel.automationTasks.collectAsStateWithLifecycle()
    val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isStreamingAudio by viewModel.isStreamingAudio.collectAsStateWithLifecycle()
    val openLoginRequested by viewModel.openCommandCentreLoginForm.collectAsStateWithLifecycle()
    val isFloatingBarRunning by RaniFloatingBarService.isRunning.collectAsStateWithLifecycle()
    var hasOverlayPermission by remember { mutableStateOf(RaniFloatingBarService.canDrawOverlays(context)) }

    // Observe Firebase Auth directly so Command Center accurately reflects signed_in/signed_out
    // for Live Audio & Firestore persistence across app restarts.
    val firebaseAuthUser by RaniAuthManager.observeAuthUser()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser?.toUserProfile())
    var isLoginFormVisible by remember { mutableStateOf(false) }
    var isAuthSubmitting by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openLoginRequested) {
        if (openLoginRequested) {
            isLoginFormVisible = true
            authError = null
            viewModel.consumeCommandCentreLoginForm()
        }
    }

    // Poll existing Big Rani endpoints while Command Centre is visible only.
    LaunchedEffect(Unit) {
        viewModel.syncCommandCentreFromBigRani(userInitiated = false)
        while (true) {
            delay(8_000L)
            viewModel.syncCommandCentreFromBigRani(userInitiated = false)
        }
    }

    val snapshot = remember(
        bigRaniState,
        memoryState,
        teamState,
        activeWorkflow,
        raniTasks,
        automationTasks,
        recentLogs,
        syncEvents,
        isLiveCallActive,
        isSpeaking,
        isStreamingAudio
    ) {
        CommandCentreStateMapper.buildSnapshot(
            bigRani = bigRaniState,
            memoryState = memoryState,
            teamState = teamState,
            workflow = activeWorkflow,
            raniTasks = raniTasks,
            automationTasks = automationTasks,
            recentLogs = recentLogs,
            syncEvents = syncEvents,
            isLiveCallActive = isLiveCallActive,
            isSpeaking = isSpeaking,
            isListening = isStreamingAudio
        )
    }

    CommandCentreScreen(
        snapshot = snapshot,
        teamState = teamState,
        isLiveCallActive = isLiveCallActive,
        hasOverlayPermission = hasOverlayPermission,
        isFloatingBarRunning = isFloatingBarRunning,
        authUser = firebaseAuthUser,
        isLoginFormVisible = isLoginFormVisible,
        isAuthSubmitting = isAuthSubmitting,
        authError = authError,
        onToggleLoginForm = { show ->
            isLoginFormVisible = show
            if (!show) authError = null
        },
        onSignInEmailPassword = { email, password ->
            isAuthSubmitting = true
            authError = null
            RaniAuthManager.signInWithFirebaseEmailPassword(
                context = context,
                email = email,
                password = password,
                scope = coroutineScope,
                onAuthSuccess = { user ->
                    isAuthSubmitting = false
                    isLoginFormVisible = false
                    authError = null
                    viewModel.markOnboardingBypassComplete()
                    onStatusMessage("Signed in as ${user.email ?: user.displayName}. Ab Live Call shuru kar sakte hain.")
                },
                onError = { msg ->
                    isAuthSubmitting = false
                    authError = msg
                },
                onBackendSyncWarning = { warning ->
                    onStatusMessage(warning)
                }
            )
        },
        onSignOut = {
            isAuthSubmitting = true
            authError = null
            RaniAuthManager.signOut(context, coroutineScope) {
                isAuthSubmitting = false
                isLoginFormVisible = true
                onStatusMessage("Signed out. Dobara Sign In karne ke liye Email/Password daalein.")
            }
        },
        onAuthStatusMessage = onStatusMessage,
        onSyncBigRani = { viewModel.syncCommandCentreFromBigRani(userInitiated = true) },
        onOpenVoiceChat = { viewModel.navigateTo(NavDestination.VOICE) },
        onOpenMemory = {
            viewModel.runCollectiveMemoryCheck()
            viewModel.syncCommandCentreFromBigRani(userInitiated = true)
            viewModel.navigateTo(NavDestination.AGENTS)
        },
        onRunServerCheckTeam = { viewModel.runTeamServerCheck() },
        onRunAllEnginesTest = { viewModel.runTeamTestAllEngines() },
        onSimulateCrashRepair = { viewModel.runTeamAutoRepairDemo() },
        onToggleFloatingBar = {
            hasOverlayPermission = RaniFloatingBarService.canDrawOverlays(context)
            when {
                !hasOverlayPermission -> {
                    if (!RaniFloatingBarService.hasAskedOverlayPermissionOnce(context) || Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        RaniFloatingBarService.markOverlayPermissionAsked(context)
                        try {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                            context.startActivity(intent)
                            onStatusMessage("Allow draw-over-other-apps once to enable the low-battery floating bar.")
                        } catch (_: Exception) {
                            onStatusMessage("Overlay settings unavailable on this device.")
                        }
                    }
                }
                isFloatingBarRunning -> {
                    RaniFloatingBarService.stop(context)
                    onStatusMessage("Floating command bar hidden.")
                }
                else -> {
                    val started = RaniFloatingBarService.start(context)
                    onStatusMessage(if (started) "Low-battery floating command bar started." else "Could not start floating bar.")
                }
            }
        },
        onApproveBigAction = { approved -> viewModel.resolveTeamBigAction(approved) }
    )
}
