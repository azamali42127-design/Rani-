package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Wake classification for Engine 23 (Security Engine).
 * Sleeps during PLAIN_CHAT; wakes ONLY on LOGIN, BIG_ACTION, or SUSPICIOUS_EVENT.
 */
enum class SecurityEventCategory(val label: String) {
    PLAIN_CHAT("Plain Chat"),
    LOGIN("Login"),
    BIG_ACTION("Big Action"),
    SUSPICIOUS_EVENT("Suspicious Event")
}

enum class SecurityWakeState(val label: String) {
    SLEEPING("Sleeping"),
    AWAKE("Awake")
}

enum class SecurityIncidentKind(val label: String) {
    NORMAL_ERROR("Normal Error"),
    HACK_OR_TAKEOVER("Hack / Takeover Attempt")
}

enum class ManagedServerSecurityStatus(val label: String) {
    ONLINE("Online"),
    SELF_FIX_APPLIED("Self-Fix Attempted"),
    SHUTDOWN("Shut Down (Locked)")
}

data class SecurityEngineAlert(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val formattedTime: String,
    val actorLabel: String,
    val deviceId: String,
    val target: String,
    val attemptedAction: String,
    val message: String,
    val triggeredShutdown: Boolean = false
)

data class SecurityPasswordCheck(
    val isStrong: Boolean,
    val issues: List<String>
)

data class SecurityActionResult(
    val allowed: Boolean,
    val summary: String,
    val spokenText: String,
    val requiresConfirmation: Boolean = false,
    val generatedOtpForDelivery: String? = null,
    val alert: SecurityEngineAlert? = null
)

data class SecurityServerRecord(
    val serverId: String,
    val status: ManagedServerSecurityStatus,
    val lastIncidentNote: String,
    val updatedAtFormatted: String
)

data class SecurityEngineState(
    val ownerName: String = "Azam",
    val ownerUsername: String = "azam",
    val wakeState: SecurityWakeState = SecurityWakeState.SLEEPING,
    val lastWakeReason: String = "Sleeping during plain chat",
    val ownerVoiceEnrolled: Boolean = false,
    val ownerVoiceProfileSummary: String = "Not enrolled yet — save Azam's voice sample once during setup.",
    val lastVoiceSimilarity: Float = 0f,
    val voiceMatchThreshold: Float = 0.85f,
    val credentialsConfigured: Boolean = false,
    val passwordVerified: Boolean = false,
    val otpActive: Boolean = false,
    val otpExpiresAtMs: Long = 0L,
    val isAuthenticatedSession: Boolean = false,
    val failedAttempts: Int = 0,
    val maxFailedAttempts: Int = SecurityEngine.MAX_FAILED_ATTEMPTS,
    val lockedUntilMs: Long = 0L,
    val blockedInjectionCount: Int = 0,
    val rejectedVoiceCount: Int = 0,
    val trustedDevices: Set<String> = emptySet(),
    val servers: Map<String, SecurityServerRecord> = emptyMap(),
    val lockedDownServers: Set<String> = emptySet(),
    val alerts: List<SecurityEngineAlert> = emptyList(),
    val lastResultText: String = "Security Engine is sleeping. It wakes only on login, a big action, or a suspicious event.",
    val lastResultTimestampMs: Long = 0L,
    val lastResultWasAlert: Boolean = false,
    val liveCallPreserved: Boolean = true
)

/**
 * Lightweight persistence bridge so SecurityEngine works both with Android SharedPreferences
 * and pure in-memory JVM unit tests without mocking Android classes.
 */
interface SecurityEngineStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getInt(key: String, defaultValue: Int): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)
}

class InMemorySecurityEngineStorage : SecurityEngineStorage {
    private val strings = mutableMapOf<String, String>()
    private val ints = mutableMapOf<String, Int>()
    private val longs = mutableMapOf<String, Long>()

    override fun getString(key: String): String? = strings[key]
    override fun putString(key: String, value: String?) {
        if (value == null) strings.remove(key) else strings[key] = value
    }

    override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue
    override fun putInt(key: String, value: Int) {
        ints[key] = value
    }

    override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
    override fun putLong(key: String, value: Long) {
        longs[key] = value
    }
}

/**
 * 23rd Engine: Security Engine (standalone — does not modify existing SecurityGuardEngine).
 *
 * Covers all 6 requirements:
 * 1. Owner voice recognition (Azam): save sample once; refuse any other voice with
 *    "Sorry, I only take orders from my owner."; big actions require owner voice + confirmation.
 * 2. Two-step login: strong password (salted PBKDF2-HMAC-SHA256) + 6-digit single-use CSPRNG OTP,
 *    SQL/NoSQL/XSS/command/path-traversal injection defense, and lockout after 5 failed tries.
 * 3. Unknown person / device alerts sent immediately via voice + notification with time & action.
 * 4. Auto lockdown / shutdown strictly for hack/takeover attempts; normal errors trigger self-fix first.
 * 5. Wake rule: sleeps during plain chat; wakes only on login, big action, or suspicious event.
 * 6. Result string formatted for screen display with Copy button + read-aloud while live call & mic keep running.
 */
