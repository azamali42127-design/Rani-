package com.example

import com.example.data.AutomationTaskEntity
import com.example.data.CollectiveOrchestrationLogEntity
import com.example.data.RaniTaskRecord
import com.example.engine.AutomationTaskWithSteps
import com.example.engine.BigRaniConnectionSnapshot
import com.example.engine.CollectiveMemoryDashboardState
import com.example.engine.CommandCentreActivityItem
import com.example.engine.CommandCentreStateMapper
import com.example.engine.CommandModuleState
import com.example.engine.CommandTaskState
import com.example.engine.DiagnosticHealthState
import com.example.engine.EngineTeamTalkState
import com.example.engine.WorkflowSnapshot
import com.example.engine.WorkflowStage
import com.example.network.RaniFlyBackendClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommandCentreStateModelTest {

    @Test
    fun offlineSnapshotExposesExactFiveEnginesWithHonestEmptyTasksAndLogs() {
        val snap = CommandCentreStateMapper.buildSnapshot(
            bigRani = BigRaniConnectionSnapshot(
                overallState = CommandModuleState.OFFLINE,
                statusLabel = "Offline"
            ),
            memoryState = CollectiveMemoryDashboardState(
                overall = DiagnosticHealthState.PENDING
            ),
            teamState = EngineTeamTalkState(),
            workflow = WorkflowSnapshot(),
            raniTasks = emptyList(),
            automationTasks = emptyList(),
            recentLogs = emptyList(),
            syncEvents = emptyList(),
            isLiveCallActive = false,
            isSpeaking = false,
            isListening = false
        )

        assertEquals(
            listOf(
                "NLU Engine",
                "Context Mapper",
                "Dialogue Manager",
                "Response Generator",
                "Action Orchestrator"
            ),
            snap.fiveEngines.map { it.title }
        )
        assertEquals(CommandModuleState.OFFLINE, snap.memoryHub.state)
        assertEquals(5, snap.offlineEnginesCount)
        assertTrue(snap.activeTasks.isEmpty())
        assertTrue(snap.activityLog.isEmpty())
    }

    @Test
    fun realBackendSnapshotsTasksAndWorkflowDriveLiveStatesAndOrder() {
        val remoteMemory = RaniFlyBackendClient.RemoteMemorySnapshot(
            overall = "WORKING",
            storageDriver = "sqlite_persistent",
            persistent = true,
            ltmActive = 4,
            ltmPending = 1,
            turns = 9,
            contexts = 3,
            reflections = 2,
            openConflicts = 0,
            orchestrations = 5,
            timestamp = "2026-12-30T08:00:00Z"
        )
        val remoteEngines = RaniFlyBackendClient.RemoteEnginesSnapshot(
            policy = "wake_only_needed_sleep_after_work",
            totalEngines = 2,
            activeEngines = listOf("voice_ai"),
            sleepingEngines = listOf("automation"),
            engines = listOf(
                RaniFlyBackendClient.RemoteEngineEntry("voice_ai", "Voice AI", "awake", 3, "Generating reply"),
                RaniFlyBackendClient.RemoteEngineEntry("automation", "Automation", "sleeping", 1, "Standing by")
            )
        )
        val snap = CommandCentreStateMapper.buildSnapshot(
            bigRani = BigRaniConnectionSnapshot(
                overallState = CommandModuleState.RUNNING,
                statusLabel = "Online",
                latencyMs = 112L,
                enginesEndpointOk = true,
                memoryEndpointOk = true,
                remoteMemory = remoteMemory,
                remoteEngines = remoteEngines,
                lastSyncMs = 5_000L
            ),
            memoryState = CollectiveMemoryDashboardState(
                overall = DiagnosticHealthState.WORKING,
                ltmActiveCount = 2,
                conversationalCount = 3
            ),
            teamState = EngineTeamTalkState(),
            workflow = WorkflowSnapshot(
                taskId = "wf1",
                promptPreview = "Check server health",
                selectedEngine = "server_management",
                currentStage = WorkflowStage.EXECUTION,
                completionPercent = 65,
                eventHistory = listOf("Stage: execution"),
                updatedAtMs = 4_000L
            ),
            raniTasks = listOf(
                RaniTaskRecord(id = "t1", prompt = "Pending reminder", status = "pending", selectedEngine = "reminders"),
                RaniTaskRecord(id = "t2", prompt = "Broken API job", status = "failed", errorMessage = "HTTP 502", selectedEngine = "server_management")
            ),
            automationTasks = listOf(
                AutomationTaskWithSteps(
                    task = AutomationTaskEntity(id = 7, title = "Morning digest", goalPrompt = "Summarize notes", status = "COMPLETED", updatedAt = 3_000L),
                    steps = emptyList()
                )
            ),
            recentLogs = listOf(
                CollectiveOrchestrationLogEntity(
                    id = 1,
                    sessionScope = "chhoti_rani:default",
                    assistantId = "chhoti_rani",
                    language = "Roman Urdu",
                    tone = "serious",
                    problemSummary = "Diagnosed HTTP 404",
                    severity = "HIGH",
                    selectedEngine = "server_management",
                    selectedAgent = "diagnostics_specialist",
                    stepsSummary = "1.Identify",
                    verified = true,
                    createdAt = 4_500L
                )
            ),
            syncEvents = listOf(
                CommandCentreActivityItem("s1", 5_000L, "Big Rani Sync", "Online", "/api/health 200 (112ms)", CommandModuleState.RUNNING)
            ),
            isLiveCallActive = false,
            isSpeaking = false,
            isListening = true
        )

        assertEquals(CommandModuleState.RUNNING, snap.memoryHub.state)
        assertEquals(4, snap.memoryHub.ltmActive)
        assertEquals(9, snap.memoryHub.turnsCount)
        assertEquals(CommandModuleState.RUNNING, snap.fiveEngines.first { it.id == CommandCentreStateMapper.ID_NLU }.state)
        assertEquals(CommandModuleState.RUNNING, snap.fiveEngines.first { it.id == CommandCentreStateMapper.ID_RESPONSE }.state)
        assertEquals(CommandModuleState.ERROR, snap.fiveEngines.first { it.id == CommandCentreStateMapper.ID_ACTION }.state)

        assertEquals(4, snap.activeTasks.size)
        assertEquals(CommandTaskState.RUNNING, snap.activeTasks.first().state)
        assertTrue(snap.activeTasks.any { it.state == CommandTaskState.ERROR })
        assertTrue(snap.activeTasks.any { it.state == CommandTaskState.WAITING })
        assertTrue(snap.activeTasks.any { it.state == CommandTaskState.COMPLETED })
        assertEquals("s1", snap.activityLog.first().id)
    }

    @Test
    fun backendJsonParsersHandleValidPayloadsAndRejectSpaHtml() {
        val memJson = """{"ok":true,"overall":"WORKING","storageDriver":"sqlite_persistent","persistent":true,"counts":{"ltmActive":3,"ltmPending":1,"turns":7,"contexts":2,"reflections":4,"openConflicts":0,"orchestrations":6},"timestamp":"2026-12-30T08:00:00Z"}"""
        val mem = RaniFlyBackendClient.parseRemoteMemorySnapshotJson(memJson)
        assertNotNull(mem)
        assertEquals("sqlite_persistent", mem!!.storageDriver)
        assertEquals(7, mem.turns)

        val engJson = """{"ok":true,"policy":"wake_only_needed_sleep_after_work","totalEngines":1,"activeEngines":["memory"],"sleepingEngines":[],"engines":[{"id":"memory","name":"Memory Engine","state":"awake","runs":2,"lastSummary":"Loaded LTM"}]}"""
        val eng = RaniFlyBackendClient.parseRemoteEnginesSnapshotJson(engJson)
        assertNotNull(eng)
        assertEquals(1, eng!!.engines.size)
        assertEquals("awake", eng.engines.first().state)

        val ttJson = """{"ok":true,"countBadge":"3 of 10 running","runningCount":3,"totalCount":10,"failedCount":0,"messages":[{"id":"m1","fromId":"self_diagnostic","toId":"memory","kind":"QUESTION","text":"Last issue?","timestamp":"2026-12-30T08:00:00Z"}]}"""
        val tt = RaniFlyBackendClient.parseRemoteTeamTalkSnapshotJson(ttJson)
        assertNotNull(tt)
        assertEquals("3 of 10 running", tt!!.countBadge)
        assertEquals(1, tt.messages.size)

        assertNull(RaniFlyBackendClient.parseRemoteMemorySnapshotJson("<!doctype html><html>SPA</html>"))
        assertNull(RaniFlyBackendClient.parseRemoteEnginesSnapshotJson("<!doctype html><html>SPA</html>"))
        assertNull(RaniFlyBackendClient.parseRemoteTeamTalkSnapshotJson("Hello World!"))
    }
}
