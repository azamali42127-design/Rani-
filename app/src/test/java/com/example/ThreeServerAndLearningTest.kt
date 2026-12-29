package com.example

import com.example.engine.CommanderTaskState
import com.example.engine.DetectedUserLanguage
import com.example.engine.MasterMindLearningEngine
import com.example.engine.TaskRoutingDomain
import com.example.engine.ThreeServerHealth
import com.example.engine.ThreeServerLoadBalancer
import com.example.engine.ThreeServerRole
import com.example.network.RaniFlyBackendClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreeServerAndLearningTest {

    private fun healthyRes(latency: Long = 40L): RaniFlyBackendClient.BackendApiResult.Success<RaniFlyBackendClient.BackendHealthResponse> =
        RaniFlyBackendClient.BackendApiResult.Success(
            RaniFlyBackendClient.BackendHealthResponse(
                healthy = true,
                status = "HEALTHY",
                version = "test",
                serverTime = "2026-12-28T00:00:00Z",
                httpCode = 200,
                latencyMs = latency
            ),
            httpCode = 200,
            latencyMs = latency
        )

    private fun failRes(code: Int = 503, msg: String = "Service unavailable"): RaniFlyBackendClient.BackendApiResult.Failure =
        RaniFlyBackendClient.BackendApiResult.Failure(
            message = msg,
            httpCode = code,
            isNetworkOrTimeout = (code == 0)
        )

    @Test
    fun initialThreeServerStateIsHonestAndIndependent() {
        val lb = ThreeServerLoadBalancer()
        val st = lb.state.value
        assertEquals(3, st.servers.size)
        assertEquals("NOT_CONFIGURED", st.webrtcStatus)
        assertTrue(st.mediaSessionContinuityNote.contains("NOT promised"))
        assertTrue(st.servers.all { it.health == ThreeServerHealth.NOT_CHECKED })
        assertEquals(3, st.servers.map { it.url }.toSet().size)
    }

    @Test
    fun urlUpdateValidatesHttpsIndependentlyPerServer() {
        val lb = ThreeServerLoadBalancer()
        assertFalse(lb.updateServerUrl(ThreeServerRole.BACKUP_CLOUD, "http://insecure.example.com"))
        assertFalse(lb.updateServerUrl(ThreeServerRole.BACKUP_CLOUD, "https://localhost:9090"))
        assertTrue(lb.updateServerUrl(ThreeServerRole.BACKUP_CLOUD, "https://backup3.example.com"))

        val servers = lb.state.value.servers
        assertEquals("https://backup3.example.com", servers.first { it.role == ThreeServerRole.BACKUP_CLOUD }.url)
        assertTrue(servers.first { it.role == ThreeServerRole.BIG_RANI_MAIN }.url.contains("railway"))
        assertTrue(servers.first { it.role == ThreeServerRole.CHHOTI_RANI_PRIMARY }.url.contains("workers.dev"))
    }

    @Test
    fun recoveryRequiresTwoConsecutiveHealthyProbes() = runBlocking {
        var bigRaniHealthy = false
        val notices = mutableListOf<String>()
        val lb = ThreeServerLoadBalancer(
            healthProbe = { url ->
                if (url.contains("railway")) {
                    if (bigRaniHealthy) healthyRes(60L) else failRes(503, "down")
                } else {
                    healthyRes(30L)
                }
            },
            cooperationProbe = { "" },
            metricsProbe = { "" },
            onFailoverNotice = { notices.add(it) }
        )

        // Probe 1: Big Rani offline
        lb.checkAllThreeServers()
        assertEquals(ThreeServerHealth.OFFLINE, lb.state.value.servers.first { it.role == ThreeServerRole.BIG_RANI_MAIN }.health)

        // Probe 2: First healthy response -> DEGRADED (hysteresis 1/2)
        bigRaniHealthy = true
        lb.checkAllThreeServers()
        assertEquals(ThreeServerHealth.DEGRADED, lb.state.value.servers.first { it.role == ThreeServerRole.BIG_RANI_MAIN }.health)
        assertEquals(0, lb.state.value.totalRecoveries)

        // Probe 3: Second consecutive healthy response -> ONLINE (hysteresis 2/2)
        lb.checkAllThreeServers()
        assertEquals(ThreeServerHealth.ONLINE, lb.state.value.servers.first { it.role == ThreeServerRole.BIG_RANI_MAIN }.health)
        assertEquals(1, lb.state.value.totalRecoveries)
        assertTrue(notices.any { it.contains("recovered") })
    }

    @Test
    fun failoverCapabilityGuardAndIdempotentTaskIdWork() = runBlocking {
        var calls = 0
        val lb = ThreeServerLoadBalancer(
            healthProbe = { healthyRes(25L) },
            cooperationProbe = { "" },
            metricsProbe = { "" },
            taskExecutor = { node, engine, _, _ ->
                calls += 1
                if (node.role == ThreeServerRole.CHHOTI_RANI_PRIMARY) {
                    failRes(503, "Primary busy")
                } else {
                    RaniFlyBackendClient.BackendApiResult.Success(
                        RaniFlyBackendClient.BackendEngineRunResponse(
                            ok = true,
                            requiresApproval = false,
                            engineUsed = engine,
                            answerText = "Handled safely",
                            servedByBaseUrl = node.url,
                            usedFailover = true
                        ),
                        httpCode = 200,
                        latencyMs = 50L
                    )
                }
            }
        )
        lb.checkAllThreeServers()

        // Unsupported capability never fakes compatibility
        val (waitStatus, waitMsg) = lb.executeWithFailover("t_bad", "unknown_quantum_engine", "test")
        assertEquals(CommanderTaskState.WAITING_FOR_SERVER, waitStatus)
        assertTrue(waitMsg.contains("WAITING_FOR_SERVER"))

        // Failover from Chhoti Rani -> Big Rani succeeds cleanly, load returns to 0
        val (ok1, msg1) = lb.executeWithFailover("t_dup_1", "code_agent", "review", TaskRoutingDomain.MOBILE_ASSISTANT)
        assertEquals(CommanderTaskState.COMPLETED, ok1)
        assertTrue(msg1.contains("FAILOVER"))
        assertEquals(1, lb.state.value.totalFailovers)
        assertTrue(lb.state.value.servers.all { it.activeInFlight == 0 })

        // Duplicate taskId prevented without re-invoking backend
        val callsBeforeDup = calls
        val (ok2, msg2) = lb.executeWithFailover("t_dup_1", "code_agent", "review", TaskRoutingDomain.MOBILE_ASSISTANT)
        assertEquals(CommanderTaskState.COMPLETED, ok2)
        assertTrue(msg2.contains("Duplicate prevented"))
        assertEquals(callsBeforeDup, calls)
        assertEquals(1, lb.state.value.totalDuplicatesPrevented)
    }

    @Test
    fun languageDetectionSupportsUrduHindiRomanUrduAndEnglish() {
        val engine = MasterMindLearningEngine()
        assertEquals(DetectedUserLanguage.URDU, engine.detectLanguage("میرا سرور چیک کریں"))
        assertEquals(DetectedUserLanguage.HINDI, engine.detectLanguage("मेरा सर्वर जांचें"))
        assertEquals(DetectedUserLanguage.ROMAN_URDU, engine.detectLanguage("mera server check karo"))
        assertEquals(DetectedUserLanguage.ENGLISH, engine.detectLanguage("Check my server health"))
    }

    @Test
    fun sensitiveSecretsAreNeverSavedInLearningMemory() {
        val engine = MasterMindLearningEngine()
        engine.setLearningPermission(true)

        val sensitiveSamples = listOf(
            "api_key=abcdef123456",
            "password: supersecret",
            "Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig",
            "OTP: 482910",
            "AIzaSyDummyKeyValue1234567890123",
            "sk-1234567890123456789012345",
            "card 4111222233334444"
        )
        for (sample in sensitiveSamples) {
            val (saved, _) = engine.proposeOrSavePreference("note", sample, explicitOwnerApproval = true)
            assertFalse("Expected sensitive sample to be blocked: $sample", saved)
        }
        assertEquals(sensitiveSamples.size, engine.state.value.blockedSensitiveAttempts)
        assertTrue(engine.state.value.entries.isEmpty())
    }

    @Test
    fun permissionBasedLearningOwnerReviewAndReasoningPlanWork() {
        val engine = MasterMindLearningEngine()
        assertFalse(engine.state.value.learningEnabled)

        // With learning off and no explicit approval, item stays queued for review
        val (queued, msg) = engine.proposeOrSavePreference("style", "Prefer concise Roman Urdu server alerts", explicitOwnerApproval = false)
        assertTrue(queued)
        assertTrue(msg.contains("Queued"))
        assertTrue(engine.recallApprovedRelevant("server alerts").isEmpty())

        val id = engine.state.value.entries.first().id
        engine.approveEntry(id)
        assertEquals(1, engine.recallApprovedRelevant("server alerts").size)

        val plan = engine.buildReasoningPlan("deep analyze backend server alerts")
        assertEquals(TaskRoutingDomain.DEEP_RESEARCH_AND_BACKEND, plan.routingDomain)
        assertEquals(DetectedUserLanguage.ENGLISH, plan.detectedLanguage)
        assertEquals(1, plan.recalledMemories.size)
        assertEquals(5, plan.steps.size)

        engine.deleteEntry(id)
        assertTrue(engine.state.value.entries.isEmpty())
    }

    @Test
    fun parseHealthJsonRejectsEmptyNonJsonAndAcceptsRealJson() {
        val emptyHtmlFallback = RaniFlyBackendClient.parseHealthFields(
            hasExplicitHealthField = false,
            okFlag = false,
            healthyFlag = false,
            rawStatus = "",
            quotaExhausted = false,
            httpCode = 200,
            latencyMs = 35L
        )
        assertFalse(emptyHtmlFallback.healthy)
        assertEquals("NON_JSON_RESPONSE", emptyHtmlFallback.status)

        val validRailway = RaniFlyBackendClient.parseHealthFields(
            hasExplicitHealthField = true,
            okFlag = false,
            healthyFlag = false,
            rawStatus = "ok",
            quotaExhausted = false,
            httpCode = 200,
            latencyMs = 480L
        )
        assertTrue(validRailway.healthy)
        assertEquals("ok", validRailway.status)
    }

    @Test
    fun threeServerPersistenceCooperationAndNonJsonHealthWork() = runBlocking {
        val persisted = mutableMapOf<ThreeServerRole, String>()
        val lb = ThreeServerLoadBalancer(
            initialUrls = mapOf(ThreeServerRole.BACKUP_CLOUD to "https://custom-backup.example.com"),
            healthProbe = { url ->
                if (url.contains("workers.dev")) {
                    RaniFlyBackendClient.BackendApiResult.Success(
                        RaniFlyBackendClient.BackendHealthResponse(
                            healthy = false,
                            status = "NON_JSON_RESPONSE",
                            version = "",
                            serverTime = "",
                            httpCode = 200,
                            latencyMs = 40L
                        ),
                        httpCode = 200,
                        latencyMs = 40L
                    )
                } else {
                    healthyRes(55L)
                }
            },
            cooperationProbe = { "config=independent, peerHealthy=true" },
            metricsProbe = { "up=120s • rss=98MB" },
            onPersistUrl = { role, url -> persisted[role] = url }
        )

        assertEquals(
            "https://custom-backup.example.com",
            lb.state.value.servers.first { it.role == ThreeServerRole.BACKUP_CLOUD }.url
        )
        assertTrue(lb.updateServerUrl(ThreeServerRole.BACKUP_CLOUD, "https://backup-v2.example.com"))
        assertEquals("https://backup-v2.example.com", persisted[ThreeServerRole.BACKUP_CLOUD])

        lb.checkAllThreeServers()
        val worker = lb.state.value.servers.first { it.role == ThreeServerRole.CHHOTI_RANI_PRIMARY }
        assertEquals(ThreeServerHealth.DEGRADED, worker.health)
        assertTrue(worker.lastError.contains("NON_JSON_RESPONSE"))

        val railway = lb.state.value.servers.first { it.role == ThreeServerRole.BIG_RANI_MAIN }
        assertEquals(ThreeServerHealth.ONLINE, railway.health)
        assertEquals("config=independent, peerHealthy=true", railway.cooperationNote)
        assertEquals("up=120s • rss=98MB", railway.metricsNote)
    }

    @Test
    fun learningEnginePersistsAndSanitizesLoadedEntries() {
        var savedEnabled = false
        var savedCount = -1
        val seeded = listOf(
            com.example.engine.LearnedPreferenceEntry("m1", "style", "Use simple Urdu alerts", true),
            com.example.engine.LearnedPreferenceEntry("m2", "bad", "password=leaked_value", true)
        )
        val engine = MasterMindLearningEngine(
            initialLearningEnabled = true,
            initialEntries = seeded,
            onPersistState = { enabled, list ->
                savedEnabled = enabled
                savedCount = list.size
            }
        )
        assertEquals(1, engine.state.value.entries.size)
        assertEquals("m1", engine.state.value.entries.first().id)

        engine.proposeOrSavePreference("pref", "Prefer concise diagnostics", explicitOwnerApproval = true)
        assertTrue(savedEnabled)
        assertEquals(2, savedCount)
    }
}
