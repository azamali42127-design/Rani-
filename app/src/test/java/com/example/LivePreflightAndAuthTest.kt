package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AppCheckDiagnostics
import com.example.auth.AuthInputValidator
import com.example.data.RaniLanguage
import com.example.engine.EngineErrorAdvisor
import com.example.network.RaniNetworkMonitor
import com.example.service.AppCheckPreflightResult
import com.example.service.LiveStreamState
import com.example.service.RaniLiveStreamManager
import com.google.firebase.ai.type.FunctionResponsePart
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LivePreflightAndAuthTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun grantMicPermission() {
        val app = context as android.app.Application
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
    }

    private fun enableInternet() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun authErrorFormatterExplainsWrongPasswordAndInvalidCredentials() {
        assertTrue(
            AuthInputValidator.formatAuthError("ERROR_WRONG_PASSWORD The password is invalid", "Email/Password")
                .contains("Galat password", ignoreCase = true)
        )
        assertTrue(
            AuthInputValidator.formatAuthError("INVALID_LOGIN_CREDENTIALS", "Email/Password")
                .contains("Email ya password galat hai", ignoreCase = true)
        )
        assertTrue(
            AuthInputValidator.formatAuthError("ERROR_USER_NOT_FOUND", "Email/Password")
                .contains("nahi mila", ignoreCase = true)
        )
        assertTrue(
            AuthInputValidator.formatAuthError("ERROR_INVALID_EMAIL", "Email/Password")
                .contains("format", ignoreCase = true)
        )
        assertTrue(
            AuthInputValidator.formatAuthError("NETWORK_REQUEST_FAILED", "Email/Password")
                .contains("Internet", ignoreCase = true)
        )
    }

    @Test
    fun liveStreamBlocksImmediatelyWhenFirebaseUserSignedOut() = runBlocking {
        grantMicPermission()
        var capturedError = ""
        var capturedStage = ""
        var appCheckCalled = false

        val manager = RaniLiveStreamManager(
            context = context,
            networkMonitor = RaniNetworkMonitor(context),
            onTurnPersisted = { _, _ -> },
            onExecuteToolCall = { FunctionResponsePart(it.name, kotlinx.serialization.json.buildJsonObject {}) },
            onQuotaError = {},
            onLiveError = { raw, stage ->
                capturedError = raw
                capturedStage = stage
            },
            isFirebaseSignedInProvider = { false },
            appCheckTokenPreflightProvider = {
                appCheckCalled = true
                AppCheckPreflightResult(ok = true, detail = "appCheckToken=OK")
            }
        )

        manager.startContinuousStream()
        var waited = 0
        while (capturedStage.isBlank() && waited < 40) {
            delay(50L)
            waited++
        }

        assertEquals("AUTH_REQUIRED", capturedStage)
        assertEquals(LiveStreamState.ERROR, manager.connectionState.value)
        assertFalse(appCheckCalled)
        assertTrue(capturedError.contains("auth=signed_out"))
        assertTrue(capturedError.contains("Command Center"))
        assertFalse(capturedError.contains("Channel was closed by the server"))
        manager.release()
    }

    @Test
    fun liveStreamFailsFastWithClearAppCheckErrorInsteadOfChannelClosed() = runBlocking {
        grantMicPermission()
        enableInternet()
        val originalToken = AppCheckDiagnostics.debugTokenForConsole
        AppCheckDiagnostics.debugTokenForConsole = "11111111-2222-3333-4444-555555555555"
        try {
            var capturedError = ""
            var capturedStage = ""
            var attempts = 0

            val manager = RaniLiveStreamManager(
                context = context,
                networkMonitor = RaniNetworkMonitor(context),
                onTurnPersisted = { _, _ -> },
                onExecuteToolCall = { FunctionResponsePart(it.name, kotlinx.serialization.json.buildJsonObject {}) },
                onQuotaError = {},
                onLiveError = { raw, stage ->
                    capturedError = raw
                    capturedStage = stage
                },
                isFirebaseSignedInProvider = { true },
                appCheckTokenPreflightProvider = {
                    attempts += 1
                    AppCheckPreflightResult(
                        ok = false,
                        detail = "appCheckToken=ERROR(Error returned from API. code: 403 body: App attestation failed.), firebaseProject=secret-quest-jv85f"
                    )
                }
            )

            manager.startContinuousStream()
            var waited = 0
            while (capturedStage.isBlank() && waited < 40) {
                delay(50L)
                waited++
            }

            assertEquals("APP_CHECK_FAILED", capturedStage)
            assertEquals(1, attempts)
            assertEquals(LiveStreamState.ERROR, manager.connectionState.value)
            assertTrue(capturedError.contains("Firebase App Check fail hua"))
            assertTrue(capturedError.contains("403"))
            assertTrue(capturedError.contains("App attestation failed"))
            assertTrue(capturedError.contains("secret-quest-jv85f"))
            assertTrue(capturedError.contains("11111111-2222-3333-4444-555555555555"))
            assertFalse(capturedError.contains("Channel was closed by the server"))
            manager.release()
        } finally {
            AppCheckDiagnostics.debugTokenForConsole = originalToken
        }
    }

    @Test
    fun errorAdvisorCategorizesAuthRequiredAndAppCheckFailedClearly() {
        val authDiag = EngineErrorAdvisor.diagnose(
            engineId = "gemini_live",
            rawError = "Live call blocked: auth=signed_out",
            language = RaniLanguage.ENGLISH,
            stage = "AUTH_REQUIRED"
        )
        assertEquals("AUTH REQUIRED", authDiag.errorCodeBadge)
        assertTrue(authDiag.easySolution.contains("Command Center"))

        val appCheckDiag = EngineErrorAdvisor.diagnose(
            engineId = "gemini_live",
            rawError = "appCheckToken=ERROR(403 App attestation failed)",
            language = RaniLanguage.ENGLISH,
            stage = "APP_CHECK_FAILED"
        )
        assertEquals("APP CHECK 403", appCheckDiag.errorCodeBadge)
        assertTrue(appCheckDiag.easySolution.contains("Manage debug tokens"))
    }
}
