package com.example

import com.example.ai.RaniCorePersona
import com.example.ai.RaniGeminiRepository
import com.example.engine.AgencyRulesConfig
import com.example.engine.CustomerDealingEngine
import com.example.engine.CustomerFinderEngine
import com.example.engine.DealRulesConfig
import com.example.engine.MasterControllerEngine
import com.example.engine.MasterRouteKind
import com.example.engine.RoomAdminEngine
import com.example.engine.RoomLanguage
import com.example.engine.RoomParticipant
import com.example.engine.RoomVoicesEngine
import com.example.engine.SecurityAlertEvent
import com.example.engine.SecurityAlertSeverity
import com.example.engine.SecurityGuardEngine
import com.example.engine.ToolCallingEngine
import com.example.engine.VoiceBiometricMatcher
import com.example.engine.VoiceMatchResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FiveNewEnginesTest {

    @Test
    fun securityGuardEnforcesVoiceLockTwoStepInjectionAndAutoLockdown() {
        val alerts = mutableListOf<SecurityAlertEvent>()
        val lockedServers = mutableListOf<Pair<String, String>>()
        val guard = SecurityGuardEngine(
            onSpeakAndScreenAlert = { alerts.add(it) },
            onServerLockdownRequested = { id, reason -> lockedServers.add(id to reason) }
        )

        // Unknown voice/session rejected and alerted
        val (allowedUnknown, refusal) = guard.checkCommandSpeakerAllowed(
            isVerifiedOwnerSession = false,
            speakerHint = "stranger"
        )
        assertFalse(allowedUnknown)
        assertTrue(refusal.contains("Azam sir"))
        assertEquals(1, guard.state.value.rejectedUnknownVoiceCount)
        assertEquals(1, alerts.size)

        // Verified owner session allowed when acoustic matcher is still placeholder
        val (allowedOwner, _) = guard.checkCommandSpeakerAllowed(isVerifiedOwnerSession = true)
        assertTrue(allowedOwner)

        // Plugged-in VoiceBiometricMatcher overrides fallback when enrolled
        guard.recordOwnerVoiceEnrollmentSample()
        guard.recordOwnerVoiceEnrollmentSample()
        assertTrue(guard.recordOwnerVoiceEnrollmentSample())
        guard.attachBiometricMatcher(object : VoiceBiometricMatcher {
            override fun verifyOwnerVoice(pcmSample: ByteArray, enrolledProfileId: String): VoiceMatchResult {
                return if (pcmSample.firstOrNull() == 1.toByte()) {
                    VoiceMatchResult(true, 0.95f, "Azam", "Match")
                } else {
                    VoiceMatchResult(false, 0.22f, "Unknown", "Mismatch")
                }
            }
        })
        assertTrue(guard.checkCommandSpeakerAllowed(false, byteArrayOf(1)).first)
        assertFalse(guard.checkCommandSpeakerAllowed(true, byteArrayOf(9)).first)

        // Strong password rules
        assertFalse(guard.validateStrongPassword("password123").isStrong)
        assertFalse(guard.validateStrongPassword("Short1!").isStrong)
        val strong = "Rani@Secure#2026!"
        assertTrue(guard.validateStrongPassword(strong).isStrong)

        // 2-step OTP flow
        val now = 100_000L
        val (step1Ok, otp) = guard.beginTwoStepLogin(strong, nowMs = now)
        assertTrue(step1Ok)
        assertNotNull(otp)
        assertTrue(otp!!.matches(Regex("""^\d{6}$""")))
        assertFalse(guard.verifyTwoStepOtp("000000", nowMs = now + 1000L).first)
        assertTrue(guard.verifyTwoStepOtp(otp, nowMs = now + 2000L).first)

        // Injection screening blocks SQLi, NoSQL, XSS, CMD injection
        assertFalse(guard.sanitizeAndCheckInjection("admin' OR '1'='1", "login").first)
        assertFalse(guard.sanitizeAndCheckInjection("{\"\$ne\": null}", "db_query").first)
        assertFalse(guard.sanitizeAndCheckInjection("<script>alert(1)</script>", "form").first)
        assertFalse(guard.sanitizeAndCheckInjection("test; rm -rf /", "cmd").first)
        assertTrue(guard.sanitizeAndCheckInjection("Hello Azam sir room 12", "chat").first)
        assertEquals(4, guard.state.value.blockedInjectionCount)

        // Auto lockdown triggers on takeover/hack attempt & releases cleanly
        val event = guard.reportIntrusionAttempt(
            serverId = "railway_primary",
            sourceLabel = "unknown_ip",
            reason = "Privilege takeover attempt",
            severity = SecurityAlertSeverity.TAKEOVER_OR_HACK
        )
        assertTrue(event.autoLockedDown)
        assertTrue("railway_primary" in guard.state.value.lockedServers)
        assertEquals("railway_primary", lockedServers.single().first)

        guard.releaseServerLockdown("railway_primary")
        assertFalse("railway_primary" in guard.state.value.lockedServers)
    }

    @Test
    fun customerFinderStoresDeduplicatesAndReportsSeparatelyFromCreators() {
        val finder = CustomerFinderEngine()
        assertTrue(finder.state.value.separationNote.contains("6 Creator Agents"))

        finder.addManualLeadPlace(
            platform = "Facebook",
            groupName = "Live Audio Host Pakistan",
            note = "Active voice room hosts",
            url = "https://example.com/group"
        )
        // Unsafe non-HTTPS link dropped
        finder.addManualLeadPlace(
            platform = "Telegram",
            groupName = "Gulf Voice Rooms",
            note = "Arabic hosts",
            url = "http://insecure.example.com"
        )
        assertEquals(2, finder.state.value.communities.size)
        assertNull(finder.state.value.communities.first { it.platform == "Telegram" }.url)

        val report = finder.buildSummaryReport()
        assertTrue(report.contains("separate from 6 Creator Agents"))
        assertTrue(report.contains("Live Audio Host Pakistan"))
        assertTrue(report.contains("Gulf Voice Rooms"))
    }

    @Test
    fun customerDealingEscalatesUnfilledOrOutOfRuleAndRepliesInsideRules() {
        val dealing = CustomerDealingEngine()
        assertTrue(dealing.state.value.rules.hasUnfilledCoreTerms())

        // Escalates pricing when placeholders aren't filled in yet
        val heldUnfilled = dealing.handleCustomerInquiry("Ali", "What is your coin rate and reseller package?")
        assertTrue(heldUnfilled.escalatedToOwner)
        assertTrue(heldUnfilled.raniDraftOrReply.contains("HELD FOR AZAM SIR"))

        // Fill in official terms
        dealing.updateRules(
            DealRulesConfig(
                appPitchSummary = "Rani Live Rooms",
                coinRate = "1000 coins = 500 PKR",
                bonusPerCoins = "100 bonus per 1000 coins",
                resellerConditions = "Min 10,000 coins bundle",
                refundPolicy = "No refund after coins delivered",
                maxAutoDiscountPercent = 0
            )
        )
        assertFalse(dealing.state.value.rules.hasUnfilledCoreTerms())

        val okReply = dealing.handleCustomerInquiry("Sara", "Tell me your coin rate and reseller package")
        assertFalse(okReply.escalatedToOwner)
        assertTrue(okReply.raniDraftOrReply.contains("1000 coins = 500 PKR"))

        // Out-of-rule discount request still escalates before replying
        val heldDiscount = dealing.handleCustomerInquiry("Bilal", "Can you give me a special discount and free coins?")
        assertTrue(heldDiscount.escalatedToOwner)
        assertEquals(2, dealing.state.value.escalations.size)
        dealing.resolveEscalation(dealing.state.value.escalations.first().id, "Approved 5%")
        assertTrue(dealing.state.value.escalations.first().status.startsWith("resolved:"))
    }

    @Test
    fun roomVoicesCapsAtFiftyManagesTurnsAndCallsOverlappingByNameIdMic() {
        val engine = RoomVoicesEngine()
        engine.setRoom("room_01")

        // Fill 50 users
        for (i in 1..50) {
            val (added, _) = engine.upsertParticipant(
                RoomParticipant(userId = "u$i", displayName = "User$i", micNumber = i)
            )
            assertTrue("Expected user $i to be added", added)
        }
        // 51st rejected
        assertFalse(
            engine.upsertParticipant(RoomParticipant(userId = "u51", displayName = "User51", micNumber = 51)).first
        )

        // Turn queue works
        val queued = engine.requestTurn("u3")
        assertTrue(queued.contains("User3 (ID: u3, Mic #3)"))

        // Simultaneous speech calls each by Name + ID + Mic #
        val callout = engine.updateSpeakingSnapshot(
            mapOf("u2" to 0.7f, "u5" to 0.9f, "u8" to 0.6f)
        )
        assertTrue(callout.contains("Multiple speakers at once"))
        assertTrue(callout.contains("User5 (ID: u5, Mic #5)"))
        assertTrue(callout.contains("User2 (ID: u2, Mic #2)"))
        assertTrue(callout.contains("User8 (ID: u8, Mic #8)"))
        assertEquals("u5", engine.state.value.activeSpeaker?.userId)
        assertEquals(3, engine.state.value.overlappingSpeakers.size)
    }

    @Test
    fun roomAdminSupportsMultipleRoomsPlaceholderConnectorAndEscalation() = runBlocking {
        val admin = RoomAdminEngine()
        assertTrue(admin.state.value.connectorPlaceholderActive)

        val r1 = admin.registerRoom("https://rooms.example.com/room_alpha", "rani_admin_1")
        val r2 = admin.registerRoom("room_beta", "rani_admin_2")
        assertNotNull(r1)
        assertNotNull(r2)
        assertEquals("PLACEHOLDER_NOT_CONNECTED", r1!!.connectionStatus)
        assertEquals("rani_shared_brain_v1", r1.sharedBrainId)
        assertEquals("rani_shared_brain_v1", r2!!.sharedBrainId)
        assertEquals(2, admin.state.value.managedRooms.size)

        admin.updateAgencyRules(
            AgencyRulesConfig(
                ownerAndAdminRoles = "Owner manages bans & payouts",
                hostRolesAndRules = "Host streams 2 hours daily",
                agentAndResellerRoles = "Agent earns 10% commission",
                roomRulesAndBanPolicy = "No abusive language"
            )
        )

        val routine = admin.processRoomSupportOrQuestion(
            roomId = "room_alpha",
            userLabel = "Hassan",
            userLanguage = RoomLanguage.ARABIC,
            message = "What are the host rules?",
            urduTranslation = "ہوسٹ کے اصول کیا ہیں؟"
        )
        assertFalse(routine.escalatedToHumanAdmin)
        assertTrue(routine.raniAnswer.contains("Host streams 2 hours daily"))
        assertEquals("ہوسٹ کے اصول کیا ہیں؟", routine.urduTranslationForOwner)

        val escalated = admin.processRoomSupportOrQuestion(
            roomId = "room_beta",
            userLabel = "Maria",
            userLanguage = RoomLanguage.FILIPINO,
            message = "Please ban this user and refund my payment",
            urduTranslation = "اس صارف کو بین کریں اور رقم واپس کریں"
        )
        assertTrue(escalated.escalatedToHumanAdmin)
        assertEquals("ESCALATED_TO_ADMIN", escalated.status)
    }

    @Test
    fun masterRoutingPersonaAndSleepingToolRegistryAreWiredForAllFiveEngines() {
        assertEquals("security_guard_check", MasterControllerEngine.routeDirective("Check security guard voice lock").target)
        assertEquals("customer_finder_scan", MasterControllerEngine.routeDirective("Run customer finder for live communities").target)
        assertEquals("customer_dealing_handle", MasterControllerEngine.routeDirective("Handle customer deal reseller coin rate").target)
        assertEquals("room_voices_floor", MasterControllerEngine.routeDirective("Check room voice mic number whose turn").target)
        assertEquals("room_admin_manage", MasterControllerEngine.routeDirective("Handle room admin complaint and agency role").target)
        assertEquals(MasterRouteKind.INVOKE_TOOL, MasterControllerEngine.routeDirective("Room admin support").kind)

        assertEquals("security_guard", RaniCorePersona.pickEngineForPrompt("two step login injection lockdown"))
        assertEquals("customer_finder", RaniCorePersona.pickEngineForPrompt("find communities for my app"))
        assertEquals("customer_dealing", RaniCorePersona.pickEngineForPrompt("explain coin rate and reseller deal"))
        assertEquals("room_voices", RaniCorePersona.pickEngineForPrompt("room voice whose turn mic number"))
        assertEquals("room_admin", RaniCorePersona.pickEngineForPrompt("room admin complaint ticket"))

        val toolReg = ToolCallingEngine.defaultToolRegistry().associateBy { it.name }
        val declared = RaniGeminiRepository.declaredGeminiToolNames()
        val fiveTools = listOf(
            "security_guard_check",
            "customer_finder_scan",
            "customer_dealing_handle",
            "room_voices_floor",
            "room_admin_manage"
        )
        fiveTools.forEach { name ->
            assertTrue("Missing tool $name in registry", name in toolReg)
            assertFalse("Tool $name must start sleeping (enabled=false)", toolReg[name]!!.enabled)
            assertTrue("Missing tool $name in Gemini declarations", name in declared)
        }
    }
}
