package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.RaniViewModel

/**
 * Lightweight route wrapper for Auto Run so RaniAgentsHubRoute stays small and fast.
 */
@Composable
fun AutoRunRoute(viewModel: RaniViewModel) {
    val autoRunState by viewModel.autoRunState.collectAsStateWithLifecycle()
    val previewBitmap by viewModel.autoRunPreviewBitmap.collectAsStateWithLifecycle()
    val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()

    AutoRunCard(
        state = autoRunState,
        previewBitmap = previewBitmap,
        isLiveCallActive = isLiveCallActive,
        onStartAutoRun = { cmd -> viewModel.startAutoRun(cmd) },
        onConfirmBigAction = { viewModel.confirmPendingAutoRun() },
        onCancelBigAction = { viewModel.cancelPendingAutoRun() },
        onReadSummaryAloud = { summary -> viewModel.readAutoRunSummaryAloud(summary) }
    )
}
