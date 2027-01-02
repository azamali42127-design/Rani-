package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

data class AppCheckInitStatus(
    val mode: String = "UNINITIALIZED",
    val projectId: String = "",
    val hasIntentDebugSecret: Boolean = false,
    val initError: String? = null
)

object AppCheckDiagnostics {
    @Volatile
    var status: AppCheckInitStatus = AppCheckInitStatus()
        internal set

    /**
     * Device-local App Check debug allowlist UUID (populated strictly in BuildConfig.DEBUG builds
     * so the owner can register this debug device inside Firebase Console -> App Check).
     * Never populated in release builds and never holds an App Check JWT response token.
     */
    @Volatile
    var debugTokenForConsole: String? = null
        internal set

    fun formatSummary(): String {
        val s = status
        val proj = s.projectId.ifBlank { "unknown" }
        val errPart = s.initError?.let { ", initError=$it" }.orEmpty()
        return "project=$proj, appCheckMode=${s.mode}, intentDebugSecret=${s.hasIntentDebugSecret}$errPart"
    }
}

/**
 * Configures Firebase App Check before any UI, ViewModel, or Firebase AI Logic call.
 * - Debug builds use DebugAppCheckProviderFactory, persist any launch Intent extra or generated
 *   device debug UUID synchronously with commit(), and log the allowlist token to Logcat.
 * - Release builds use PlayIntegrityAppCheckProviderFactory for Android attestation.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        val projectId = runCatching { app.options.projectId.orEmpty() }.getOrDefault("")

        if (BuildConfig.DEBUG) {
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val hasIntentSecret = !intentDebugToken.isNullOrEmpty()
            val persistenceKey = app.persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )

            val activeDebugSecret: String = when {
                !intentDebugToken.isNullOrEmpty() -> {
                    // Synchronous commit() guarantees DebugAppCheckProviderFactory reads it immediately.
                    prefs.edit().putString(DEBUG_SECRET_KEY, intentDebugToken).commit()
                    intentDebugToken
                }
                else -> {
                    val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()
                    if (!existing.isNullOrEmpty()) {
                        existing
                    } else {
                        val generated = UUID.randomUUID().toString()
                        prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
                        generated
                    }
                }
            }

            AppCheckDiagnostics.debugTokenForConsole = activeDebugSecret
            Log.i(
                TAG,
                "App Check DEBUG token (add in Firebase Console -> App Check -> Apps -> Manage debug tokens for project=$projectId): $activeDebugSecret"
            )

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppCheckDiagnostics.status = AppCheckInitStatus(
                mode = "DEBUG",
                projectId = projectId,
                hasIntentDebugSecret = hasIntentSecret
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed for project=$projectId.")
        } else {
            AppCheckDiagnostics.debugTokenForConsole = null
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            AppCheckDiagnostics.status = AppCheckInitStatus(
                mode = "PLAY_INTEGRITY",
                projectId = projectId,
                hasIntentDebugSecret = false
            )
            Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed for project=$projectId.")
        }
    } catch (e: Exception) {
        AppCheckDiagnostics.status = AppCheckDiagnostics.status.copy(
            mode = "ERROR",
            initError = e.localizedMessage ?: e.javaClass.simpleName
        )
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
