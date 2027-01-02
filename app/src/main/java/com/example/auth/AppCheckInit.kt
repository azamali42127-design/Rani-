package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp

private const val TAG = "AppCheckInit"

private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

data class AppCheckInitStatus(
    val mode: String = "DISABLED",
    val projectId: String = "",
    val hasIntentDebugSecret: Boolean = false,
    val initError: String? = null
)

object AppCheckDiagnostics {
    @Volatile
    var status: AppCheckInitStatus = AppCheckInitStatus()
        internal set

    /**
     * Kept for backwards compatibility with the optional Command Center card/copy helper.
     * No App Check provider is installed and no App Check token is required.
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
 * Ensures FirebaseApp is initialized for Auth/AI without enabling Firebase App Check
 * in either debug or release builds. No App Check provider factory is installed and
 * no App Check token is requested or required at runtime.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        val projectId = runCatching { app.options.projectId.orEmpty() }.getOrDefault("")

        // Read any previously saved local debug UUID only so the optional Command Center copy helper
        // remains intact without installing or requiring Firebase App Check.
        val existingDebugSecret = runCatching {
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                Context.MODE_PRIVATE
            )
            prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()

        AppCheckDiagnostics.debugTokenForConsole = existingDebugSecret
        AppCheckDiagnostics.status = AppCheckInitStatus(
            mode = "DISABLED",
            projectId = projectId,
            hasIntentDebugSecret = false
        )
        Log.i(TAG, "Firebase App Check is disabled for project=$projectId (debug & release).")
    } catch (e: Exception) {
        AppCheckDiagnostics.status = AppCheckDiagnostics.status.copy(
            mode = "DISABLED",
            initError = e.localizedMessage ?: e.javaClass.simpleName
        )
        Log.e(TAG, "FirebaseApp init check failed while App Check is disabled", e)
    }
}