class SecurityEngine(
    private val storage: SecurityEngineStorage = InMemorySecurityEngineStorage(),
    private val onSpeakResult: (String) -> Unit = {},
    private val onOwnerAlertNotification: (SecurityEngineAlert) -> Unit = {},
    private val onServerShutdown: (serverId: String, reason: String) -> Unit = { _, _ -> },
    private val onServerSelfFixAttempt: (serverId: String, fixSummary: String) -> Unit = { _, _ -> },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val secureRandom = SecureRandom()
    private var ownerVoiceVector: FloatArray? = null
    private var activeOtpHash: ByteArray? = null
    private var activeOtpExpiresAtMs: Long = 0L

    private val _state = MutableStateFlow(SecurityEngineState())
    val state: StateFlow<SecurityEngineState> = _state.asStateFlow()

    init {
        restoreFromStorage()
    }

    private fun restoreFromStorage() {
        val savedVoice = storage.getString(KEY_VOICE_VECTOR)
        if (!savedVoice.isNullOrBlank()) {
            val parsed = decodeVector(savedVoice)
            if (parsed != null && parsed.size == VOICE_FEATURE_DIM) {
                ownerVoiceVector = parsed
            }
        }
        val savedHash = storage.getString(KEY_PASSWORD_HASH)
        val savedSalt = storage.getString(KEY_PASSWORD_SALT)
        val savedUser = storage.getString(KEY_OWNER_USERNAME)?.ifBlank { "azam" } ?: "azam"
        val failed = storage.getInt(KEY_FAILED_ATTEMPTS, 0)
        val lockedUntil = storage.getLong(KEY_LOCKED_UNTIL_MS, 0L)
        val trustedRaw = storage.getString(KEY_TRUSTED_DEVICES).orEmpty()
        val trusted = trustedRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val lockedServersRaw = storage.getString(KEY_LOCKED_SERVERS).orEmpty()
        val lockedServers = lockedServersRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val serverMap = lockedServers.associateWith { id ->
            SecurityServerRecord(
                serverId = id,
                status = ManagedServerSecurityStatus.SHUTDOWN,
                lastIncidentNote = "Restored in lockdown state pending owner verification.",
                updatedAtFormatted = formatTimestamp(clockMs())
            )
        }

        _state.update {
            it.copy(
                ownerUsername = savedUser,
                ownerVoiceEnrolled = ownerVoiceVector != null,
                ownerVoiceProfileSummary = if (ownerVoiceVector != null) {
                    "Owner voice sample saved for ${it.ownerName} (locked once enrolled)."
                } else {
                    "Not enrolled yet — save Azam's voice sample once during setup."
                },
                credentialsConfigured = !savedHash.isNullOrBlank() && !savedSalt.isNullOrBlank(),
                failedAttempts = failed,
                lockedUntilMs = lockedUntil,
                trustedDevices = trusted,
                servers = serverMap,
                lockedDownServers = lockedServers
            )
        }
    }

    // -------------------------------------------------------------------------
    // 5. Wake Rule (managed by Master Controller like other engines)
    // -------------------------------------------------------------------------

    fun shouldWakeFor(category: SecurityEventCategory): Boolean = when (category) {
        SecurityEventCategory.PLAIN_CHAT -> false
        SecurityEventCategory.LOGIN,
        SecurityEventCategory.BIG_ACTION,
        SecurityEventCategory.SUSPICIOUS_EVENT -> true
    }

    fun onSystemEvent(category: SecurityEventCategory, summary: String): Boolean {
        if (!shouldWakeFor(category)) {
            // Remain sleeping during plain chat — do not touch live call or emit noise.
            return false
        }
        wake(category, summary)
        return true
    }

    fun wake(category: SecurityEventCategory, reason: String) {
        _state.update {
            it.copy(
                wakeState = SecurityWakeState.AWAKE,
                lastWakeReason = "${category.label}: $reason"
            )
        }
    }

    fun putToSleep(reason: String = "Sleeping during plain chat") {
        _state.update {
            it.copy(
                wakeState = SecurityWakeState.SLEEPING,
                lastWakeReason = reason
            )
        }
    }

    // -------------------------------------------------------------------------
    // 1. Voice Recognition (Azam only; save once; polite refusal; big action confirm)
    // -------------------------------------------------------------------------

    /**
     * Extracts a normalized 16-dimension acoustic profile (frame energy bands, zero-crossing rate,
     * spectral energy deltas) from 16-bit little-endian PCM chunks without interrupting live audio.
     */
    fun extractVoiceFeaturesFromPcm(pcm16Le: ByteArray, length: Int = pcm16Le.size): FloatArray? {
        val usable = length.coerceAtMost(pcm16Le.size) and 1.inv()
        if (usable < 32) return null
        val samplesCount = usable / 2
        val samples = ShortArray(samplesCount)
        ByteBuffer.wrap(pcm16Le, 0, usable)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(samples)

        val features = FloatArray(VOICE_FEATURE_DIM)
        val bandSize = (samplesCount / VOICE_FEATURE_DIM).coerceAtLeast(1)
        var maxEnergy = 1e-6f

        for (band in 0 until VOICE_FEATURE_DIM) {
            val start = band * bandSize
            val end = if (band == VOICE_FEATURE_DIM - 1) samplesCount else ((band + 1) * bandSize).coerceAtMost(samplesCount)
            if (start >= end) continue
            var sumSq = 0.0
            var zcr = 0
            for (i in start until end) {
                val cur = samples[i].toInt() / 32768.0
                sumSq += cur * cur
                if (i > start) {
                    val prev = samples[i - 1].toInt()
                    if ((prev >= 0 && samples[i].toInt() < 0) || (prev < 0 && samples[i].toInt() >= 0)) {
                        zcr++
                    }
                }
            }
            val rms = sqrt(sumSq / (end - start)).toFloat()
            val zcrRatio = zcr.toFloat() / (end - start).coerceAtLeast(1)
            val combined = if (band % 2 == 0) rms else (rms * 0.6f + zcrRatio * 0.4f)
            features[band] = combined
            if (combined > maxEnergy) maxEnergy = combined
        }

        if (maxEnergy < 0.002f) return null // Reject silence
        return normalizeVector(features)
    }

    fun enrollOwnerVoiceFromPcm(pcm16Le: ByteArray, length: Int = pcm16Le.size): SecurityActionResult {
        val features = extractVoiceFeaturesFromPcm(pcm16Le, length)
            ?: return publishResult(
                allowed = false,
                summary = "Voice sample was too quiet or short. Speak normally for 2 seconds and try again.",
                speak = true,
                isAlert = false
            )
        return enrollOwnerVoice(features)
    }

    /**
     * Saves the owner's (Azam's) voice sample once during setup.
     * Prevents silent overwriting after enrollment.
     */
    fun enrollOwnerVoice(features: FloatArray): SecurityActionResult {
        if (ownerVoiceVector != null) {
            return publishResult(
                allowed = false,
                summary = "Owner voice sample for ${_state.value.ownerName} is already saved once. Re-enrollment is locked.",
                speak = true,
                isAlert = false
            )
        }
        val normalized = normalizeVector(features)
        if (normalized.size != VOICE_FEATURE_DIM || vectorMagnitude(normalized) < 1e-4f) {
            return publishResult(
                allowed = false,
                summary = "Invalid voice sample. Please provide a valid owner voice sample.",
                speak = true,
                isAlert = false
            )
        }
        ownerVoiceVector = normalized
        storage.putString(KEY_VOICE_VECTOR, encodeVector(normalized))
        _state.update {
            it.copy(
                ownerVoiceEnrolled = true,
                ownerVoiceProfileSummary = "Owner voice sample saved for ${it.ownerName} (locked once enrolled)."
            )
        }
        return publishResult(
            allowed = true,
            summary = "Saved ${_state.value.ownerName}'s voice sample. Rani will obey only ${_state.value.ownerName}'s voice.",
            speak = true,
            isAlert = false
        )
    }

    fun verifyVoiceFromPcm(
        pcm16Le: ByteArray,
        length: Int = pcm16Le.size,
        actionLabel: String,
        isBigAction: Boolean,
        ownerConfirmed: Boolean,
        deviceId: String = "this_device",
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        val features = extractVoiceFeaturesFromPcm(pcm16Le, length)
            ?: return publishResult(
                allowed = false,
                summary = "Could not hear a clear voice sample for '$actionLabel'. Please speak again.",
                speak = true,
                isAlert = false
            )
        return verifyVoiceAndAuthorize(
            features = features,
            actionLabel = actionLabel,
            isBigAction = isBigAction,
            ownerConfirmed = ownerConfirmed,
            deviceId = deviceId,
            nowMs = nowMs
        )
    }

    /**
     * Checks whether the voice belongs to Azam.
     * - Non-owner voice -> exact polite refusal: "Sorry, I only take orders from my owner."
     * - Big action (e.g. send money) -> requires owner voice match AND ownerConfirmed == true.
     */
    fun verifyVoiceAndAuthorize(
        features: FloatArray,
        actionLabel: String,
        isBigAction: Boolean,
        ownerConfirmed: Boolean,
        deviceId: String = "this_device",
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        if (isBigAction) {
            wake(SecurityEventCategory.BIG_ACTION, actionLabel)
        }

        val enrolled = ownerVoiceVector
        if (enrolled == null) {
            return publishResult(
                allowed = false,
                summary = "Owner voice sample is not saved yet. Complete voice setup before '$actionLabel'.",
                speak = true,
                isAlert = true
            )
        }

        val candidate = normalizeVector(features)
        val similarity = cosineSimilarity(enrolled, candidate)
        _state.update { it.copy(lastVoiceSimilarity = similarity) }

        if (candidate.size != VOICE_FEATURE_DIM || similarity < _state.value.voiceMatchThreshold) {
            wake(SecurityEventCategory.SUSPICIOUS_EVENT, "Unknown voice attempted: $actionLabel")
            _state.update { it.copy(rejectedVoiceCount = it.rejectedVoiceCount + 1) }
            val alert = buildAndRecordAlert(
                actorLabel = "Unknown speaker",
                deviceId = deviceId,
                target = "voice_gate",
                attemptedAction = "Voice command: $actionLabel",
                triggeredShutdown = false,
                nowMs = nowMs
            )
            onOwnerAlertNotification(alert)
            return publishResult(
                allowed = false,
                summary = "$UNKNOWN_VOICE_REFUSAL (Similarity: ${(similarity * 100).toInt()}%, Attempt logged at ${alert.formattedTime})",
                spokenOverride = UNKNOWN_VOICE_REFUSAL,
                speak = true,
                isAlert = true,
                alert = alert
            )
        }

        // Owner voice matched! Check big-action explicit confirmation.
        if (isBigAction && !ownerConfirmed) {
            val prompt = "Owner voice verified (${(similarity * 100).toInt()}%). Big action '$actionLabel' needs your explicit confirmation before proceeding."
            return publishResult(
                allowed = false,
                summary = prompt,
                speak = true,
                isAlert = false,
                requiresConfirmation = true
            )
        }

        val pct = (similarity * 100).toInt()
        val msg = if (isBigAction) {
            "Owner voice verified ($pct%) and confirmed. Big action '$actionLabel' approved."
        } else {
            "Owner voice verified ($pct%). Action '$actionLabel' allowed."
        }
        return publishResult(
            allowed = true,
            summary = msg,
            speak = true,
            isAlert = false
        )
    }

    // -------------------------------------------------------------------------
    // 2. Two-Step Login (Strong Password + Salted PBKDF2 + CSPRNG OTP + Lockout + Injection Guard)
    // -------------------------------------------------------------------------

    fun validateStrongPassword(password: String, username: String = _state.value.ownerUsername): SecurityPasswordCheck {
        val issues = mutableListOf<String>()
        val lower = password.lowercase(Locale.US)
        val userLower = username.trim().lowercase(Locale.US)
        val commonWeak = listOf(
            "password", "123456", "12345678", "qwerty", "admin", "letmein",
            "welcome", "rani123", "azam123", "abc123", "passw0rd"
        )

        if (password.length < MIN_PASSWORD_LENGTH) {
            issues.add("Use at least $MIN_PASSWORD_LENGTH characters")
        }
        if (password.none { it.isUpperCase() }) {
            issues.add("Include at least 1 uppercase letter")
        }
        if (password.none { it.isLowerCase() }) {
            issues.add("Include at least 1 lowercase letter")
        }
        if (password.none { it.isDigit() }) {
            issues.add("Include at least 1 number")
        }
        if (password.all { it.isLetterOrDigit() || it.isWhitespace() }) {
            issues.add("Include at least 1 special symbol (!@#\$%^&*)")
        }
        if (password.any { it.isWhitespace() }) {
            issues.add("Do not include spaces")
        }
        if (commonWeak.any { lower.contains(it) }) {
            issues.add("Avoid common weak words or sequences")
        }
        if (userLower.length >= 3 && lower.contains(userLower)) {
            issues.add("Do not include the username inside the password")
        }
        return SecurityPasswordCheck(isStrong = issues.isEmpty(), issues = issues)
    }

    /**
     * Protects login and database fields against SQL, NoSQL, command/shell, XSS, and path-traversal injections.
     */
    fun checkAndSanitizeInput(rawInput: String, fieldName: String, nowMs: Long = clockMs()): Pair<Boolean, String> {
        if (rawInput.isEmpty()) return true to ""
        if (rawInput.contains('\u0000')) {
            return recordBlockedInjection(fieldName, "null byte injection", nowMs)
        }
        val matched = INJECTION_PATTERNS.firstOrNull { (regex, _) -> regex.containsMatchIn(rawInput) }
        if (matched != null) {
            return recordBlockedInjection(fieldName, matched.second, nowMs)
        }
        return true to rawInput.trim()
    }

    private fun recordBlockedInjection(fieldName: String, kind: String, nowMs: Long): Pair<Boolean, String> {
        wake(SecurityEventCategory.SUSPICIOUS_EVENT, "Blocked $kind in $fieldName")
        _state.update { it.copy(blockedInjectionCount = it.blockedInjectionCount + 1) }
        val alert = buildAndRecordAlert(
            actorLabel = "Suspicious input",
            deviceId = "login_or_db_guard",
            target = fieldName,
            attemptedAction = "Injection attempt blocked ($kind)",
            triggeredShutdown = false,
            nowMs = nowMs
        )
        onOwnerAlertNotification(alert)
        return false to "Blocked suspicious $kind in $fieldName."
    }

    fun setupOwnerCredentials(
        username: String,
        password: String,
        deviceId: String = "owner_setup_device",
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        wake(SecurityEventCategory.LOGIN, "Initial credentials setup")
        val userCheck = checkAndSanitizeInput(username, "username", nowMs)
        if (!userCheck.first) {
            return publishResult(false, userCheck.second, speak = true, isAlert = true)
        }
        val cleanUser = userCheck.second
        if (cleanUser.length < 3 || cleanUser.length > 40 || !cleanUser.matches(Regex("""^[A-Za-z0-9._-]+$"""))) {
            return publishResult(
                allowed = false,
                summary = "Username must be 3-40 letters, digits, dots, underscores, or hyphens.",
                speak = true,
                isAlert = false
            )
        }
        val pwCheck = checkAndSanitizeInput(password, "password_setup", nowMs)
        if (!pwCheck.first) {
            return publishResult(false, pwCheck.second, speak = true, isAlert = true)
        }
        val strength = validateStrongPassword(password, cleanUser)
        if (!strength.isStrong) {
            return publishResult(
                allowed = false,
                summary = "Weak password: ${strength.issues.joinToString("; ")}.",
                speak = true,
                isAlert = false
            )
        }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = hashPassword(password, salt)
        storage.putString(KEY_OWNER_USERNAME, cleanUser)
        storage.putString(KEY_PASSWORD_SALT, bytesToHex(salt))
        storage.putString(KEY_PASSWORD_HASH, bytesToHex(hash))
        storage.putInt(KEY_FAILED_ATTEMPTS, 0)
        storage.putLong(KEY_LOCKED_UNTIL_MS, 0L)
        activeOtpHash = null
        activeOtpExpiresAtMs = 0L

        val updatedTrusted = if (deviceId.isNotBlank()) _state.value.trustedDevices + deviceId.trim() else _state.value.trustedDevices
        saveTrustedDevices(updatedTrusted)

        _state.update {
            it.copy(
                ownerUsername = cleanUser,
                credentialsConfigured = true,
                passwordVerified = false,
                otpActive = false,
                otpExpiresAtMs = 0L,
                failedAttempts = 0,
                lockedUntilMs = 0L,
                trustedDevices = updatedTrusted
            )
        }
        return publishResult(
            allowed = true,
            summary = "Strong login credentials saved for '$cleanUser'. Password is salted and hashed; two-step OTP is active.",
            speak = true,
            isAlert = false
        )
    }

    /**
     * Step 1 of two-step login: checks lockout, guards inputs against injection,
     * verifies password hash in constant time, and issues a single-use 6-digit CSPRNG OTP.
     */
    fun beginTwoStepLogin(
        username: String,
        password: String,
        deviceId: String = "unknown_device",
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        wake(SecurityEventCategory.LOGIN, "Two-step login started")
        val cur = _state.value
        if (cur.lockedUntilMs > nowMs) {
            val minsLeft = ((cur.lockedUntilMs - nowMs) / 60_000L) + 1L
            return publishResult(
                allowed = false,
                summary = "Login is locked for $minsLeft more minute(s) after $MAX_FAILED_ATTEMPTS failed attempts.",
                speak = true,
                isAlert = true
            )
        }

        val userCheck = checkAndSanitizeInput(username, "login_username", nowMs)
        val passCheck = checkAndSanitizeInput(password, "login_password", nowMs)
        if (!userCheck.first || !passCheck.first) {
            val reason = if (!userCheck.first) userCheck.second else passCheck.second
            return recordFailedLoginAttempt(reason, deviceId, nowMs, isAttack = true)
        }

        val storedUser = storage.getString(KEY_OWNER_USERNAME)
        val storedSaltB64 = storage.getString(KEY_PASSWORD_SALT)
        val storedHashB64 = storage.getString(KEY_PASSWORD_HASH)
        if (storedUser.isNullOrBlank() || storedSaltB64.isNullOrBlank() || storedHashB64.isNullOrBlank()) {
            return publishResult(
                allowed = false,
                summary = "Set up a strong owner password before logging in.",
                speak = true,
                isAlert = false
            )
        }

        val salt = hexToBytes(storedSaltB64)
        val expectedHash = hexToBytes(storedHashB64)
        if (salt == null || expectedHash == null) {
            return publishResult(
                allowed = false,
                summary = "Stored credentials are unreadable. Please set a new strong password.",
                speak = true,
                isAlert = true
            )
        }
        val actualHash = hashPassword(password, salt)
        val userMatches = MessageDigest.isEqual(
            userCheck.second.lowercase(Locale.US).toByteArray(Charsets.UTF_8),
            storedUser.lowercase(Locale.US).toByteArray(Charsets.UTF_8)
        )
        val passMatches = MessageDigest.isEqual(actualHash, expectedHash)

        if (!userMatches || !passMatches) {
            return recordFailedLoginAttempt("Incorrect username or password", deviceId, nowMs, isAttack = false)
        }

        // Password verified — issue a single-use 6-digit OTP via SecureRandom.
        val otp = String.format(Locale.US, "%06d", secureRandom.nextInt(1_000_000))
        activeOtpHash = sha256(otp.toByteArray(Charsets.UTF_8))
        activeOtpExpiresAtMs = nowMs + OTP_TTL_MS

        _state.update {
            it.copy(
                passwordVerified = true,
                otpActive = true,
                otpExpiresAtMs = activeOtpExpiresAtMs,
                isAuthenticatedSession = false
            )
        }
        return publishResult(
            allowed = true,
            summary = "Step 1 verified. A 6-digit one-time code (OTP) was generated and expires in 5 minutes.",
            spokenOverride = "Password accepted. Please enter your 6-digit one-time code.",
            speak = true,
            isAlert = false,
            generatedOtpForDelivery = otp
        )
    }

    /**
     * Step 2 of two-step login: verifies single-use, unexpired 6-digit OTP in constant time.
     */
    fun verifyTwoStepOtp(
        enteredOtp: String,
        deviceId: String = "unknown_device",
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        wake(SecurityEventCategory.LOGIN, "OTP verification")
        val cur = _state.value
        if (cur.lockedUntilMs > nowMs) {
            val minsLeft = ((cur.lockedUntilMs - nowMs) / 60_000L) + 1L
            return publishResult(
                allowed = false,
                summary = "Login is locked for $minsLeft more minute(s) after $MAX_FAILED_ATTEMPTS failed attempts.",
                speak = true,
                isAlert = true
            )
        }

        val otpInjection = checkAndSanitizeInput(enteredOtp, "login_otp", nowMs)
        if (!otpInjection.first) {
            return recordFailedLoginAttempt(otpInjection.second, deviceId, nowMs, isAttack = true)
        }

        val expected = activeOtpHash
        if (!cur.otpActive || expected == null) {
            return publishResult(
                allowed = false,
                summary = "No active OTP challenge. Complete Step 1 (password) first.",
                speak = true,
                isAlert = false
            )
        }
        if (nowMs > activeOtpExpiresAtMs) {
            clearActiveOtp()
            return publishResult(
                allowed = false,
                summary = "OTP expired. Please sign in with your password again to get a new code.",
                speak = true,
                isAlert = false
            )
        }

        val clean = otpInjection.second
        if (!clean.matches(Regex("""^\d{6}$"""))) {
            return recordFailedLoginAttempt("OTP must be exactly 6 digits", deviceId, nowMs, isAttack = false)
        }

        val actual = sha256(clean.toByteArray(Charsets.UTF_8))
        if (!MessageDigest.isEqual(actual, expected)) {
            return recordFailedLoginAttempt("Incorrect OTP code", deviceId, nowMs, isAttack = false)
        }

        // Single-use OTP consumed and counters cleared.
        clearActiveOtp()
        storage.putInt(KEY_FAILED_ATTEMPTS, 0)
        storage.putLong(KEY_LOCKED_UNTIL_MS, 0L)
        _state.update {
            it.copy(
                passwordVerified = false,
                isAuthenticatedSession = true,
                failedAttempts = 0,
                lockedUntilMs = 0L
            )
        }
        return publishResult(
            allowed = true,
            summary = "Two-step login verified successfully for ${cur.ownerName}.",
            speak = true,
            isAlert = false
        )
    }

    private fun clearActiveOtp() {
        activeOtpHash = null
        activeOtpExpiresAtMs = 0L
        _state.update { it.copy(otpActive = false, otpExpiresAtMs = 0L) }
    }

    private fun recordFailedLoginAttempt(
        reason: String,
        deviceId: String,
        nowMs: Long,
        isAttack: Boolean
    ): SecurityActionResult {
        val nextAttempts = _state.value.failedAttempts + 1
        val shouldLock = nextAttempts >= MAX_FAILED_ATTEMPTS
        val lockUntil = if (shouldLock) nowMs + LOCKOUT_DURATION_MS else 0L
        storage.putInt(KEY_FAILED_ATTEMPTS, nextAttempts)
        storage.putLong(KEY_LOCKED_UNTIL_MS, lockUntil)
        if (shouldLock) {
            clearActiveOtp()
        }
        _state.update {
            it.copy(
                failedAttempts = nextAttempts,
                lockedUntilMs = lockUntil,
                isAuthenticatedSession = false
            )
        }

        var alert: SecurityEngineAlert? = null
        if (shouldLock || isAttack || nextAttempts >= 3) {
            wake(SecurityEventCategory.SUSPICIOUS_EVENT, "Repeated failed login ($nextAttempts/$MAX_FAILED_ATTEMPTS)")
            alert = buildAndRecordAlert(
                actorLabel = if (isAttack) "Attack attempt" else "Unknown login",
                deviceId = deviceId,
                target = "app_login",
                attemptedAction = if (shouldLock) {
                    "Locked out after $nextAttempts failed login attempts ($reason)"
                } else {
                    "Failed login $nextAttempts/$MAX_FAILED_ATTEMPTS ($reason)"
                },
                triggeredShutdown = false,
                nowMs = nowMs
            )
            onOwnerAlertNotification(alert)
        }

        val message = if (shouldLock) {
            "Login locked for 15 minutes after $MAX_FAILED_ATTEMPTS failed attempts."
        } else {
            "$reason. Failed attempt $nextAttempts of $MAX_FAILED_ATTEMPTS."
        }
        return publishResult(
            allowed = false,
            summary = message,
            speak = true,
            isAlert = shouldLock || isAttack,
            alert = alert
        )
    }

    // -------------------------------------------------------------------------
    // 3. Unknown Person / Device Alert (voice + notification with time & action)
    // -------------------------------------------------------------------------

    fun registerTrustedDevice(deviceId: String, ownerVerified: Boolean): SecurityActionResult {
        if (!ownerVerified) {
            return publishResult(
                allowed = false,
                summary = "Only the verified owner can trust a new device.",
                speak = true,
                isAlert = true
            )
        }
        val check = checkAndSanitizeInput(deviceId, "device_id")
        if (!check.first || check.second.isBlank()) {
            return publishResult(false, "Invalid device ID.", speak = true, isAlert = true)
        }
        val updated = _state.value.trustedDevices + check.second
        saveTrustedDevices(updated)
        _state.update { it.copy(trustedDevices = updated) }
        return publishResult(
            allowed = true,
            summary = "Device '${check.second}' added to trusted owner devices.",
            speak = true,
            isAlert = false
        )
    }

    fun reportAccessAttempt(
        actorLabel: String,
        deviceId: String,
        target: String,
        attemptedAction: String,
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        val cleanActor = checkAndSanitizeInput(actorLabel, "actor_label", nowMs).let { if (it.first) it.second else actorLabel.take(40) }
        val cleanDevice = checkAndSanitizeInput(deviceId, "device_id", nowMs).let { if (it.first) it.second else deviceId.take(40) }
        val cleanTarget = checkAndSanitizeInput(target, "access_target", nowMs).let { if (it.first) it.second else target.take(60) }
        val cleanAction = checkAndSanitizeInput(attemptedAction, "attempted_action", nowMs).let { if (it.first) it.second else attemptedAction.take(80) }

        if (_state.value.trustedDevices.contains(cleanDevice)) {
            return publishResult(
                allowed = true,
                summary = "Trusted device '$cleanDevice' accessed '$cleanTarget'.",
                speak = false,
                isAlert = false
            )
        }

        wake(SecurityEventCategory.SUSPICIOUS_EVENT, "Unknown device '$cleanDevice' tried '$cleanAction' on '$cleanTarget'")
        val alert = buildAndRecordAlert(
            actorLabel = cleanActor.ifBlank { "Unknown person" },
            deviceId = cleanDevice.ifBlank { "unknown_device" },
            target = cleanTarget.ifBlank { "app" },
            attemptedAction = cleanAction.ifBlank { "access attempt" },
            triggeredShutdown = false,
            nowMs = nowMs
        )
        onOwnerAlertNotification(alert)
        return publishResult(
            allowed = false,
            summary = alert.message,
            spokenOverride = "Alert ${_state.value.ownerName}! ${alert.actorLabel} on device ${alert.deviceId} tried ${alert.attemptedAction} on ${alert.target} at ${alert.formattedTime}.",
            speak = true,
            isAlert = true,
            alert = alert
        )
    }

    // -------------------------------------------------------------------------
    // 4. Auto Lockdown (Hack/Takeover ONLY) vs Self-Fix (Normal Errors)
    // -------------------------------------------------------------------------

    fun handleServerIncident(
        serverId: String,
        description: String,
        kind: SecurityIncidentKind,
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        val cleanServer = checkAndSanitizeInput(serverId, "server_id", nowMs).let {
            if (it.first && it.second.isNotBlank()) it.second else "unknown_server"
        }
        val cleanDesc = description.trim().ifBlank { "Unspecified incident" }
        val formattedTime = formatTimestamp(nowMs)

        if (kind == SecurityIncidentKind.NORMAL_ERROR) {
            // Normal errors: TRY SELF-FIX FIRST. Never shut down the server!
            val fixPlan = "Self-fix attempted on '$cleanServer': cleared transient error state, refreshed connection, queued health check (server stays ONLINE)."
            onServerSelfFixAttempt(cleanServer, fixPlan)
            _state.update { cur ->
                val updatedServers = cur.servers.toMutableMap().apply {
                    put(
                        cleanServer,
                        SecurityServerRecord(
                            serverId = cleanServer,
                            status = ManagedServerSecurityStatus.SELF_FIX_APPLIED,
                            lastIncidentNote = "Error: $cleanDesc | $fixPlan",
                            updatedAtFormatted = formattedTime
                        )
                    )
                }
                cur.copy(servers = updatedServers)
            }
            return publishResult(
                allowed = true,
                summary = "Normal error on '$cleanServer' ($cleanDesc). $fixPlan",
                speak = true,
                isAlert = false
            )
        }

        // Hack / takeover attempt: IMMEDIATELY shut down that server on its own & report to Azam!
        wake(SecurityEventCategory.SUSPICIOUS_EVENT, "Hack/takeover on $cleanServer")
        val updatedLocked = _state.value.lockedDownServers + cleanServer
        saveLockedServers(updatedLocked)
        val alert = buildAndRecordAlert(
            actorLabel = "Attacker / unauthorized takeover",
            deviceId = "remote_source",
            target = cleanServer,
            attemptedAction = "Hack/takeover attempt: $cleanDesc — server auto shut down",
            triggeredShutdown = true,
            nowMs = nowMs
        )
        _state.update { cur ->
            val updatedServers = cur.servers.toMutableMap().apply {
                put(
                    cleanServer,
                    SecurityServerRecord(
                        serverId = cleanServer,
                        status = ManagedServerSecurityStatus.SHUTDOWN,
                        lastIncidentNote = "AUTO SHUTDOWN at $formattedTime: $cleanDesc",
                        updatedAtFormatted = formattedTime
                    )
                )
            }
            cur.copy(
                servers = updatedServers,
                lockedDownServers = updatedLocked
            )
        }
        onServerShutdown(cleanServer, cleanDesc)
        onOwnerAlertNotification(alert)
        return publishResult(
            allowed = false,
            summary = "AUTO SHUTDOWN: Server '$cleanServer' was shut down at $formattedTime due to hack/takeover attempt ($cleanDesc). Owner notified.",
            spokenOverride = "Urgent alert ${_state.value.ownerName}! Hack attempt detected on server $cleanServer at $formattedTime. I shut that server down automatically.",
            speak = true,
            isAlert = true,
            alert = alert
        )
    }

    fun releaseServerLockdown(
        serverId: String,
        ownerVoiceFeatures: FloatArray,
        ownerConfirmed: Boolean,
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        val auth = verifyVoiceAndAuthorize(
            features = ownerVoiceFeatures,
            actionLabel = "Restart locked server $serverId",
            isBigAction = true,
            ownerConfirmed = ownerConfirmed,
            nowMs = nowMs
        )
        if (!auth.allowed) return auth

        return unlockServerAfterOwnerVerification(serverId, nowMs)
    }

    fun releaseServerLockdownWithVerifiedOwner(
        serverId: String,
        ownerConfirmed: Boolean,
        nowMs: Long = clockMs()
    ): SecurityActionResult {
        if (!_state.value.isAuthenticatedSession) {
            return publishResult(
                allowed = false,
                summary = "Complete two-step login or verify Azam's voice before releasing '$serverId'.",
                speak = true,
                isAlert = true
            )
        }
        if (!ownerConfirmed) {
            return publishResult(
                allowed = false,
                summary = "Explicit owner confirmation is required to unlock server '$serverId'.",
                speak = true,
                isAlert = false,
                requiresConfirmation = true
            )
        }
        return unlockServerAfterOwnerVerification(serverId, nowMs)
    }

    private fun unlockServerAfterOwnerVerification(serverId: String, nowMs: Long): SecurityActionResult {
        val formattedTime = formatTimestamp(nowMs)
        val updatedLocked = _state.value.lockedDownServers - serverId
        saveLockedServers(updatedLocked)
        _state.update { cur ->
            val updatedServers = cur.servers.toMutableMap().apply {
                put(
                    serverId,
                    SecurityServerRecord(
                        serverId = serverId,
                        status = ManagedServerSecurityStatus.ONLINE,
                        lastIncidentNote = "Unlocked by owner at $formattedTime.",
                        updatedAtFormatted = formattedTime
                    )
                )
            }
            cur.copy(
                servers = updatedServers,
                lockedDownServers = updatedLocked
            )
        }
        return publishResult(
            allowed = true,
            summary = "Server '$serverId' unlocked and marked ONLINE by ${_state.value.ownerName} at $formattedTime.",
            speak = true,
            isAlert = false
        )
    }

    // -------------------------------------------------------------------------
    // Helpers (formatting, alerts, crypto, vectors)
    // -------------------------------------------------------------------------

    private fun buildAndRecordAlert(
        actorLabel: String,
        deviceId: String,
        target: String,
        attemptedAction: String,
        triggeredShutdown: Boolean,
        nowMs: Long
    ): SecurityEngineAlert {
        val timeText = formatTimestamp(nowMs)
        val prefix = if (triggeredShutdown) "AUTO SHUTDOWN" else "UNKNOWN ACCESS ALERT"
        val alert = SecurityEngineAlert(
            timestampMs = nowMs,
            formattedTime = timeText,
            actorLabel = actorLabel,
            deviceId = deviceId,
            target = target,
            attemptedAction = attemptedAction,
            message = "[$timeText] $prefix — Actor: $actorLabel | Device: $deviceId | Target: $target | Tried: $attemptedAction",
            triggeredShutdown = triggeredShutdown
        )
        _state.update { cur ->
            cur.copy(alerts = (listOf(alert) + cur.alerts).take(40))
        }
        return alert
    }

    private fun publishResult(
        allowed: Boolean,
        summary: String,
        spokenOverride: String? = null,
        speak: Boolean,
        isAlert: Boolean,
        requiresConfirmation: Boolean = false,
        generatedOtpForDelivery: String? = null,
        alert: SecurityEngineAlert? = null
    ): SecurityActionResult {
        val now = clockMs()
        val spoken = spokenOverride ?: summary
        _state.update {
            it.copy(
                lastResultText = summary,
                lastResultTimestampMs = now,
                lastResultWasAlert = isAlert,
                liveCallPreserved = true
            )
        }
        if (speak) {
            onSpeakResult(spoken)
        }
        return SecurityActionResult(
            allowed = allowed,
            summary = summary,
            spokenText = spoken,
            requiresConfirmation = requiresConfirmation,
            generatedOtpForDelivery = generatedOtpForDelivery,
            alert = alert
        )
    }

    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun saveTrustedDevices(devices: Set<String>) {
        storage.putString(KEY_TRUSTED_DEVICES, devices.joinToString(","))
    }

    private fun saveLockedServers(servers: Set<String>) {
        storage.putString(KEY_LOCKED_SERVERS, servers.joinToString(","))
    }

    private fun formatTimestamp(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return fmt.format(Date(epochMs))
    }

    private fun normalizeVector(raw: FloatArray): FloatArray {
        val mag = vectorMagnitude(raw)
        if (mag < 1e-6f) return raw.copyOf()
        return FloatArray(raw.size) { i -> raw[i] / mag }
    }

    private fun vectorMagnitude(v: FloatArray): Float {
        var sum = 0.0
        for (x in v) sum += x * x
        return sqrt(sum).toFloat()
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var magA = 0.0
        var magB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            magA += a[i] * a[i]
            magB += b[i] * b[i]
        }
        val denom = sqrt(magA) * sqrt(magB)
        return if (denom < 1e-8) 0f else abs(dot / denom).toFloat().coerceIn(0f, 1f)
    }

    private fun encodeVector(v: FloatArray): String = v.joinToString(",")

    private fun decodeVector(raw: String): FloatArray? = try {
        val parts = raw.split(",").map { it.trim().toFloat() }
        parts.toFloatArray()
    } catch (_: Exception) {
        null
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(hexChars[v ushr 4])
            out.append(hexChars[v and 0x0F])
        }
        return out.toString()
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        return try {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    companion object {
        const val UNKNOWN_VOICE_REFUSAL = "Sorry, I only take orders from my owner."
        const val MIN_PASSWORD_LENGTH = 12
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 15L * 60_000L
        const val OTP_TTL_MS = 5L * 60_000L
        const val VOICE_FEATURE_DIM = 16

        private const val PBKDF2_ITERATIONS = 120_000
        private const val PBKDF2_KEY_BITS = 256
        private const val SALT_BYTES = 16

        private const val KEY_VOICE_VECTOR = "owner_voice_vector"
        private const val KEY_OWNER_USERNAME = "owner_username"
        private const val KEY_PASSWORD_SALT = "owner_password_salt"
        private const val KEY_PASSWORD_HASH = "owner_password_hash"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKED_UNTIL_MS = "locked_until_ms"
        private const val KEY_TRUSTED_DEVICES = "trusted_devices"
        private const val KEY_LOCKED_SERVERS = "locked_servers"

        private val INJECTION_PATTERNS: List<Pair<Regex, String>> = listOf(
            Regex("""(?i)\b(union\s+select|drop\s+table|delete\s+from|insert\s+into|update\s+\w+\s+set|alter\s+table|exec\s*\()""") to "SQL injection",
            Regex("""(?i)('|"|`)\s*(or|and)\s*('?\w+'?\s*=\s*'?\w+'?|true|1\s*=\s*1)""") to "SQL boolean injection",
            Regex("""(?i)(--|/\*|\*/|;\s*drop|;\s*select)""") to "SQL comment/stacked query",
            Regex("""(?i)\{\s*["']?\$(gt|gte|lt|lte|ne|eq|in|nin|where|regex|expr|or|and)["']?\s*:""") to "NoSQL operator injection",
            Regex("""(?i)(<\s*script|javascript:|onerror\s*=|onload\s*=|eval\s*\()""") to "script/XSS injection",
            Regex("""(?i)(;\s*(rm|cat|wget|curl|chmod|sh|bash)\b|&&\s*\w+|\|\|\s*\w+|\|\s*(bash|sh)\b|\$\([^)]+\)|`[^`]+`)""") to "command injection",
            Regex("""(\.\./|\.\.\\)""") to "path traversal"
        )
    }
}
