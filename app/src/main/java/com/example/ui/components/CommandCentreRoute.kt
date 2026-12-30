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
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.CommandCentreStateMapper
import com.example.service.RaniFloatingBarService
import com.example.ui.NavDestination
import com.example.ui.RaniViewModel
import com.example.ui.screens.CommandCentreScreen
import kotlinx.coroutines.delay

/**
 * Modular route wrapper for Command Centre keeping MainActivity compact,
 * syncing real status from Big Rani only while visible (battery friendly),
 * and preserving active live call & mic continuity across screen switches.
 */
@Composable
fun CommandCentreRoute(
    viewModel: RaniViewModel,
    onOpenSettings: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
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
    val isFloatingBarRunning by RaniFloatingBarService.isRunning.collectAsStateWithLifecycle()
    var hasOverlayPermission by remember { mutableStateOf(RaniFloatingBarService.canDrawOverlays(context)) }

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
