package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.RaniViewModel

/**
 * Self-contained route wrapper for the 23rd Security Engine tab so RaniAgentsHubRoute
 * stays well under the JVM 64 KB method bytecode limit.
 */
@Composable
fun SecurityEngineRoute(viewModel: RaniViewModel) {
    val securityEngineState by viewModel.securityEngineState.collectAsStateWithLifecycle()
    val securityOtpPreview by viewModel.securityOtpPreview.collectAsStateWithLifecycle()
    val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()

    SecurityEnginePanel(
        state = securityEngineState,
        isLiveCallActive = isLiveCallActive,
        lastDeliveredOtpPreview = securityOtpPreview,
        onEnrollOwnerVoice = { viewModel.enrollSecurityOwnerVoice() },
        onVerifyVoiceAction = { act, isBig, confirmed ->
            viewModel.verifySecurityVoiceAction(act, isBig, confirmed)
        },
        onSetupCredentials = { u, p -> viewModel.setupSecurityCredentials(u, p) },
        onBeginLogin = { u, p -> viewModel.beginSecurityLogin(u, p) },
        onVerifyOtp = { otp -> viewModel.verifySecurityOtp(otp) },
        onReportUnknownAccess = { actor, dev, tgt, act ->
            viewModel.reportSecurityUnknownAccess(actor, dev, tgt, act)
        },
        onHandleServerIncident = { srv, desc, kind ->
            viewModel.handleSecurityServerIncident(srv, desc, kind)
        },
        onReleaseServerLockdown = { srv, confirmed ->
            viewModel.releaseSecurityServerLockdown(srv, confirmed)
        },
        onPutToSleep = { viewModel.putSecurityEngineToSleep() },
        onReadAloud = { txt -> viewModel.readSecurityResultAloud(txt) }
    )
}
