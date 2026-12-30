package com.example

import com.example.engine.EngineTeamTalkBus
import com.example.engine.NodeRunState
import com.example.engine.TeamTalkKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EngineTeamTalkBusTest {

    @Before
    fun setUp() {
        EngineTeamTalkBus.resetForTest()
    }

    @Test
    fun alwaysOnWatchdogsStartAwakeWhileWorkersSleep() {
        val st = EngineTeamTalkBus.state.value
        val selfDiag = st.nodes.first { it.id == "self_diagnostic" }
        val serverWatch = st.nodes.first { it.id == "server_monitor" }
        val masterMind = st.nodes.first { it.id == "master_mind" }
        val personality = st.nodes.first { it.id == "personality" }
        val ltm = st.nodes.first { it.id == "mem_ltm" }

        assertEquals(NodeRunState.AWAKE, selfDiag.state)
        assertEquals(NodeRunState.AWAKE, serverWatch.state)
        assertEquals(NodeRunState.AWAKE, masterMind.state)
        assertEquals(NodeRunState.SLEEPING, personality.state)
        assertEquals(NodeRunState.SLEEPING, ltm.state)
        assertEquals("3 of 18 running", st.countBadgeText)
    }

    @Test
    fun serverCheckTeamDialogueRunsFullQAAndSleepsWorkersAfter() = runTest {
        var savedLesson: String? = null
        val spoken = mutableListOf<Pair<String, Boolean>>()

        val decision = EngineTeamTalkBus.runServerCheckTeamDialogue(
            lastKnownMemoryProblem = "HTTP 404 on /api/registry last run",
            liveServerSummary = "2/3 online",
            hasCrashToRepair = false,
            stepDelayMs = 0L,
            onSaveLesson = { savedLesson = it },
            onSpeak = { text, crit -> spoken += text to crit }
        )

        assertTrue(decision.contains("2/3 online"))
        assertNotNull(savedLesson)
        assertTrue(spoken.isNotEmpty())

        val st = EngineTeamTalkBus.state.value
        assertTrue(st.messages.any { it.fromId == "self_diagnostic" && it.toId == "mem_ltm" && it.kind == TeamTalkKind.QUESTION })
        assertTrue(st.messages.any { it.fromId == "mem_ltm" && it.toId == "self_diagnostic" && it.kind == TeamTalkKind.ANSWER })
        assertTrue(st.messages.any { it.fromId == "server_monitor" && it.kind == TeamTalkKind.JOIN_IN })
        assertTrue(st.messages.any { it.fromId == "master_mind" && it.kind == TeamTalkKind.DECISION })
        assertTrue(st.messages.any { it.fromId == "personality" && it.toId == "AZAM" })
        // Always-on stay awake; workers sleep back
        assertEquals(NodeRunState.AWAKE, st.nodes.first { it.id == "self_diagnostic" }.state)
        assertEquals(NodeRunState.AWAKE, st.nodes.first { it.id == "server_monitor" }.state)
        assertEquals(NodeRunState.SLEEPING, st.nodes.first { it.id == "personality" }.state)
        assertEquals(NodeRunState.SLEEPING, st.nodes.first { it.id == "auto_memory" }.state)
    }

    @Test
    fun serverCrashAutoRepairsAndAnnouncesNaturally() = runTest {
        val spoken = mutableListOf<Pair<String, Boolean>>()
        EngineTeamTalkBus.markNodeFailed(
            nodeId = "server_monitor",
            errorSummary = "Heartbeat stopped",
            autoRepairServerCrash = true,
            onSpeak = { text, crit -> spoken += text to crit }
        )
        val node = EngineTeamTalkBus.state.value.nodes.first { it.id == "server_monitor" }
        assertEquals(NodeRunState.AWAKE, node.state)
        assertTrue(spoken.any { it.second && it.first.contains("started it again", ignoreCase = true) })
    }

    @Test
    fun parallelEngineTestRunsAllAndReportsHonestCount() = runTest {
        val summary = EngineTeamTalkBus.runParallelEngineTest(stepDelayMs = 0L)
        assertTrue(summary.contains("16 working"))
        assertTrue(summary.contains("0 failed"))
        assertEquals("3 of 18 running", EngineTeamTalkBus.state.value.countBadgeText)
    }

    @Test
    fun voiceQuietPolicyAndBigActionApprovalGateWorkSafely() {
        assertFalse(EngineTeamTalkBus.shouldSpeakProactively(critical = false, isLiveCallActive = true, isDrivingMode = false))
        assertFalse(EngineTeamTalkBus.shouldSpeakProactively(critical = false, isLiveCallActive = false, isDrivingMode = true))
        assertTrue(EngineTeamTalkBus.shouldSpeakProactively(critical = true, isLiveCallActive = true, isDrivingMode = true))
        assertTrue(EngineTeamTalkBus.shouldSpeakProactively(critical = false, isLiveCallActive = false, isDrivingMode = false))

        assertTrue(EngineTeamTalkBus.isBigAction("shut down server now"))
        assertTrue(EngineTeamTalkBus.isBigAction("send money to Ali"))
        assertFalse(EngineTeamTalkBus.isBigAction("check the server"))

        val pending = EngineTeamTalkBus.requestBigActionApproval("send money to Ali", "calls_msgs", "Financial action")
        assertNotNull(EngineTeamTalkBus.state.value.pendingApproval)
        assertEquals(pending.id, EngineTeamTalkBus.state.value.pendingApproval?.id)

        EngineTeamTalkBus.resolvePendingApproval(approved = false)
        assertNull(EngineTeamTalkBus.state.value.pendingApproval)
    }
}
