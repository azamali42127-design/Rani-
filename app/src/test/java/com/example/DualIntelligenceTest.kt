package com.example

import com.example.engine.DiagnosticHealthState
import com.example.engine.ManagedServerNode
import com.example.engine.ManagedServerStatus
import com.example.engine.MasterMindController
import com.example.engine.MasterMindLearningState
import com.example.engine.SystemIntelligenceState
import com.example.engine.ThreeServerHealth
import com.example.engine.ThreeServerLoadBalancer
import com.example.engine.ThreeServerRole
import com.example.engine.ThreeServerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualIntelligenceTest {

    private val expectedAreas = listOf(
        "AI Brain",
        "Engine Availability",
        "API Connectivity",
        "Server Health",
        "Memory Status",
        "Voice System",
        "Agent Status",
        "Task Execution",
        "Error Logs"
    )

    @Test
    fun selfDiagnostic_returnsAllNineAreasAndHonestPendingWhenUnprobed() {
        val snap = MasterMindController.runSelfDiagnostic(
            threeServerState = ThreeServerState(servers = ThreeServerLoadBalancer.defaultNodes()),
            systemIntelligenceState = SystemIntelligenceState(lastProbeAtMs = 0L),
            learningState = MasterMindLearningState(learningEnabled = false),
            stuckTasksCount = 0,
            recoveredTasksCount = 0,
            errorCount = 0,
            recentErrorSummary = "",
            micGranted = false,
            cameraGranted = false,
            notificationsGranted = false,
            nowMs = 1000L
        )

        assertEquals(expectedAreas, snap.rows.map { it.area })
        assertEquals(DiagnosticHealthState.PENDING, snap.rows.first { it.area == "API Connectivity" }.status)
        assertEquals(DiagnosticHealthState.PENDING, snap.rows.first { it.area == "Server Health" }.status)
        assertEquals(DiagnosticHealthState.PENDING, snap.rows.first { it.area == "Memory Status" }.status)
        assertEquals(DiagnosticHealthState.PENDING, snap.rows.first { it.area == "Voice System" }.status)
        assertEquals(DiagnosticHealthState.PENDING, snap.overall)
    }

    @Test
    fun selfDiagnostic_reportsWorkingOnlyWhenRealChecksPass() {
        val servers = ThreeServerLoadBalancer.defaultNodes().mapIndexed { idx, node ->
            if (idx < 2) node.copy(health = ThreeServerHealth.ONLINE, lastHttpCode = 200)
            else node.copy(health = ThreeServerHealth.OFFLINE, lastHttpCode = 0, lastError = "unreachable")
        }
        val snap = MasterMindController.runSelfDiagnostic(
            threeServerState = ThreeServerState(servers = servers),
            systemIntelligenceState = SystemIntelligenceState(lastProbeAtMs = 2000L),
            learningState = MasterMindLearningState(learningEnabled = true),
            stuckTasksCount = 0,
            recoveredTasksCount = 1,
            errorCount = 0,
            recentErrorSummary = "",
            micGranted = true,
            cameraGranted = true,
            notificationsGranted = true,
            nowMs = 2000L
        )

        assertEquals(DiagnosticHealthState.WORKING, snap.overall)
        assertTrue(snap.rows.all { it.status == DiagnosticHealthState.WORKING })
        assertTrue(snap.summary.contains("9/9 WORKING"))
        assertEquals(1, snap.problemReports.size)
    }

    @Test
    fun selfDiagnostic_reportsDegradedWhenSingleServerOrStuckTaskOrMinorErrors() {
        val servers = ThreeServerLoadBalancer.defaultNodes().mapIndexed { idx, node ->
            if (idx == 0) node.copy(health = ThreeServerHealth.ONLINE, lastHttpCode = 200)
            else node.copy(health = ThreeServerHealth.OFFLINE, lastHttpCode = 503, lastError = "HTTP 503")
        }
        val snap = MasterMindController.runSelfDiagnostic(
            threeServerState = ThreeServerState(servers = servers),
            systemIntelligenceState = SystemIntelligenceState(lastProbeAtMs = 3000L),
            learningState = MasterMindLearningState(learningEnabled = true),
            stuckTasksCount = 2,
            recoveredTasksCount = 0,
            errorCount = 2,
            recentErrorSummary = "Transient timeout",
            micGranted = true,
            cameraGranted = true,
            notificationsGranted = true,
            nowMs = 3000L
        )

        assertEquals(DiagnosticHealthState.DEGRADED, snap.overall)
        assertEquals(DiagnosticHealthState.DEGRADED, snap.rows.first { it.area == "Server Health" }.status)
        assertEquals(DiagnosticHealthState.DEGRADED, snap.rows.first { it.area == "Task Execution" }.status)
        assertEquals(DiagnosticHealthState.DEGRADED, snap.rows.first { it.area == "Error Logs" }.status)
    }

    @Test
    fun selfDiagnostic_reportsFailedWhenAllServersOfflineOrManyErrors() {
        val servers = ThreeServerLoadBalancer.defaultNodes().map {
            it.copy(health = ThreeServerHealth.OFFLINE, lastHttpCode = 500, lastError = "server down")
        }
        val sysServers = listOf(
            ManagedServerNode(
                id = "s1",
                displayName = "Big Rani",
                roleLabel = "Main",
                url = "https://example.com",
                status = ManagedServerStatus.AUTH_ERROR,
                lastHttpCode = 401
            )
        )
        val snap = MasterMindController.runSelfDiagnostic(
            threeServerState = ThreeServerState(servers = servers),
            systemIntelligenceState = SystemIntelligenceState(servers = sysServers, lastProbeAtMs = 4000L),
            learningState = MasterMindLearningState(learningEnabled = true),
            stuckTasksCount = 0,
            recoveredTasksCount = 0,
            errorCount = 5,
            recentErrorSummary = "Auth failed Bearer secretToken123456789",
            micGranted = true,
            cameraGranted = true,
            notificationsGranted = true,
            nowMs = 4000L
        )

        assertEquals(DiagnosticHealthState.FAILED, snap.overall)
        assertEquals(DiagnosticHealthState.FAILED, snap.rows.first { it.area == "Server Health" }.status)
        assertEquals(DiagnosticHealthState.FAILED, snap.rows.first { it.area == "API Connectivity" }.status)
        assertEquals(DiagnosticHealthState.FAILED, snap.rows.first { it.area == "Error Logs" }.status)
        val serializedReports = snap.problemReports.joinToString(" ") { it.problem }
        assertFalse(serializedReports.contains("secretToken123456789"))
        assertTrue(serializedReports.contains("[REDACTED]"))
    }

    @Test
    fun buildProblemReport8Step_classifiesHttpCodesAndRedactsSecrets() {
        val codes = listOf(
            400 to DiagnosticHealthState.FAILED,
            401 to DiagnosticHealthState.FAILED,
            403 to DiagnosticHealthState.FAILED,
            404 to DiagnosticHealthState.DEGRADED,
            429 to DiagnosticHealthState.DEGRADED,
            500 to DiagnosticHealthState.FAILED,
            503 to DiagnosticHealthState.FAILED
        )
        codes.forEach { (code, expectedStatus) ->
            val r = MasterMindController.buildProblemReport8Step(
                httpCode = code,
                component = ThreeServerRole.BIG_RANI_MAIN.label,
                rawError = "fail Bearer abcdefgh12345678 api_key=mySuperSecretKey99"
            )
            assertEquals("Code $code finalStatus mismatch", expectedStatus, r.finalStatus)
            assertTrue(r.problem.contains("HTTP $code"))
            assertTrue(r.possibleCause.isNotBlank())
            assertTrue(r.severity.isNotBlank())
            assertTrue(r.bestSolution.isNotBlank())
            assertTrue(r.diagnosticCheck.isNotBlank())
            assertTrue(r.autoFixAttempt.isNotBlank())
            assertTrue(r.verification.isNotBlank())
            assertFalse(r.problem.contains("abcdefgh12345678"))
            assertFalse(r.problem.contains("mySuperSecretKey99"))
            assertTrue(r.problem.contains("Bearer [REDACTED]"))
            assertTrue(r.problem.contains("api_key=[REDACTED]"))
        }
    }
}
