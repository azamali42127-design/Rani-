package com.example

import com.example.engine.InMemorySecurityEngineStorage
import com.example.engine.ManagedServerSecurityStatus
import com.example.engine.MasterControllerEngine
import com.example.engine.MasterRouteKind
import com.example.engine.SecurityEngine
import com.example.engine.SecurityEngineAlert
import com.example.engine.SecurityEventCategory
import com.example.engine.SecurityIncidentKind
import com.example.engine.SecurityWakeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class SecurityEngineTest {

    private fun ownerVector(): FloatArray = FloatArray(SecurityEngine.VOICE_FEATURE_DIM) { i ->
        when (i) {
            0 -> 0.90f
            1 -> 0.70f
            2 -> 0.45f
            3 -> 0.85f
            4 -> 0.30f
            5 -> 0.60f
            else -> 0.15f + (i % 3) * 0.05f
        }
    }

    private fun strangerVector(): FloatArray = FloatArray(SecurityEngine.VOICE_FEATURE_DIM) { i ->
        when (i) {
            0 -> 0.05f
            1 -> 0.10f
            2 -> 0.95f
            3 -> 0.10f
            4 -> 0.90f
            5 -> 0.08f
            else -> 0.80f - (i % 4) * 0.15f
        }
    }

    private fun synthPcm16(freqHz: Double, amplitude: Double, sampleRateHz: Int = 16000, durationMs: Int = 120): ByteArray {
        val count = (sampleRateHz * durationMs) / 1000
        val buf = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            // Envelope modulation gives distinct band profiles across frequencies
            val env = 0.5 + 0.5 * sin(2.0 * PI * (if (freqHz < 300.0) 12.0 else 45.0) * i / sampleRateHz)
            val sample = (sin(2.0 * PI * freqHz * i / sampleRateHz) * amplitude * env * 32767.0).toInt().coerceIn(-32768, 32767)
            buf.putShort(sample.toShort())
        }
        return buf.array()
    }

    @Test
    fun voiceRecognition_enrollsOnce_acceptsOwner_refusesStranger_andGatesBigActions() {
        val spoken = mutableListOf<String>()
        val alerts = mutableListOf<SecurityEngineAlert>()
        val engine = SecurityEngine(
            storage = InMemorySecurityEngineStorage(),
            onSpeakResult = { spoken.add(it) },
            onOwnerAlertNotification = { alerts.add(it) }
        )

        val enrollFirst = engine.enrollOwnerVoice(ownerVector())
        assertTrue(enrollFirst.allowed)
        assertTrue(engine.state.value.ownerVoiceEnrolled)

        // Cannot silently overwrite saved owner voice sample
        val enrollSecond = engine.enrollOwnerVoice(strangerVector())
        assertFalse(enrollSecond.allowed)

        // Normal action by owner succeeds
        val ownerNormal = engine.verifyVoiceAndAuthorize(
            features = ownerVector(),
            actionLabel = "Check status",
            isBigAction = false,
            ownerConfirmed = false
        )
        assertTrue(ownerNormal.allowed)

        // Stranger gets exact polite refusal + immediate alert
        val strangerTry = engine.verifyVoiceAndAuthorize(
            features = strangerVector(),
            actionLabel = "Send money",
            isBigAction = true,
            ownerConfirmed = true
        )
        assertFalse(strangerTry.allowed)
        assertEquals(SecurityEngine.UNKNOWN_VOICE_REFUSAL, strangerTry.spokenText)
        assertTrue(strangerTry.summary.contains("Sorry, I only take orders from my owner."))
        assertEquals(1, alerts.size)
        assertEquals(1, engine.state.value.rejectedVoiceCount)
        assertTrue(spoken.contains(SecurityEngine.UNKNOWN_VOICE_REFUSAL))

        // Big action with owner voice WITHOUT confirmation is blocked
        val bigNoConfirm = engine.verifyVoiceAndAuthorize(
            features = ownerVector(),
            actionLabel = "Send money 5000",
            isBigAction = true,
            ownerConfirmed = false
        )
        assertFalse(bigNoConfirm.allowed)
        assertTrue(bigNoConfirm.requiresConfirmation)

        // Big action with owner voice AND explicit confirmation is allowed
        val bigConfirmed = engine.verifyVoiceAndAuthorize(
            features = ownerVector(),
            actionLabel = "Send money 5000",
            isBigAction = true,
            ownerConfirmed = true
        )
        assertTrue(bigConfirmed.allowed)
        assertTrue(engine.state.value.liveCallPreserved)
    }

    @Test
    fun voiceRecognition_extractsDistinctFeaturesFromLivePcmAndKeepsCallPreserved() {
        val engine = SecurityEngine(storage = InMemorySecurityEngineStorage())
        val lowVoice = synthPcm16(freqHz = 140.0, amplitude = 0.65)
        val highVoice = synthPcm16(freqHz = 1900.0, amplitude = 0.65)

        val enroll = engine.enrollOwnerVoiceFromPcm(lowVoice)
        assertTrue(enroll.allowed)

        val sameOwner = engine.verifyVoiceFromPcm(
            pcm16Le = lowVoice,
            actionLabel = "Read notes",
            isBigAction = false,
            ownerConfirmed = false
        )
        assertTrue(sameOwner.allowed)

        val otherVoice = engine.verifyVoiceFromPcm(
            pcm16Le = highVoice,
            actionLabel = "Transfer funds",
            isBigAction = true,
            ownerConfirmed = true
        )
        // High-frequency tone produces a different feature profile -> either refused or flagged cleanly
        assertFalse(otherVoice.allowed)
        assertEquals(SecurityEngine.UNKNOWN_VOICE_REFUSAL, otherVoice.spokenText)
        assertTrue(engine.state.value.liveCallPreserved)
    }

    @Test
    fun twoStepLogin_enforcesStrongPassword_saltedHash_otpLifecycle_andInjectionDefense() {
        var now = 1_700_000_000_000L
        val storage = InMemorySecurityEngineStorage()
        val alerts = mutableListOf<SecurityEngineAlert>()
        val engine = SecurityEngine(
            storage = storage,
            onOwnerAlertNotification = { alerts.add(it) },
            clockMs = { now }
        )

        // Weak passwords rejected
        assertFalse(engine.validateStrongPassword("short1!").isStrong)
        assertFalse(engine.validateStrongPassword("azamSuper#9911").isStrong) // contains username
        assertFalse(engine.validateStrongPassword("Password1234!").isStrong) // common word
        assertFalse(engine.validateStrongPassword("StrongPassNoSymbol12").isStrong)

        // Strong password accepted & never stored as plaintext
        val strongPass = "R!verVault#8429q"
        val setup = engine.setupOwnerCredentials("azam", strongPass, deviceId = "azam_phone", nowMs = now)
        assertTrue(setup.allowed)
        val storedHash = storage.getString("owner_password_hash").orEmpty()
        assertTrue(storedHash.isNotBlank())
        assertFalse(storedHash.contains(strongPass))

        // Injection attacks blocked on login & DB fields
        val sqli = engine.beginTwoStepLogin("azam' OR '1'='1", strongPass, deviceId = "bad_dev", nowMs = now)
        assertFalse(sqli.allowed)
        val nosql = engine.checkAndSanitizeInput("{\"\$ne\": \"\"}", "db_query", nowMs = now)
        assertFalse(nosql.first)
        val cmdi = engine.checkAndSanitizeInput("ok; rm -rf /", "db_cmd", nowMs = now)
        assertFalse(cmdi.first)
        val xss = engine.checkAndSanitizeInput("<script>alert(1)</script>", "db_note", nowMs = now)
        assertFalse(xss.first)
        val traversal = engine.checkAndSanitizeInput("../../etc/passwd", "db_path", nowMs = now)
        assertFalse(traversal.first)
        assertTrue(engine.state.value.blockedInjectionCount >= 5)
        assertTrue(alerts.isNotEmpty())

        // Reset via fresh engine for clean OTP lifecycle test
        val freshStorage = InMemorySecurityEngineStorage()
        val otpEngine = SecurityEngine(storage = freshStorage, clockMs = { now })
        assertTrue(otpEngine.setupOwnerCredentials("azam", strongPass, nowMs = now).allowed)

        // Step 1 valid password -> 6-digit OTP issued
        val step1 = otpEngine.beginTwoStepLogin("azam", strongPass, deviceId = "azam_phone", nowMs = now)
        assertTrue(step1.allowed)
        val otp = step1.generatedOtpForDelivery
        assertNotNull(otp)
        assertTrue(otp!!.matches(Regex("""^\d{6}$""")))

        // Wrong OTP fails
        val wrongOtp = otpEngine.verifyTwoStepOtp(if (otp == "000000") "111111" else "000000", nowMs = now)
        assertFalse(wrongOtp.allowed)

        // Expired OTP fails
        val expiredStep1 = otpEngine.beginTwoStepLogin("azam", strongPass, nowMs = now)
        val expiredOtp = expiredStep1.generatedOtpForDelivery!!
        val expiredVerify = otpEngine.verifyTwoStepOtp(expiredOtp, nowMs = now + SecurityEngine.OTP_TTL_MS + 1000L)
        assertFalse(expiredVerify.allowed)

        // Valid OTP succeeds & cannot be reused
        val freshStep1 = otpEngine.beginTwoStepLogin("azam", strongPass, nowMs = now)
        val goodOtp = freshStep1.generatedOtpForDelivery!!
        val okVerify = otpEngine.verifyTwoStepOtp(goodOtp, nowMs = now + 5000L)
        assertTrue(okVerify.allowed)
        assertTrue(otpEngine.state.value.isAuthenticatedSession)
        val reuseVerify = otpEngine.verifyTwoStepOtp(goodOtp, nowMs = now + 6000L)
        assertFalse(reuseVerify.allowed)
    }

    @Test
    fun loginLockout_locksStrictlyAfterFiveFailedAttempts() {
        var now = 1_700_000_000_000L
        val alerts = mutableListOf<SecurityEngineAlert>()
        val engine = SecurityEngine(
            storage = InMemorySecurityEngineStorage(),
            onOwnerAlertNotification = { alerts.add(it) },
            clockMs = { now }
        )
        val strongPass = "G!ardLock#5582m"
        assertTrue(engine.setupOwnerCredentials("azam", strongPass, nowMs = now).allowed)

        for (attempt in 1..4) {
            val fail = engine.beginTwoStepLogin("azam", "WrongPass#$attempt!Aa", nowMs = now)
            assertFalse(fail.allowed)
            assertEquals(0L, engine.state.value.lockedUntilMs)
        }
        // 5th failed try triggers lockout
        val fifthFail = engine.beginTwoStepLogin("azam", "WrongPass#5!Aa", nowMs = now)
        assertFalse(fifthFail.allowed)
        assertTrue(engine.state.value.lockedUntilMs > now)
        assertTrue(fifthFail.summary.contains("locked", ignoreCase = true))
        assertTrue(alerts.isNotEmpty())

        // Even the RIGHT password is blocked during lockout
        val blockedValid = engine.beginTwoStepLogin("azam", strongPass, nowMs = now + 60_000L)
        assertFalse(blockedValid.allowed)
        assertNull(blockedValid.generatedOtpForDelivery)

        // After lockout window expires, valid login works again
        now += SecurityEngine.LOCKOUT_DURATION_MS + 1000L
        val afterUnlock = engine.beginTwoStepLogin("azam", strongPass, nowMs = now)
        assertTrue(afterUnlock.allowed)
        assertNotNull(afterUnlock.generatedOtpForDelivery)
    }

    @Test
    fun unknownPersonAlert_notifiesOwnerByVoiceAndNotificationWithTimeAndAction() {
        val now = 1_700_000_000_000L
        val spoken = mutableListOf<String>()
        val alerts = mutableListOf<SecurityEngineAlert>()
        val engine = SecurityEngine(
            storage = InMemorySecurityEngineStorage(),
            onSpeakResult = { spoken.add(it) },
            onOwnerAlertNotification = { alerts.add(it) },
            clockMs = { now }
        )

        // Trust Azam's own phone
        assertTrue(engine.registerTrustedDevice("azam_pixel_9", ownerVerified = true).allowed)
        val trustedAccess = engine.reportAccessAttempt("Azam", "azam_pixel_9", "app", "Open dashboard", now)
        assertTrue(trustedAccess.allowed)
        assertEquals(0, alerts.size)

        // Unknown device triggers voice + notification alert with time & attempted action
        val intruder = engine.reportAccessAttempt(
            actorLabel = "Stranger",
            deviceId = "unknown_laptop_77",
            target = "billing_server",
            attemptedAction = "Export user database",
            nowMs = now
        )
        assertFalse(intruder.allowed)
        assertEquals(1, alerts.size)
        val alert = alerts.first()
        assertTrue(alert.formattedTime.isNotBlank())
        assertTrue(alert.message.contains("Export user database"))
        assertTrue(alert.message.contains("billing_server"))
        assertTrue(spoken.last().contains("Export user database"))
        assertTrue(spoken.last().contains(alert.formattedTime))
        assertEquals(SecurityWakeState.AWAKE, engine.state.value.wakeState)
    }

    @Test
    fun autoLockdown_selfFixesNormalErrors_shutsDownOnlyOnHackAttempts() {
        val shutdowns = mutableListOf<String>()
        val selfFixes = mutableListOf<String>()
        val alerts = mutableListOf<SecurityEngineAlert>()
        val engine = SecurityEngine(
            storage = InMemorySecurityEngineStorage(),
            onOwnerAlertNotification = { alerts.add(it) },
            onServerShutdown = { id, _ -> shutdowns.add(id) },
            onServerSelfFixAttempt = { id, _ -> selfFixes.add(id) }
        )
        assertTrue(engine.enrollOwnerVoice(ownerVector()).allowed)

        // Normal error -> self-fix first, NO shutdown!
        val normalRes = engine.handleServerIncident(
            serverId = "api-server-1",
            description = "503 timeout spike",
            kind = SecurityIncidentKind.NORMAL_ERROR
        )
        assertTrue(normalRes.allowed)
        assertEquals(listOf("api-server-1"), selfFixes)
        assertTrue(shutdowns.isEmpty())
        assertFalse(engine.state.value.lockedDownServers.contains("api-server-1"))
        assertEquals(ManagedServerSecurityStatus.SELF_FIX_APPLIED, engine.state.value.servers["api-server-1"]?.status)

        // Hack / takeover attempt -> auto shutdown ONLY that server + report owner!
        val hackRes = engine.handleServerIncident(
            serverId = "payments-server-2",
            description = "Root privilege escalation exploit",
            kind = SecurityIncidentKind.HACK_OR_TAKEOVER
        )
        assertFalse(hackRes.allowed)
        assertEquals(listOf("payments-server-2"), shutdowns)
        assertTrue(engine.state.value.lockedDownServers.contains("payments-server-2"))
        assertEquals(ManagedServerSecurityStatus.SHUTDOWN, engine.state.value.servers["payments-server-2"]?.status)
        assertTrue(alerts.any { it.triggeredShutdown && it.target == "payments-server-2" })

        // Releasing lockdown fails for stranger or unconfirmed owner, succeeds for confirmed owner
        assertFalse(engine.releaseServerLockdown("payments-server-2", strangerVector(), ownerConfirmed = true).allowed)
        assertFalse(engine.releaseServerLockdown("payments-server-2", ownerVector(), ownerConfirmed = false).allowed)
        assertTrue(engine.releaseServerLockdown("payments-server-2", ownerVector(), ownerConfirmed = true).allowed)
        assertFalse(engine.state.value.lockedDownServers.contains("payments-server-2"))
        assertEquals(ManagedServerSecurityStatus.ONLINE, engine.state.value.servers["payments-server-2"]?.status)
    }

    @Test
    fun wakeRuleAndMasterRouting_sleepsOnPlainChat_wakesOnlyOnSecurityEvents() {
        val engine = SecurityEngine(storage = InMemorySecurityEngineStorage())
        assertEquals(SecurityWakeState.SLEEPING, engine.state.value.wakeState)

        // Plain chat keeps engine sleeping
        assertFalse(engine.shouldWakeFor(SecurityEventCategory.PLAIN_CHAT))
        assertFalse(engine.onSystemEvent(SecurityEventCategory.PLAIN_CHAT, "Hello Rani"))
        assertEquals(SecurityWakeState.SLEEPING, engine.state.value.wakeState)

        // Login wakes it
        assertTrue(engine.onSystemEvent(SecurityEventCategory.LOGIN, "User opened login"))
        assertEquals(SecurityWakeState.AWAKE, engine.state.value.wakeState)
        engine.putToSleep()
        assertEquals(SecurityWakeState.SLEEPING, engine.state.value.wakeState)

        // Big action wakes it
        assertTrue(engine.onSystemEvent(SecurityEventCategory.BIG_ACTION, "Send money"))
        assertEquals(SecurityWakeState.AWAKE, engine.state.value.wakeState)
        engine.putToSleep()

        // Suspicious event wakes it
        assertTrue(engine.onSystemEvent(SecurityEventCategory.SUSPICIOUS_EVENT, "Unknown device"))
        assertEquals(SecurityWakeState.AWAKE, engine.state.value.wakeState)

        // Master Controller routes Security Engine commands properly
        val route = MasterControllerEngine.routeDirective("Open security engine status")
        assertEquals(MasterRouteKind.INVOKE_TOOL, route.kind)
        assertEquals("security_engine_manage", route.target)
    }
}
