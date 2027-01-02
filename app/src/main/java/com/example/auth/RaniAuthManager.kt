package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.network.RaniFlyBackendClient
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val TAG = "Auth"
private const val PREF_AUTH_NAME = "rani_auth_prefs"
private const val KEY_PENDING_EMAIL = "pending_email_for_link"
private const val KEY_BACKEND_BASE_URL = "backend_base_url"
private const val KEY_SECONDARY_BACKEND_BASE_URL = "secondary_backend_base_url"
private const val KEY_MIGRATED_BARI_RANI_RAILWAY = "migrated_bari_rani_railway_v1"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseUser.toUserProfile(): AuthUserProfile {
    val provider = when {
        providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } -> "Google"
        providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID } -> "Mobile"
        !email.isNullOrBlank() -> "Email"
        else -> "Firebase"
    }
    val bestName = displayName?.takeIf { it.isNotBlank() }
        ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
        ?: phoneNumber?.takeIf { it.isNotBlank() }
        ?: "Rani AI User"

    return AuthUserProfile(
        uid = uid,
        displayName = bestName,
        email = email,
        phoneNumber = phoneNumber,
        providerLabel = provider
    )
}

sealed interface FirebaseBackendExchangeResult {
    data class Exchanged(val session: SsoSessionState) : FirebaseBackendExchangeResult
    data class BackendUnavailable(val httpCode: Int, val message: String) : FirebaseBackendExchangeResult
}

object RaniAuthManager {
    const val TARGET_FIREBASE_PROJECT_ID = "secret-quest-jv85f"

    fun getConfiguredFirebaseProjectId(context: Context): String = try {
        context.getString(R.string.project_id).trim()
    } catch (_: Exception) {
        ""
    }

    internal fun resolveFirebaseActionCodeUrl(projectId: String): String {
        val safeId = projectId.trim().ifBlank { TARGET_FIREBASE_PROJECT_ID }
        return "https://$safeId.firebaseapp.com/auth"
    }

    private fun buildExchangeWarning(httpCode: Int, rawMessage: String, configuredProjectId: String): String {
        val safeMsg = RaniFlyBackendClient.redactSensitiveTokens(rawMessage).take(140)
        val projectNote = if (configuredProjectId.isNotBlank() && configuredProjectId != TARGET_FIREBASE_PROJECT_ID) {
            " (APK google-services.json uses $configuredProjectId instead of $TARGET_FIREBASE_PROJECT_ID)"
        } else {
            ""
        }
        return when (httpCode) {
            404 -> "Google signed in via Firebase, but Railway /api/auth/firebase returned HTTP 404 (route not deployed yet)$projectNote."
            401 -> "Google signed in via Firebase, but Railway /api/auth/firebase rejected the token (HTTP 401)$projectNote."
            else -> "Google signed in via Firebase, but Railway session exchange failed (HTTP $httpCode: $safeMsg)$projectNote."
        }
    }

