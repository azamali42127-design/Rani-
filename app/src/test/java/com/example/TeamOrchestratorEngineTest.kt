package com.example

import com.example.engine.ServerManagementState
import com.example.engine.TeamOrchestratorEngine
import com.example.engine.TeamSubTaskSpec
import com.example.engine.TeamSubTaskStatus
import com.example.engine.TeamWorkerOutput
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TeamOrchestratorEngineTest {

    @Test
    fun defaultCoreTaskModel_isGemini35FlashLite() {
        val state = ServerManagementState()
        assertEquals("models/gemini-3.5-flash-lite", state.activeTextModel)
        val orchestrator = TeamOrchestratorEngine()
        assertEquals("models/gemini-3.5-flash-lite", orchestrator.coreModelName)
    }

    @Test
    fun planSubTasks_splitsMultiPartEnglishAndUrduPrompt() {
        val orchestrator = TeamOrchestratorEngine()
        val tasks = orchestrator.planSubTasks(
            "today weather search aur aik poster image banao aur code bug fix karo"
        )
        assertEquals(3, tasks.size)
        assertEquals("google_search", tasks[0].preferredEngine)
        assertEquals("image_studio", tasks[1].preferredEngine)
        assertEquals("code_agent", tasks[2].preferredEngine)
    }

    @Test
    fun runTeamTask_executesSubTasksInParallel() = runBlocking {
        val orchestrator = TeamOrchestratorEngine()
        val activeNow = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)

        val specs = listOf(
            TeamSubTaskSpec("s1", "Search", "latest news", "google_search", listOf("local_gemini_fallback"), timeoutMs = 2000L),
            TeamSubTaskSpec("s2", "Docs", "summary report", "docs_coach", listOf("local_gemini_fallback"), timeoutMs = 2000L),
            TeamSubTaskSpec("s3", "Code", "check api bug", "code_agent", listOf("local_gemini_fallback"), timeoutMs = 2000L)
        )

        val snap = orchestrator.runTeamTask(
            rootPrompt = "parallel test",
            explicitSubTasks = specs
        ) { engineId, _ ->
            val cur = activeNow.incrementAndGet()
            maxConcurrent.updateAndGet { prev -> maxOf(prev, cur) }
            delay(120L)
            activeNow.decrementAndGet()
            TeamWorkerOutput(text = "Result from $engineId", routeLabel = engineId)
        }

        assertEquals(3, snap.subTasksDone)
        assertEquals(0, snap.subTasksFailed)
        assertTrue("Expected concurrent execution >= 2, got ${maxConcurrent.get()}", maxConcurrent.get() >= 2)
        assertTrue(snap.combinedSummary.contains("Team Report"))
        assertTrue(snap.spokenSummary.contains("3"))
    }

    @Test
    fun runTeamTask_autoSwitchesOnErrorAndTimeoutAndUpdatesScores() = runBlocking {
        val orchestrator = TeamOrchestratorEngine()

        val specs = listOf(
            TeamSubTaskSpec("t1", "Bug Fix", "fix bug", "code_agent", listOf("server_engine_backup", "local_gemini_fallback"), timeoutMs = 200L),
            TeamSubTaskSpec("t2", "Search", "search rate", "google_search", listOf("local_gemini_fallback"), timeoutMs = 120L)
        )

        val snap = orchestrator.runTeamTask(
            rootPrompt = "failover test",
            explicitSubTasks = specs
        ) { engineId, _ ->
            when (engineId) {
                "code_agent" -> throw IllegalStateException("code_agent crashed")
                "google_search" -> {
                    delay(300L) // triggers timeout stall
                    TeamWorkerOutput(text = "too late")
                }
                else -> TeamWorkerOutput(text = "Backup succeeded via $engineId", routeLabel = engineId)
            }
        }

        assertEquals(2, snap.subTasksDone)
        assertEquals(0, snap.subTasksFailed)
        assertEquals(2, snap.failoverCount)
        assertTrue(snap.errorLines.any { it.contains("code_agent crashed") })
        assertTrue(snap.errorLines.any { it.contains("timeout") })
        assertEquals(2, snap.switchoverNotes.size)
        assertTrue(snap.results.all { it.status == TeamSubTaskStatus.SWITCHED_FALLBACK })

        // Best-engine selection automatically avoids stalled/crashed code_agent on next call.
        val nextOrder = orchestrator.selectBestEngine("code_agent", listOf("server_engine_backup"))
        assertNotEquals("code_agent", nextOrder.first())
    }

    @Test
    fun runTeamTask_reportsExactErrorWhenAllEnginesFail() = runBlocking {
        val orchestrator = TeamOrchestratorEngine()
        val specs = listOf(
            TeamSubTaskSpec("f1", "Fail", "broken task", "code_agent", listOf("local_gemini_fallback"), timeoutMs = 500L)
        )

        val snap = orchestrator.runTeamTask(
            rootPrompt = "broken task",
            explicitSubTasks = specs
        ) { engineId, _ ->
            throw IllegalStateException("$engineId unavailable")
        }

        assertEquals(0, snap.subTasksDone)
        assertEquals(1, snap.subTasksFailed)
        assertTrue(snap.combinedSummary.contains("Error"))
        assertTrue(snap.errorLines.first().contains("unavailable"))
        assertTrue(snap.spokenSummary.contains("fail"))
    }
}
