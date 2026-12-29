package com.example

import com.example.engine.CommanderTaskState
import com.example.engine.EngineErrorAdvisor
import com.example.engine.ManagedServerStatus
import com.example.engine.SystemIntelligenceBrain
import com.example.network.RaniFlyBackendClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemIntelligenceBrainTest {

    @Test
    fun securityEngineDiagnosticsNormalizedSeparatelyFromSecurityGuard() {
        assertEquals("security_engine", EngineErrorAdvisor.normalizeEngineId("security_engine"))
        assertEquals("security_engine", EngineErrorAdvisor.normalizeEngineId("23. Security Engine"))
        assertEquals("security_guard", EngineErrorAdvisor.normalizeEngineId("security_guard"))
    }

    @Test
    fun httpErrorDiagnosisCoversAllRequiredCodesWithoutLeakingTokens() {
        val codes = listOf(400, 401, 403, 404, 408, 429, 500, 502, 503, 504)
        for (code in codes) {
            val diag = EngineErrorAdvisor.diagnoseHttpFailure(
                httpCode = code,
                component = "railway_big_rani",
                rawError = "Failed with Bearer secret_token_12345"
            )
            assertTrue("Expected code $code in ${diag.errorCode}", diag.errorCode.contains(code.toString()))
            assertFalse("Token leaked in diagnosis", diag.actualErrorMessage.contains("secret_token_12345"))
            assertTrue(diag.rootCause.isNotBlank())
            assertTrue(diag.recommendedSolution.isNotBlank())
        }
    }

    @Test
    fun initialStateHonestNoFakeGreenIndicators() {
        val brain = SystemIntelligenceBrain(appVersionLabel = "v1.11 (12)")
        val st = brain.state.value
        assertEquals(6, st.servers.size)
        assertEquals("NOT_CHECKED", st.overallStatus)
        assertEquals("NOT_INSTALLED", st.rdiStatus)
        assertEquals("NOT_INSTALLED", st.rFilterStatus)
        assertEquals("SPEC_MISSING", st.masterMind138Status)
        assertEquals(ManagedServerStatus.NOT_CONFIGURED, st.servers.last().status)
        assertTrue(st.recommendations.isNotEmpty())
        assertTrue(st.servers.none { it.status == ManagedServerStatus.ONLINE })
    }

    @Test
    fun probeAllServersAndIdempotentBorrowFailoverWork() = runBlocking {
        val alerts = mutableListOf<String>()
        var borrowCalls = 0
        val brain = SystemIntelligenceBrain(
            healthChecker = { url ->
                if (url.contains("railway")) {
                    RaniFlyBackendClient.BackendApiResult.Failure("timeout", httpCode = 0, isNetworkOrTimeout = true)
                } else {
                    RaniFlyBackendClient.BackendApiResult.Success(
                        RaniFlyBackendClient.BackendHealthResponse(
                            healthy = true,
                            status = "HEALTHY",
                            version = "1.0.0-cf",
                            serverTime = "2026-12-28T00:00:00Z",
                            httpCode = 200,
                            latencyMs = 45L
                        ),
                        httpCode = 200,
                        latencyMs = 45L
                    )
                }
            },
            registryFetcher = {
                RaniFlyBackendClient.BackendApiResult.Success(
                    RaniFlyBackendClient.BackendRegistrySnapshot(
                        serverRole = "secondary_worker",
                        ecosystemTotalCount = 28,
                        secondaryConfigured = true,
                        secondaryHealthy = false,
                        geminiConfigured = true,
                        rdiStatus = "NOT_INSTALLED",
                        rFilterStatus = "NOT_INSTALLED",
                        engines = emptyList()
                    ),
                    httpCode = 200,
                    latencyMs = 30L
                )
            },
            borrowRunner = { urls, engine, _, _ ->
                borrowCalls += 1
                RaniFlyBackendClient.BackendApiResult.Success(
                    RaniFlyBackendClient.BackendEngineRunResponse(
                        ok = true,
                        requiresApproval = false,
                        engineUsed = engine,
                        answerText = "Borrowed cleanly from backup",
                        servedByBaseUrl = urls.first(),
                        usedFailover = true
                    ),
                    httpCode = 200,
                    latencyMs = 80L
                )
            },
            onAlert = { alerts.add(it.title) }
        )

        val probed = brain.probeAllServers()
        assertEquals(28, probed.remoteSharedEnginesCount)
        assertEquals("OFFLINE", probed.bigRaniStatus)
        assertEquals("ONLINE", probed.smallRaniWorkerStatus)
        assertEquals("NOT_INSTALLED", probed.rdiStatus)
        assertTrue(probed.overallStatus.startsWith("DEGRADED"))
        assertTrue(alerts.isNotEmpty())

        val (st1, msg1) = brain.borrowEngineSafely("code_agent", "review snippet", taskId = "tid_001")
        val (st2, msg2) = brain.borrowEngineSafely("code_agent", "review snippet", taskId = "tid_001")
        assertEquals(CommanderTaskState.COMPLETED, st1)
        assertEquals(CommanderTaskState.COMPLETED, st2)
        assertEquals(1, borrowCalls)
        assertTrue(msg2.contains("Duplicate prevented"))
        assertTrue(msg1.contains("backup failover"))
        assertNotNull(brain.findPreviousRepairFor("FAILOVER", "code_agent"))
    }

    @Test
    fun configureSixthServerRejectsHttpAndAcceptsPublicHttps() {
        val brain = SystemIntelligenceBrain()
        assertFalse(brain.configureSixthServerUrl("http://insecure.example.com"))
        assertFalse(brain.configureSixthServerUrl("https://localhost:8080"))
        assertTrue(brain.configureSixthServerUrl("https://sixth-node.example.com"))
        assertEquals("https://sixth-node.example.com", brain.state.value.servers.last().url)
    }

    @Test
    fun updateReportExplicitlyStatesProposedNotAutoDeployed() {
        val brain = SystemIntelligenceBrain()
        val report = brain.buildUpdateSummaryReport()
        assertTrue(report.contains("NOT deployed automatically"))
    }
}
