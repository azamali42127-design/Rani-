package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.RaniViewModel

/**
 * Lightweight route wrapper so System Intelligence Dashboard stays modular
 * and does not enlarge RaniAgentsHubRoute bytecode.
 */
@Composable
fun SystemIntelligenceDashboardRoute(viewModel: RaniViewModel) {
    val state by viewModel.systemIntelligenceState.collectAsStateWithLifecycle()
    val threeServerState by viewModel.threeServerState.collectAsStateWithLifecycle()
    val learningState by viewModel.masterMindLearningState.collectAsStateWithLifecycle()
    val selfDiagnosticState by viewModel.selfDiagnosticState.collectAsStateWithLifecycle()
    val collectiveMemoryState by viewModel.collectiveMemoryState.collectAsStateWithLifecycle()
    val extendedRegistryState by viewModel.extendedRegistryState.collectAsStateWithLifecycle()
    val websiteWatcherState by viewModel.websiteWatcherState.collectAsStateWithLifecycle()
    val dailyReportState by viewModel.dailyReportState.collectAsStateWithLifecycle()
    val railwayIntegrationState by viewModel.railwayIntegrationState.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RailwayIntegrationPanel(
            state = railwayIntegrationState,
            onRunDiagnostics = { viewModel.runRailway14EngineDiagnostics() },
            onSyncMemory = { viewModel.syncRailwaySharedMemory() },
            onOpenWhatsAppWeb = { viewModel.openWhatsAppWebSafely() }
        )

        ExtendedEnginesPanel(
            registryState = extendedRegistryState,
            watcherState = websiteWatcherState,
            dailyReportState = dailyReportState,
            onRunRealChecks = { viewModel.runExtendedEnginesRealChecks() },
            onAutoRouteCommand = { cmd -> viewModel.autoRouteExtendedCommand(cmd) },
            onAddWatcherUrl = { url -> viewModel.addWatcherUrl(url) },
            onRemoveWatcherUrl = { url -> viewModel.removeWatcherUrl(url) },
            onCheckWatcherUrlsNow = { viewModel.checkWatcherUrlsNow() },
            onGenerateDailyReport = { viewModel.generateDailyReportNow() }
        )

        SystemIntelligenceDashboardCard(
            state = state,
            onProbeAllServers = { viewModel.probeAllIntelligenceServers() },
            onSaveSixthServerUrl = { url -> viewModel.saveSixthIntelligenceServer(url) },
            onReadUpdateReport = { viewModel.readSmartUpdateReportAloud() },
            threeServerState = threeServerState,
            learningState = learningState,
            onCheckThreeServers = { viewModel.checkThreeServers() },
            onUpdateThreeServerUrl = { role, url -> viewModel.updateThreeServerUrl(role, url) },
            onToggleLearningPermission = { enabled -> viewModel.setLearningPermission(enabled) },
            onApproveLearnedEntry = { id -> viewModel.approveLearnedEntry(id) },
            onDeleteLearnedEntry = { id -> viewModel.deleteLearnedEntry(id) },
            onClearLearnedEntries = { viewModel.clearLearnedEntries() },
            onAddLearningPreference = { text -> viewModel.proposeLearningPreference(text) },
            onBuildReasoningPlan = { prompt -> viewModel.buildReasoningPlanFor(prompt) },
            selfDiagnosticState = selfDiagnosticState,
            onRunSelfDiagnostic = { viewModel.runSelfDiagnostic() },
            collectiveMemoryState = collectiveMemoryState,
            onRunCollectiveMemoryCheck = { viewModel.runCollectiveMemoryCheck() },
            onConsolidateCollectiveMemory = { viewModel.consolidateCollectiveMemory() },
            onResolveCollectiveConflict = { id, accept -> viewModel.resolveCollectiveConflict(id, accept) }
        )
    }
}