    fun observeAuthUser(auth: FirebaseAuth = Firebase.auth): Flow<AuthUserProfile?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.toUserProfile())
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.toUserProfile())
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun getPendingEmail(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREF_AUTH_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PENDING_EMAIL, "").orEmpty()
    }

    private fun savePendingEmail(context: Context, email: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_AUTH_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (email.isNullOrBlank()) remove(KEY_PENDING_EMAIL) else putString(KEY_PENDING_EMAIL, email.trim())
        }.apply()
    }

    private fun migrateToBariRaniRailwayIfNeeded(prefs: android.content.SharedPreferences) {
        if (prefs.getBoolean(KEY_MIGRATED_BARI_RANI_RAILWAY, false)) return
        val existingPrimary = prefs.getString(KEY_BACKEND_BASE_URL, "").orEmpty()
        val existingSecondary = prefs.getString(KEY_SECONDARY_BACKEND_BASE_URL, "").orEmpty()
        val editor = prefs.edit().putBoolean(KEY_MIGRATED_BARI_RANI_RAILWAY, true)
        if (existingPrimary.isBlank() || existingPrimary.equals(RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL, ignoreCase = true)) {
            editor.putString(KEY_BACKEND_BASE_URL, RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL)
        }
        if (existingSecondary.isBlank()) {
            editor.putString(KEY_SECONDARY_BACKEND_BASE_URL, RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL)
        }
        editor.apply()
    }

    fun getBackendBaseUrl(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREF_AUTH_NAME, Context.MODE_PRIVATE)
        migrateToBariRaniRailwayIfNeeded(prefs)
        val stored = prefs.getString(KEY_BACKEND_BASE_URL, RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL).orEmpty()
        return RaniFlyBackendClient.validateHttpsBaseUrl(stored) ?: RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL
    }

    fun setBackendBaseUrl(context: Context, rawUrl: String): Boolean {
        val valid = RaniFlyBackendClient.validateHttpsBaseUrl(rawUrl) ?: return false
        val prefs = context.applicationContext.getSharedPreferences(PREF_AUTH_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_MIGRATED_BARI_RANI_RAILWAY, true)
            .putString(KEY_BACKEND_BASE_URL, valid)
            .apply()
        return true
    }

    fun getSecondaryBackendBaseUrl(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREF_AUTH_NAME, Context.MODE_PRIVATE)
        migrateToBariRaniRailwayIfNeeded(prefs)
        val stored = prefs.getString(
            KEY_SECONDARY_BACKEND_BASE_URL,
            RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL
        ).orEmpty()
        return if (stored.isBlank()) {
            RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL
        } else {
            RaniFlyBackendClient.validateHttpsBaseUrl(stored)
                ?: RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL
        }
    }

    fun setSecondaryBackendBaseUrl(context: Context, rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        val prefs = context.applicationContext.getSharedPreferences(PREF_AUTH_NAME, Context.MODE_PRIVATE)
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_SECONDARY_BACKEND_BASE_URL).apply()
            return true
        }
        val valid = RaniFlyBackendClient.validateHttpsBaseUrl(trimmed) ?: return false
        prefs.edit().putString(KEY_SECONDARY_BACKEND_BASE_URL, valid).apply()
        return true
    }

    fun hasActiveOrSsoSession(context: Context): Boolean {
        if (Firebase.auth.currentUser != null) return true
        return RaniSsoSessionStore.hasValidSsoSession(context)
    }

    fun sendBackendOtp(
        context: Context,
        identifier: String,
        channel: String,
        countryDialCode: String = "+92",
        scope: CoroutineScope,
        onSent: (normalizedIdentifier: String, message: String) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanChannel = if (channel.equals("email", ignoreCase = true)) "email" else "sms"
        val normalizedId = if (cleanChannel == "sms") {
            val e164 = AuthInputValidator.normalizePhoneToE164(identifier, countryDialCode)
            if (!AuthInputValidator.isValidE164Phone(e164)) {
                onError("Enter a valid mobile number with country code (e.g. +923001234567).")
                return
            }
            e164
        } else {
            val email = identifier.trim()
            if (!AuthInputValidator.isValidEmail(email)) {
                onError("Please enter a valid email address.")
                return
            }
            email
        }

        val baseUrl = getBackendBaseUrl(context)
        scope.launch {
            when (val res = RaniFlyBackendClient.sendOtp(baseUrl = baseUrl, identifier = normalizedId, channel = cleanChannel)) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    onSent(normalizedId, res.data.message)
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    onError(res.message)
                }
            }
        }
    }

    fun verifyBackendOtp(
        context: Context,
        identifier: String,
        otpCode: String,
        channel: String,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanDigits = otpCode.filter { it.isDigit() }
        if (cleanDigits.length != 6) {
            onError("Please enter the 6-digit OTP code.")
            return
        }
        val baseUrl = getBackendBaseUrl(context)
        scope.launch {
            when (val res = RaniFlyBackendClient.verifyOtp(
                baseUrl = baseUrl,
                identifier = identifier,
                otpCode = cleanDigits,
                channel = channel
            )) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val tokenData = res.data
                    val session = SsoSessionState(
                        uid = tokenData.uid,
                        identifier = tokenData.identifier.ifBlank { identifier },
                        displayName = tokenData.displayName.ifBlank { "Rani AI User" },
                        providerLabel = if (channel.equals("email", true)) "Email OTP" else "Mobile OTP",
                        jwtToken = tokenData.jwtToken,
                        refreshToken = tokenData.refreshToken,
                        verifiedAtMs = System.currentTimeMillis(),
                        isOnboardingComplete = true,
                        skipExtraScreens = true,
                        syncedFromCompanion = false
                    )
                    RaniSsoSessionStore.saveVerifiedSession(context, session)
                    RaniSsoSessionStore.pushToCompanionApps(context, session)
                    onAuthSuccess(
                        AuthUserProfile(
                            uid = session.uid,
                            displayName = session.displayName,
                            email = session.identifier.takeIf { it.contains("@") },
                            phoneNumber = session.identifier.takeIf { !it.contains("@") && it.isNotBlank() },
                            providerLabel = session.providerLabel
                        )
                    )
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    onError(res.message)
                }
            }
        }
    }

    /**
     * Authenticates with Big Rani's Railway backend (`POST /api/auth/login`) using email & password,
     * and securely persists the returned session token in Android Keystore storage.
     */
    fun signInWithBackendEmailPassword(
        context: Context,
        email: String,
        password: String,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim()
        if (!AuthInputValidator.isValidEmail(cleanEmail)) {
            onError("Please enter a valid email address.")
            return
        }
        if (password.isBlank()) {
            onError("Please enter your password.")
            return
        }
        val baseUrl = getBackendBaseUrl(context)
        scope.launch {
            when (val res = RaniFlyBackendClient.loginWithEmailPassword(
                baseUrl = baseUrl,
                email = cleanEmail,
                password = password
            )) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val tokenData = res.data
                    val session = SsoSessionState(
                        uid = tokenData.uid,
                        identifier = tokenData.identifier.ifBlank { cleanEmail },
                        displayName = tokenData.displayName.ifBlank { cleanEmail.substringBefore("@") },
                        providerLabel = "Email Password",
                        jwtToken = tokenData.jwtToken,
                        refreshToken = tokenData.refreshToken,
                        verifiedAtMs = System.currentTimeMillis(),
                        isOnboardingComplete = true,
                        skipExtraScreens = true,
                        syncedFromCompanion = false
                    )
                    RaniSsoSessionStore.saveVerifiedSession(context, session)
                    RaniSsoSessionStore.pushToCompanionApps(context, session)
                    onAuthSuccess(
                        AuthUserProfile(
                            uid = session.uid,
                            displayName = session.displayName,
                            email = session.identifier.takeIf { it.contains("@") } ?: cleanEmail,
                            phoneNumber = null,
                            providerLabel = session.providerLabel
                        )
                    )
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    onError(RaniFlyBackendClient.redactSensitiveTokens(res.message))
                }
            }
        }
    }

    /**
     * Authenticates directly with Firebase Authentication (`signInWithEmailAndPassword`)
     * so `FirebaseAuth.getInstance().currentUser` becomes signed_in and persists automatically
     * across app restarts. Also attempts Railway session exchange in the background without
     * blocking Firebase sign-in success.
     */
    fun signInWithFirebaseEmailPassword(
        context: Context,
        email: String,
        password: String,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit,
        onError: (String) -> Unit,
        onBackendSyncWarning: ((String) -> Unit)? = null
    ) {
        val cleanEmail = email.trim()
        if (!AuthInputValidator.isValidEmail(cleanEmail)) {
            onError("Please enter a valid email address.")
            return
        }
        if (password.isBlank()) {
            onError("Please enter your password.")
            return
        }
        scope.launch {
            try {
                val result = Firebase.auth
                    .signInWithEmailAndPassword(cleanEmail, password)
                    .await()
                val firebaseUser = result.user
                val user = firebaseUser?.toUserProfile()
                if (firebaseUser != null && user != null) {
                    val exchange = runCatching {
                        persistSsoForFirebaseUser(context, firebaseUser, "Email")
                    }.getOrNull()
                    if (exchange is FirebaseBackendExchangeResult.BackendUnavailable) {
                        onBackendSyncWarning?.invoke(exchange.message)
                    }
                    onAuthSuccess(user)
                } else {
                    onError("Sign in completed without a Firebase user profile.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase email/password sign-in failed", e)
                val raw = buildString {
                    if (e is com.google.firebase.auth.FirebaseAuthException) {
                        append(e.errorCode).append(" ")
                    }
                    append(e.localizedMessage ?: e.message ?: e.javaClass.simpleName)
                }
                onError(AuthInputValidator.formatAuthError(raw, "Email/Password"))
            }
        }
    }

    suspend fun verifyOrRefreshBackendSession(
        context: Context,
        timeoutMs: Int = RaniFlyBackendClient.DEFAULT_TIMEOUT_MS
    ): Pair<Boolean, String> {
        val existing = RaniSsoSessionStore.loadSession(context)
            ?: return false to "No saved session token yet — sign in via OTP first."
        val baseUrl = getBackendBaseUrl(context)
        return when (val verifyRes = RaniFlyBackendClient.verifySession(baseUrl, existing.jwtToken, timeoutMs)) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                if (verifyRes.data) {
                    true to "Token verified (${verifyRes.latencyMs} ms, HTTP ${verifyRes.httpCode})"
                } else {
                    tryRefreshStoredSession(context, baseUrl, existing, timeoutMs)
                }
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                if (verifyRes.httpCode == 401 && existing.refreshToken.isNotBlank()) {
                    tryRefreshStoredSession(context, baseUrl, existing, timeoutMs)
                } else {
                    false to verifyRes.message
                }
            }
        }
    }

    private suspend fun tryRefreshStoredSession(
        context: Context,
        baseUrl: String,
        existing: SsoSessionState,
        timeoutMs: Int
    ): Pair<Boolean, String> {
        if (existing.refreshToken.isBlank()) {
            return false to "Session expired and no refresh token available."
        }
        return when (val refreshRes = RaniFlyBackendClient.refreshSession(baseUrl, existing.refreshToken, timeoutMs)) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val updated = existing.copy(
                    jwtToken = refreshRes.data.jwtToken,
                    refreshToken = refreshRes.data.refreshToken.ifBlank { existing.refreshToken },
                    verifiedAtMs = System.currentTimeMillis(),
                    isOnboardingComplete = true,
                    skipExtraScreens = true
                )
                RaniSsoSessionStore.saveVerifiedSession(context, updated)
                RaniSsoSessionStore.pushToCompanionApps(context, updated)
                true to "Session refreshed (${refreshRes.latencyMs} ms)"
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                false to "Refresh failed: ${refreshRes.message}"
            }
        }
    }

    fun getCurrentUserOrSsoProfile(context: Context): AuthUserProfile? {
        Firebase.auth.currentUser?.let { return it.toUserProfile() }
        val sso = RaniSsoSessionStore.loadSession(context) ?: return null
        return AuthUserProfile(
            uid = sso.uid,
            displayName = sso.displayName.ifBlank { "Rani AI User" },
            email = sso.identifier.takeIf { it.contains("@") },
            phoneNumber = sso.identifier.takeIf { !it.contains("@") && it.isNotBlank() },
            providerLabel = if (sso.syncedFromCompanion) "${sso.providerLabel} (SSO)" else sso.providerLabel
        )
    }

    private suspend fun persistSsoForFirebaseUser(
        context: Context,
        firebaseUser: FirebaseUser,
        providerOverride: String? = null
    ): FirebaseBackendExchangeResult {
        val profile = firebaseUser.toUserProfile()
        val idToken = runCatching {
            firebaseUser.getIdToken(false).await()?.token
                ?.takeIf { it.isNotBlank() }
                ?: firebaseUser.getIdToken(true).await()?.token
        }.getOrNull().orEmpty()

        val configuredProjectId = getConfiguredFirebaseProjectId(context)
        if (idToken.isBlank()) {
            return FirebaseBackendExchangeResult.BackendUnavailable(
                httpCode = 0,
                message = buildExchangeWarning(0, "Unable to retrieve Firebase ID token.", configuredProjectId)
            )
        }

        val identifier = profile.phoneNumber?.takeIf { it.isNotBlank() }
            ?: profile.email?.takeIf { it.isNotBlank() }
            ?: profile.uid

        val baseUrl = getBackendBaseUrl(context)
        return when (val exchange = RaniFlyBackendClient.exchangeFirebaseIdToken(
            baseUrl = baseUrl,
            firebaseIdToken = idToken,
            fallbackIdentifier = identifier
        )) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val tokenData = exchange.data
                val session = SsoSessionState(
                    uid = tokenData.uid.ifBlank { profile.uid },
                    identifier = tokenData.identifier.ifBlank { identifier },
                    displayName = tokenData.displayName.ifBlank { profile.displayName },
                    providerLabel = providerOverride ?: profile.providerLabel,
                    jwtToken = tokenData.jwtToken,
                    refreshToken = tokenData.refreshToken,
                    verifiedAtMs = System.currentTimeMillis(),
                    isOnboardingComplete = true,
                    skipExtraScreens = true,
                    syncedFromCompanion = false
                )
                RaniSsoSessionStore.saveVerifiedSession(context, session)
                RaniSsoSessionStore.pushToCompanionApps(context, session)
                FirebaseBackendExchangeResult.Exchanged(session)
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                val warning = buildExchangeWarning(exchange.httpCode, exchange.message, configuredProjectId)
                Log.w(TAG, warning)
                FirebaseBackendExchangeResult.BackendUnavailable(exchange.httpCode, warning)
            }
        }
    }

    fun attemptAutoSignIn(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit = {},
        onUnauthenticated: () -> Unit = {}
    ) {
        val existing = Firebase.auth.currentUser
        if (existing != null) {
            scope.launch {
                runCatching { persistSsoForFirebaseUser(context, existing) }
            }
            onAuthSuccess(existing.toUserProfile())
            return
        }
        val ssoProfile = getCurrentUserOrSsoProfile(context)
        if (ssoProfile != null) {
            onAuthSuccess(ssoProfile)
            return
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val firebaseUser = result.user
                    val user = firebaseUser?.toUserProfile()
                    if (firebaseUser != null && user != null) {
                        persistSsoForFirebaseUser(context, firebaseUser, "Google")
                        onAuthSuccess(user)
                    } else {
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoCredentialException) {
                Log.d(TAG, "No authorized saved Google credential for silent sign-in: ${e.message}")
                onUnauthenticated()
            } catch (e: Exception) {
                Log.d(TAG, "Silent auto sign-in skipped: ${e.message}")
                onUnauthenticated()
            }
        }
    }

    fun signInWithGoogle(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit,
        onBackendSyncWarning: ((String) -> Unit)? = null
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("Unable to launch Google Sign-In without an Activity context.")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
            return
        }
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val firebaseUser = result.user
                    val user = firebaseUser?.toUserProfile()
                    if (firebaseUser != null && user != null) {
                        when (val exchange = persistSsoForFirebaseUser(context, firebaseUser, "Google")) {
                            is FirebaseBackendExchangeResult.Exchanged -> {
                                onAuthSuccess(user)
                            }
                            is FirebaseBackendExchangeResult.BackendUnavailable -> {
                                onBackendSyncWarning?.invoke(exchange.message)
                                onAuthSuccess(user)
                            }
                        }
                    } else {
                        onAuthError("Google Sign-In completed without a Firebase user.")
                    }
                } else {
                    onAuthError("Unexpected credential type returned by Google Sign-In.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(AuthInputValidator.formatAuthError(e.localizedMessage, "Google"))
            }
        }
    }

    fun sendEmailSignInLink(
        context: Context,
        email: String,
        scope: CoroutineScope,
        onLinkSent: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim()
        if (!AuthInputValidator.isValidEmail(cleanEmail)) {
            onError("Please enter a valid email address.")
            return
        }
        val actionCodeSettings = ActionCodeSettings.newBuilder()
            .setUrl(resolveFirebaseActionCodeUrl(getConfiguredFirebaseProjectId(context)))
            .setHandleCodeInApp(true)
            .setAndroidPackageName(context.packageName, false, null)
            .build()

        scope.launch {
            try {
                Firebase.auth.sendSignInLinkToEmail(cleanEmail, actionCodeSettings).await()
                savePendingEmail(context, cleanEmail)
                onLinkSent(cleanEmail)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Email link send failed", e)
                onError(AuthInputValidator.formatAuthError(e.localizedMessage, "Email"))
            }
        }
    }

    fun completeEmailLinkSignIn(
        context: Context,
        email: String,
        emailLink: String,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanEmail = email.trim().ifBlank { getPendingEmail(context) }
        val cleanLink = emailLink.trim()
        if (!AuthInputValidator.isValidEmail(cleanEmail)) {
            onError("Please enter your email address to verify this sign-in link.")
            return
        }
        if (cleanLink.isBlank() || !Firebase.auth.isSignInWithEmailLink(cleanLink)) {
            onError("This does not look like a valid Firebase email sign-in link.")
            return
        }

        scope.launch {
            try {
                val result = Firebase.auth.signInWithEmailLink(cleanEmail, cleanLink).await()
                savePendingEmail(context, null)
                val firebaseUser = result.user
                val user = firebaseUser?.toUserProfile()
                if (firebaseUser != null && user != null) {
                    persistSsoForFirebaseUser(context, firebaseUser, "Email")
                    onAuthSuccess(user)
                } else {
                    onError("Email sign-in succeeded without a user profile.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Email link verification failed", e)
                onError(AuthInputValidator.formatAuthError(e.localizedMessage, "Email"))
            }
        }
    }

    fun sendPhoneOtp(
        context: Context,
        rawPhone: String,
        countryDialCode: String,
        scope: CoroutineScope,
        onCodeSent: (verificationId: String, formattedPhone: String) -> Unit,
        onAutoVerified: (AuthUserProfile) -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findActivity() ?: run {
            onError("Unable to start mobile verification without an Activity context.")
            return
        }
        val e164Phone = AuthInputValidator.normalizePhoneToE164(rawPhone, countryDialCode)
        if (!AuthInputValidator.isValidE164Phone(e164Phone)) {
            onError("Enter a valid mobile number with country code (e.g. +923001234567 or +919876543210).")
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                scope.launch {
                    try {
                        val result = Firebase.auth.signInWithCredential(credential).await()
                        val firebaseUser = result.user
                        val user = firebaseUser?.toUserProfile()
                        if (firebaseUser != null && user != null) {
                            persistSsoForFirebaseUser(context, firebaseUser, "Mobile")
                            onAutoVerified(user)
                        } else {
                            onError("Mobile verification finished without a Firebase user.")
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Phone auto-verification sign-in failed", e)
                        onError(AuthInputValidator.formatAuthError(e.localizedMessage, "Mobile Number"))
                    }
                }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e(TAG, "Phone verification failed", e)
                onError(AuthInputValidator.formatAuthError(e.localizedMessage, "Mobile Number"))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, e164Phone)
            }
        }

        try {
            val options = PhoneAuthOptions.newBuilder(Firebase.auth)
                .setPhoneNumber(e164Phone)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
                .build()
            PhoneAuthProvider.verifyPhoneNumber(options)
        } catch (e: Exception) {
            Log.e(TAG, "verifyPhoneNumber threw", e)
            onError(AuthInputValidator.formatAuthError(e.localizedMessage, "Mobile Number"))
        }
    }

    fun verifyPhoneOtp(
        verificationId: String,
        otpCode: String,
        scope: CoroutineScope,
        onAuthSuccess: (AuthUserProfile) -> Unit,
        onError: (String) -> Unit,
        context: Context? = null
    ) {
        val cleanOtp = otpCode.trim()
        if (cleanOtp.length != 6) {
            onError("Please enter the 6-digit SMS verification code.")
            return
        }
        scope.launch {
            try {
                val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
                val result = Firebase.auth.signInWithCredential(credential).await()
                val firebaseUser = result.user
                val user = firebaseUser?.toUserProfile()
                if (firebaseUser != null && user != null) {
                    if (context != null) {
                        persistSsoForFirebaseUser(context, firebaseUser, "Mobile")
                    }
                    onAuthSuccess(user)
                } else {
                    onError("OTP verified without a Firebase user.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "OTP sign-in failed", e)
                onError(AuthInputValidator.formatAuthError(e.localizedMessage, "Mobile Number"))
            }
        }
    }

    fun signOut(
        context: Context,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        val credentialManager = CredentialManager.create(context)
        val storedJwt = RaniSsoSessionStore.loadLocalOnly(context)?.jwtToken.orEmpty()
        val baseUrl = getBackendBaseUrl(context)
        scope.launch {
            withContext(NonCancellable) {
                try {
                    if (storedJwt.isNotBlank()) {
                        runCatching { RaniFlyBackendClient.logout(baseUrl, storedJwt, timeoutMs = 4_000) }
                    }
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    RaniSsoSessionStore.clearSession(context)
                    Firebase.auth.signOut()
                    onSignOutComplete()
                }
            }
        }
    }
}
