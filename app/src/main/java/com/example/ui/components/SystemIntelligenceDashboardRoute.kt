package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
