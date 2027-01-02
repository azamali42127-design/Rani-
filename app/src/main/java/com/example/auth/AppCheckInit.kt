package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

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

    fun formatSummary(): String {
        val s = status
        val proj = s.projectId.ifBlank { "unknown" }
        val errPart = s.initError?.let { ", initError=$it" }.orEmpty()
        return "project=$proj, appCheckMode=${s.mode}, intentDebugSecret=${s.hasIntentDebugSecret}$errPart"
    }
}

/**
 * Configures Firebase App Check before any UI, ViewModel, or Firebase AI Logic call.
 * Uses synchronous commit() in debug builds so the debug token is persisted before
 * DebugAppCheckProviderFactory reads SharedPreferences.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val projectId = runCatching {
            FirebaseApp.getInstance().options.projectId.orEmpty()
        }.getOrDefault("")

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val hasIntentSecret = !debugToken.isNullOrEmpty()

            if (hasIntentSecret) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(
                    TAG,
                    "No FIREBASE_APPCHECK_DEBUG_TOKEN Intent extra found for project=$projectId. " +
                        "Unregistered debug UUIDs fail App Check attestation if enforcement is enabled."
                )
            }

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
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    AppCheckDiagnostics.status = AppCheckInitStatus(
                        mode = "RECAPTCHA",
                        projectId = projectId,
                        hasIntentDebugSecret = false
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for project=$projectId.")
                } else {
                    AppCheckDiagnostics.status = AppCheckInitStatus(
                        mode = "MISSING_SITE_KEY",
                        projectId = projectId,
                        initError = "recaptcha_site_key is blank"
                    )
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                AppCheckDiagnostics.status = AppCheckInitStatus(
                    mode = "MISSING_SITE_KEY",
                    projectId = projectId,
                    initError = "recaptcha_site_key resource not found"
                )
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        AppCheckDiagnostics.status = AppCheckDiagnostics.status.copy(
            mode = "ERROR",
            initError = e.localizedMessage ?: e.javaClass.simpleName
        )
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
