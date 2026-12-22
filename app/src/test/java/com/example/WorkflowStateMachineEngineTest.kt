package com.example

import com.example.engine.WorkerStatus
import com.example.engine.WorkflowStage
import com.example.engine.WorkflowStateMachineEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowStateMachineEngineTest {

    @Test
    fun workflowTransitionsStagesWithPercentageAndWorkerPool() {
        val engine = WorkflowStateMachineEngine()
        val snap = engine.startWorkflow(
            taskId = "task_1",
            prompt = "Create a YouTube report and poster image",
            selectedEngine = "researcher",
            maxRetries = 2
        )

        assertEquals(WorkflowStage.INPUT_PARSING, snap.currentStage)
        assertEquals(15, snap.completionPercent)
        assertTrue(snap.needsImageGeneration)
        assertTrue(snap.workers.any { it.workerName == "ParserWorker" })
        assertTrue(snap.workers.any { it.workerName == "VerifierWorker" })
        assertTrue(snap.workers.any { it.workerName == "ImageGenWorker" })
        assertTrue(snap.workers.any { it.workerName == "ResponseWorker" })

        engine.transitionStage(WorkflowStage.VERIFICATION, 35, routeLabel = "Auth Check")
        assertEquals(WorkflowStage.VERIFICATION, engine.activeWorkflow.value.currentStage)
        assertEquals(35, engine.activeWorkflow.value.completionPercent)

        engine.transitionStage(WorkflowStage.COMPLETED, 100, routeLabel = "Railway")
        assertFalse(engine.activeWorkflow.value.isActive)
        assertEquals(100, engine.activeWorkflow.value.completionPercent)
        assertEquals(1, engine.recentWorkflows.value.size)
    }

    @Test
    fun autoRetrySucceedsOnSecondAttemptWithoutFallback() = runTest {
        val engine = WorkflowStateMachineEngine()
        engine.startWorkflow("t_retry", "check report", "researcher", maxRetries = 2)

        var calls = 0
        var fallbackCalled = false
        val outcome = engine.executeWithRetryAndFallback(
            stage = WorkflowStage.EXECUTION,
            workerName = "ServerEngineWorker",
            primaryRouteName = "Railway Primary",
            fallbackRouteName = "Fly.io Backup",
            maxRetries = 2,
            initialBackoffMs = 1L,
            primaryAction = {
                calls++
                if (calls == 1) throw IllegalStateException("Temporary 503 timeout")
                "OK on attempt $calls"
            },
            fallbackAction = {
                fallbackCalled = true
                "Fallback value"
            }
        )

        assertTrue(outcome.succeeded)
        assertEquals("OK on attempt 2", outcome.value)
        assertEquals(2, outcome.attemptsUsed)
        assertFalse(outcome.usedFallback)
        assertFalse(fallbackCalled)
        assertEquals(
            WorkerStatus.DONE,
            engine.activeWorkflow.value.workers.first { it.workerName == "ServerEngineWorker" }.status
        )
    }

    @Test
    fun exhaustedRetriesAutomaticallyShiftToFallbackRoute() = runTest {
        val engine = WorkflowStateMachineEngine()
        engine.startWorkflow("t_fb", "latest tech news", "google_search", maxRetries = 1)

        val outcome = engine.executeWithRetryAndFallback(
            stage = WorkflowStage.EXECUTION,
            workerName = "SearchWorker",
            primaryRouteName = "Primary Search API",
            fallbackRouteName = "Backup Server",
            maxRetries = 1,
            initialBackoffMs = 1L,
            primaryAction = { throw IllegalStateException("API down") },
            fallbackAction = { "Fallback answer" }
        )

        assertTrue(outcome.succeeded)
        assertTrue(outcome.usedFallback)
        assertEquals("Backup Server", outcome.routeUsed)
        assertEquals("Fallback answer", outcome.value)
        assertTrue(engine.activeWorkflow.value.fallbackActive)
        assertNotNull(engine.activeWorkflow.value.activeErrorOrWarning)
    }

    @Test
    fun primaryAndFallbackFailureReturnsHonestCombinedError() = runTest {
        val engine = WorkflowStateMachineEngine()
        engine.startWorkflow("t_fail", "generate summary", "researcher", maxRetries = 1)

        val outcome = engine.executeWithRetryAndFallback<String>(
            stage = WorkflowStage.EXECUTION,
            workerName = "ServerEngineWorker",
            primaryRouteName = "Railway",
            fallbackRouteName = "Local Fallback",
            maxRetries = 1,
            initialBackoffMs = 1L,
            primaryAction = { throw IllegalStateException("502 Bad Gateway") },
            fallbackAction = { throw IllegalStateException("Quota exceeded") }
        )

        assertFalse(outcome.succeeded)
        assertNull(outcome.value)
        assertTrue(outcome.errorSummary.orEmpty().contains("502 Bad Gateway"))
        assertTrue(outcome.errorSummary.orEmpty().contains("Quota exceeded"))
        assertEquals(
            WorkerStatus.FAILED,
            engine.activeWorkflow.value.workers.first { it.workerName == "ServerEngineWorker" }.status
        )
    }

    @Test
    fun imageModuleAutoDetectsUrduAndEnglishRequests() {
        val engine = WorkflowStateMachineEngine()
        assertTrue(engine.requiresImageModule("ایک خوبصورت تصویر بناؤ", "general_worker"))
        assertTrue(engine.requiresImageModule("create logo for shop", "researcher"))
        assertTrue(engine.requiresImageModule("sunset", "image_studio"))
        assertFalse(engine.requiresImageModule("check server health status", "server_manager"))
    }
}
