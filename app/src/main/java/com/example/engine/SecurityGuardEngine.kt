package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.SecureRandom
import java.util.UUID

/**
 * Pluggable interface for on-device acoustic speaker-verification (voiceprint embeddings).
 * Note: An acoustic biometric model is NOT bundled yet, so callers must pass an implementation
 * later or verify via signed-in owner credential; this interface avoids fake biometrics.
 */
interface VoiceBiometricMatcher {
    fun verifyOwnerVoice(pcmSample: ByteArray, enrolledProfileId: String): VoiceMatchResult
}

data class VoiceMatchResult(
    val verifiedOwner: Boolean,
    val confidence: Float,
    val speakerLabel: String,
    val reason: String
)

enum class SecurityAlertSeverity { INFO, WARNING, INTRUSION, TAKEOVER_OR_HACK }

data class SecurityAlertEvent(
    val id: String = UUID.randomUUID().toString(),
    val serverId: String,
    val sourceLabel: String,
    val reason: String,
    val severity: SecurityAlertSeverity,
    val autoLockedDown: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class PasswordValidationResult(
    val isStrong: Boolean,
    val issues: List<String>
)

data class TwoStepVerificationState(
    val twoStepEnabled: Boolean = true,
    val passwordVerified: Boolean = false,
    val otpChallengeActive: Boolean = false,
    val otpExpiresAtMs: Long = 0L,
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L,
    val lastMessage: String = "Two-step login ready (strong password + 6-digit OTP)."
)

data class SecurityGuardState(
    val ownerName: String = "Azam",
    val ownerVoiceLockEnabled: Boolean = true,
    val ownerVoiceEnrolled: Boolean = false,
    val enrolledVoiceSampleCount: Int = 0,
    val voiceMatchThreshold: Float = 0.80f,
    val biometricEngineStatus: String = "Placeholder ready — plug in acoustic voiceprint model later",
    val twoStep: TwoStepVerificationState = TwoStepVerificationState(),
    val lockedServers: Set<String> = emptySet(),
    val blockedInjectionCount: Int = 0,
    val rejectedUnknownVoiceCount: Int = 0,
    val alerts: List<SecurityAlertEvent> = emptyList(),
    val lastStatusNote: String = "Security Guard armed (auto lockdown active, big actions ask sir first)."
)

/**
 * Engine 21: Security Guard & Owner Voice Verification Engine
 * - Owner-only voice command gating (refuses unknown voices).
 * - Two-step login validation with strict password policy + crypto-secure OTP + lockout.
 * - Injection defense (SQLi, NoSQL operator injection, XSS/script, command injection).
 * - Real-time voice + screen intrusion alerts.
 * - Automatic server lockdown on hack/takeover attempts without waiting for approval.
 * - Big actions (money/payments) always ask sir first; server defense stays on auto.
 */
class SecurityGuardEngine(
    private var voiceMatcher: VoiceBiometricMatcher? = null,
    private val onSpeakAndScreenAlert: (SecurityAlertEvent) -> Unit = {},
    private val onServerLockdownRequested: (serverId: String, reason: String) -> Unit = { _, _ -> }
) {
    private val random = SecureRandom()
    private var activeOtpHash: String? = null

    private val _state = MutableStateFlow(SecurityGuardState())
    val state: StateFlow<SecurityGuardState> = _state.asStateFlow()

    fun attachBiometricMatcher(matcher: VoiceBiometricMatcher) {
        voiceMatcher = matcher
        _state.update {
            it.copy(biometricEngineStatus = "Acoustic voiceprint matcher attached")
        }
    }

    fun setOwnerVoiceLockEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                ownerVoiceLockEnabled = enabled,
                lastStatusNote = if (enabled) "Owner voice lock ON (only Azam sir obeyed)." else "Owner voice lock paused."
            )
        }
    }

    fun recordOwnerVoiceEnrollmentSample(): Boolean {
        _state.update { cur ->
            val next = cur.enrolledVoiceSampleCount + 1
            cur.copy(
                enrolledVoiceSampleCount = next,
                ownerVoiceEnrolled = next >= 3,
                lastStatusNote = if (next >= 3) {
                    "Owner voice profile enrolled ($next samples). Attach VoiceBiometricMatcher for live audio matching."
                } else {
                    "Recorded enrollment sample $next/3 for ${cur.ownerName} sir."
                }
            )
        }
        return _state.value.ownerVoiceEnrolled
    }

    /**
     * Checks whether an incoming command comes from the verified owner.
     * Refuses unknown speakers when ownerVoiceLockEnabled is true.
     */
    fun checkCommandSpeakerAllowed(
        isVerifiedOwnerSession: Boolean,
        pcmSample: ByteArray? = null,
        speakerHint: String = "unknown"
    ): Pair<Boolean, String> {
        val cur = _state.value
        if (!cur.ownerVoiceLockEnabled) {
            return true to "Voice lock disabled"
        }

        val matcher = voiceMatcher
        if (matcher != null && pcmSample != null && cur.ownerVoiceEnrolled) {
            val match = matcher.verifyOwnerVoice(pcmSample, "owner_${cur.ownerName.lowercase()}")
            return if (match.verifiedOwner && match.confidence >= cur.voiceMatchThreshold) {
                true to "Owner voice verified (${(match.confidence * 100).toInt()}%)"
            } else {
                rejectUnknownVoice(match.speakerLabel, match.reason)
            }
        }

        // Fallback when acoustic biometric model is not yet attached: rely ONLY on verified owner auth session
        return if (isVerifiedOwnerSession) {
            true to "Verified owner session (${cur.ownerName} sir). Acoustic matcher placeholder not yet attached."
        } else {
            rejectUnknownVoice(speakerHint, "Unknown voice or unverified session")
        }
    }

    private fun rejectUnknownVoice(speakerLabel: String, reason: String): Pair<Boolean, String> {
        val refusal = "Sorry, main sirf Azam sir ki awaaz par kaam karti hoon. Unknown voice command rejected."
        _state.update {
            it.copy(
                rejectedUnknownVoiceCount = it.rejectedUnknownVoiceCount + 1,
                lastStatusNote = "Rejected command from $speakerLabel: $reason"
            )
        }
        val alert = SecurityAlertEvent(
            serverId = "voice_gate",
            sourceLabel = speakerLabel,
            reason = "Unknown voice tried to give command: $reason",
            severity = SecurityAlertSeverity.WARNING,
            autoLockedDown = false
        )
        emitAlert(alert)
        return false to refusal
    }

    fun validateStrongPassword(password: String): PasswordValidationResult {
        val issues = mutableListOf<String>()
        val lower = password.lowercase()
        val commonWeak = setOf("password", "123456", "12345678", "qwerty", "admin", "rani123", "azam123")

        if (password.length < 12) issues.add("Minimum 12 characters required")
        if (password.none { it.isUpperCase() }) issues.add("Add at least 1 uppercase letter")
        if (password.none { it.isLowerCase() }) issues.add("Add at least 1 lowercase letter")
        if (password.none { it.isDigit() }) issues.add("Add at least 1 number")
        if (password.all { it.isLetterOrDigit() }) issues.add("Add at least 1 symbol (!@#\$%^&*)")
        if (commonWeak.any { lower.contains(it) }) issues.add("Avoid common words like password/123456/qwerty")

        return PasswordValidationResult(isStrong = issues.isEmpty(), issues = issues)
    }

    /**
     * Step 1 of two-step login: checks lockout & strong password rule, then issues a time-limited 6-digit OTP challenge.
     * Note: real password hash verification belongs on the backend server via scrypt/bcrypt.
     */
    fun beginTwoStepLogin(password: String, nowMs: Long = System.currentTimeMillis()): Pair<Boolean, String?> {
        val cur = _state.value.twoStep
        if (cur.lockedUntilMs > nowMs) {
            val mins = (((cur.lockedUntilMs - nowMs) / 60_000L) + 1L)
            return false to "Login locked for $mins min after repeated failed attempts."
        }
        val inj = sanitizeAndCheckInjection(password, source = "two_step_password")
        if (!inj.first) {
            return false to inj.second
        }
        val strength = validateStrongPassword(password)
        if (!strength.isStrong) {
            val msg = "Weak password: ${strength.issues.joinToString("; ")}"
            _state.update { it.copy(twoStep = it.twoStep.copy(lastMessage = msg)) }
            return false to msg
        }
        val otpCode = String.format("%06d", random.nextInt(1_000_000))
        activeOtpHash = otpCode.hashCode().toString()
        _state.update {
            it.copy(
                twoStep = it.twoStep.copy(
                    passwordVerified = true,
                    otpChallengeActive = true,
                    otpExpiresAtMs = nowMs + 5 * 60_000L,
                    lastMessage = "Step 1 passed. Step 2 OTP issued (expires in 5 min)."
                )
            )
        }
        return true to otpCode
    }

    fun verifyTwoStepOtp(enteredOtp: String, nowMs: Long = System.currentTimeMillis()): Pair<Boolean, String> {
        val cur = _state.value.twoStep
        if (cur.lockedUntilMs > nowMs) {
            return false to "Account temporarily locked due to failed OTP attempts."
        }
        if (!cur.otpChallengeActive || activeOtpHash == null) {
            return false to "Start Step 1 (strong password) before entering OTP."
        }
        if (nowMs > cur.otpExpiresAtMs) {
            activeOtpHash = null
            _state.update { it.copy(twoStep = it.twoStep.copy(otpChallengeActive = false, lastMessage = "OTP expired.")) }
            return false to "OTP expired. Request a new code."
        }
        val clean = enteredOtp.trim()
        if (!clean.matches(Regex("""^\d{6}$"""))) {
            return recordFailedTwoStepAttempt("Invalid 6-digit OTP format", nowMs)
        }
        return if (clean.hashCode().toString() == activeOtpHash) {
            activeOtpHash = null
            _state.update {
                it.copy(
                    twoStep = it.twoStep.copy(
                        otpChallengeActive = false,
                        failedAttempts = 0,
                        lastMessage = "Two-step verification succeeded."
                    )
                )
            }
            true to "Two-step login verified."
        } else {
            recordFailedTwoStepAttempt("Incorrect OTP code", nowMs)
        }
    }

    private fun recordFailedTwoStepAttempt(reason: String, nowMs: Long): Pair<Boolean, String> {
        val attempts = _state.value.twoStep.failedAttempts + 1
        val lockUntil = if (attempts >= 5) nowMs + 15 * 60_000L else 0L
        _state.update {
            it.copy(
                twoStep = it.twoStep.copy(
                    failedAttempts = attempts,
                    lockedUntilMs = lockUntil,
                    lastMessage = if (lockUntil > 0L) "Locked for 15 minutes ($attempts failed attempts)." else "$reason ($attempts/5)"
                )
            )
        }
        if (attempts >= 3) {
            reportIntrusionAttempt(
                serverId = "control_panel_login",
                sourceLabel = "unknown_login",
                reason = "Repeated failed 2-step login attempts ($attempts/5)",
                severity = if (attempts >= 5) SecurityAlertSeverity.TAKEOVER_OR_HACK else SecurityAlertSeverity.INTRUSION
            )
        }
        return false to _state.value.twoStep.lastMessage
    }

    /**
     * Checks login, form, and DB query inputs for SQL, NoSQL, XSS/script, or command injection payloads.
     */
    fun sanitizeAndCheckInjection(rawInput: String, source: String = "input"): Pair<Boolean, String> {
        if (rawInput.isBlank()) return true to ""
        val patterns = listOf(
            Regex("""(?i)\b(union\s+select|drop\s+table|delete\s+from|insert\s+into|update\s+\w+\s+set)\b"""),
            Regex("""(?i)('|\")\s*or\s*('?\d+'?='?\d+'?|true)"""),
            Regex("""(?i)(--|\*/|/\*)"""),
            Regex("""(?i)\{\s*["']?\$(gt|gte|lt|lte|ne|eq|in|nin|where|regex|expr)["']?\s*:"""),
            Regex("""(?i)(<\s*script|javascript:|onerror\s*=|onload\s*=)"""),
            Regex("""(?i)(;\s*rm\s+|&&\s*curl|\|\s*bash|`[^`]+`)""")
        )
        val matched = patterns.firstOrNull { it.containsMatchIn(rawInput) }
        if (matched != null) {
            _state.update {
                it.copy(
                    blockedInjectionCount = it.blockedInjectionCount + 1,
                    lastStatusNote = "Blocked injection attack in $source"
                )
            }
            reportIntrusionAttempt(
                serverId = source,
                sourceLabel = source,
                reason = "Injection attack pattern detected and blocked",
                severity = SecurityAlertSeverity.INTRUSION
            )
            return false to "Input blocked: suspicious injection pattern detected in $source."
        }
        return true to rawInput.replace("\u0000", "").trim()
    }

    /**
     * Alerts sir immediately by voice and screen; auto-locks down target server on hack/takeover attempts.
     */
    fun reportIntrusionAttempt(
        serverId: String,
        sourceLabel: String,
        reason: String,
        severity: SecurityAlertSeverity
    ): SecurityAlertEvent {
        val shouldAutoLock = severity == SecurityAlertSeverity.TAKEOVER_OR_HACK
        val event = SecurityAlertEvent(
            serverId = serverId,
            sourceLabel = sourceLabel,
            reason = reason,
            severity = severity,
            autoLockedDown = shouldAutoLock
        )
        _state.update { cur ->
            val updatedLocked = if (shouldAutoLock) cur.lockedServers + serverId else cur.lockedServers
            cur.copy(
                lockedServers = updatedLocked,
                alerts = (listOf(event) + cur.alerts).take(30),
                lastStatusNote = if (shouldAutoLock) {
                    "AUTO LOCKDOWN: Server '$serverId' shut down due to takeover/hack attempt!"
                } else {
                    "ALERT ($serverId): $reason"
                }
            )
        }
        emitAlert(event)
        if (shouldAutoLock) {
            onServerLockdownRequested(serverId, reason)
        }
        return event
    }

    fun releaseServerLockdown(serverId: String) {
        _state.update { cur ->
            cur.copy(
                lockedServers = cur.lockedServers - serverId,
                lastStatusNote = "Server '$serverId' unlocked by owner."
            )
        }
    }

    private fun emitAlert(event: SecurityAlertEvent) {
        onSpeakAndScreenAlert(event)
    }
}
