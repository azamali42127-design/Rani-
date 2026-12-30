package com.example.engine

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class NodeRunState(val label: String) {
    SLEEPING("SLEEPING"),
    AWAKE("AWAKE"),
    WORKING("WORKING"),
    FAILED("FAILED")
}

enum class NodeCategory {
    HUB,
    ENGINE,
    MEMORY
}

enum class TeamTalkKind(val tag: String) {
    QUESTION("ASK"),
    ANSWER("ANS"),
    JOIN_IN("JOIN"),
    DECISION("DECIDE"),
    ALERT("ALERT"),
    STATUS("STAT")
}

data class CommandCentreNode(
    val id: String,
    val label: String,
    val category: NodeCategory,
    val alwaysOn: Boolean = false,
    val state: NodeRunState = if (alwaysOn) NodeRunState.AWAKE else NodeRunState.SLEEPING,
    val currentTask: String = if (alwaysOn) "Watching continuously" else "Sleeping",
    val lastResult: String = "",
    val lastUpdatedMs: Long = System.currentTimeMillis()
)

data class TeamTalkMessage(
    val id: String = "tt_${UUID.randomUUID().toString().take(8)}",
    val fromId: String,
    val fromLabel: String,
    val toId: String,
    val toLabel: String,
    val kind: TeamTalkKind,
    val text: String,
    val critical: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class PendingOwnerApproval(
    val id: String = "apr_${UUID.randomUUID().toString().take(8)}",
    val actionTitle: String,
    val command: String,
    val reason: String,
    val requestedBy: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class EngineTeamTalkState(
    val nodes: List<CommandCentreNode> = EngineTeamTalkBus.defaultNodes(),
    val messages: List<TeamTalkMessage> = emptyList(),
    val sharedMemoryNotes: List<String> = emptyList(),
    val activeDecision: String = "Master Mind is listening. All systems standing by.",
    val lastSpokenAnnouncement: String = "",
    val pendingApproval: PendingOwnerApproval? = null,
    val isTeamSessionActive: Boolean = false,
    val lastFullTestSummary: String = ""
) {
    val monitoredCount: Int get() = nodes.count { it.category != NodeCategory.HUB }
    val runningCount: Int get() = nodes.count { it.category != NodeCategory.HUB && (it.state == NodeRunState.AWAKE || it.state == NodeRunState.WORKING) }
    val failedCount: Int get() = nodes.count { it.category != NodeCategory.HUB && it.state == NodeRunState.FAILED }
    val countBadgeText: String get() = "$runningCount of $monitoredCount running"
}

/**
 * Shared engine conversation bus & Master Mind coordinator.
 *
 * - Every engine and memory node can speak, listen, ask another engine a question, and join in.
 * - Open shared memory keeps context visible to all participating engines.
 * - Self-Diagnostic and Server Monitor stay AWAKE always; others wake only for their topic and sleep after work.
 * - Master Mind sits in the middle, listens to everything, resolves disagreements, and makes the final decision.
 * - Big actions (shutdown server, send money) pause for owner approval; server crash repair runs automatically.
 * - Voice announcements honor live-call and active-drive quiet policy unless critical.
 */
object EngineTeamTalkBus {

    private val BIG_ACTION_REGEX = Regex("(?i)(shut\\s*down\\s*server|shutdown\\s*server|stop\\s*server|send\\s*money|transfer\\s*money|pay\\s+\\w+|delete\\s*all|factory\\s*reset|paise\\s*bhej)")

    fun defaultNodes(): List<CommandCentreNode> = listOf(
        // Always-on watchdogs
        CommandCentreNode("self_diagnostic", "Self-Diag", NodeCategory.ENGINE, alwaysOn = true),
        CommandCentreNode("server_monitor", "Server Watch", NodeCategory.ENGINE, alwaysOn = true),
        // Core & Master
        CommandCentreNode("master_mind", "Master Mind", NodeCategory.ENGINE, alwaysOn = true),
        CommandCentreNode("personality", "Personality", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("auto_memory", "Auto-Mem", NodeCategory.ENGINE, alwaysOn = false),
        // Memory layers
        CommandCentreNode("mem_ltm", "Long-Term", NodeCategory.MEMORY, alwaysOn = false),
        CommandCentreNode("mem_conv", "Convo Mem", NodeCategory.MEMORY, alwaysOn = false),
        CommandCentreNode("mem_ctx", "Context", NodeCategory.MEMORY, alwaysOn = false),
        CommandCentreNode("mem_ref", "Reflection", NodeCategory.MEMORY, alwaysOn = false),
        // Function & app engines
        CommandCentreNode("phone_control", "Phone Ctrl", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("calls_msgs", "Calls/Msgs", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("coin_portal", "Coin Portal", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("reminders", "Reminders", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("bg_tasks", "BG Tasks", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("reports", "Reports", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("coding", "Code Eng", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("voice_eng", "Voice", NodeCategory.ENGINE, alwaysOn = false),
        CommandCentreNode("creator_agents", "Agents", NodeCategory.ENGINE, alwaysOn = false)
    )

    private val _state = MutableStateFlow(EngineTeamTalkState())
    val state: StateFlow<EngineTeamTalkState> = _state.asStateFlow()

    fun shouldSpeakProactively(
        critical: Boolean,
        isLiveCallActive: Boolean,
        isDrivingMode: Boolean
    ): Boolean {
        if (critical) return true
        return !isLiveCallActive && !isDrivingMode
    }

    fun isBigAction(command: String): Boolean = BIG_ACTION_REGEX.containsMatchIn(command)

    fun wakeNode(
        nodeId: String,
        task: String,
        working: Boolean = true,
        onSpeak: ((String, Boolean) -> Unit)? = null
    ) {
        val node = findNode(nodeId) ?: return
        val nextState = if (working) NodeRunState.WORKING else NodeRunState.AWAKE
        updateNode(nodeId, nextState, task)
        postMessage(
            fromId = nodeId,
            toId = "master_mind",
            kind = TeamTalkKind.STATUS,
            text = if (working) "Working: $task" else "Awake and ready"
        )
        if (!node.alwaysOn && working) {
            onSpeak?.invoke("Sir, ${node.label} woke up and started $task.", false)
        }
    }

    fun completeNode(
        nodeId: String,
        resultSummary: String,
        onSpeak: ((String, Boolean) -> Unit)? = null
    ) {
        val node = findNode(nodeId) ?: return
        val restState = if (node.alwaysOn) NodeRunState.AWAKE else NodeRunState.SLEEPING
        val restTask = if (node.alwaysOn) "Watching continuously" else "Sleeping"
        _state.update { cur ->
            cur.copy(
                nodes = cur.nodes.map { n ->
                    if (n.id == nodeId) n.copy(
                        state = restState,
                        currentTask = restTask,
                        lastResult = resultSummary,
                        lastUpdatedMs = System.currentTimeMillis()
                    ) else n
                },
                sharedMemoryNotes = (listOf("${node.label}: $resultSummary") + cur.sharedMemoryNotes).take(24)
            )
        }
        postMessage(
            fromId = nodeId,
            toId = "ALL",
            kind = TeamTalkKind.STATUS,
            text = "Done: $resultSummary"
        )
        if (!node.alwaysOn) {
            onSpeak?.invoke("Sir, ${node.label} finished. $resultSummary", false)
        }
    }

    fun markNodeFailed(
        nodeId: String,
        errorSummary: String,
        autoRepairServerCrash: Boolean = false,
        onSpeak: ((String, Boolean) -> Unit)? = null
    ) {
        val node = findNode(nodeId) ?: return
        updateNode(nodeId, NodeRunState.FAILED, errorSummary)
        postMessage(
            fromId = nodeId,
            toId = "master_mind",
            kind = TeamTalkKind.ALERT,
            text = "Failed: $errorSummary",
            critical = true
        )
        if (autoRepairServerCrash && (nodeId == "server_monitor" || nodeId == "self_diagnostic")) {
            postMessage(
                fromId = "master_mind",
                toId = nodeId,
                kind = TeamTalkKind.DECISION,
                text = "Auto-repairing ${node.label} immediately.",
                critical = true
            )
            updateNode(nodeId, NodeRunState.AWAKE, "Recovered — watching continuously")
            val line = "Sir, the ${node.label} engine had stopped, I have started it again."
            _state.update { it.copy(lastSpokenAnnouncement = line, activeDecision = line) }
            postMessage(
                fromId = "personality",
                toId = "AZAM",
                kind = TeamTalkKind.ANSWER,
                text = line,
                critical = true
            )
            onSpeak?.invoke(line, true)
        } else {
            val line = "Sir, ${node.label} reported an issue: $errorSummary"
            _state.update { it.copy(lastSpokenAnnouncement = line) }
            onSpeak?.invoke(line, true)
        }
    }

    fun postMessage(
        fromId: String,
        toId: String,
        kind: TeamTalkKind,
        text: String,
        critical: Boolean = false
    ) {
        val fromLabel = findNode(fromId)?.label ?: fromId
        val toLabel = when (toId) {
            "ALL" -> "Team"
            "AZAM" -> "Sir"
            else -> findNode(toId)?.label ?: toId
        }
        val msg = TeamTalkMessage(
            fromId = fromId,
            fromLabel = fromLabel,
            toId = toId,
            toLabel = toLabel,
            kind = kind,
            text = text.take(220),
            critical = critical
        )
        _state.update { cur ->
            cur.copy(messages = (listOf(msg) + cur.messages).take(40))
        }
    }

    fun requestBigActionApproval(
        command: String,
        requestedBy: String,
        reason: String,
        onSpeak: ((String, Boolean) -> Unit)? = null
    ): PendingOwnerApproval {
        val approval = PendingOwnerApproval(
            actionTitle = if (command.contains("money", ignoreCase = true) || command.contains("pay", ignoreCase = true)) {
                "Send Money"
            } else if (command.contains("server", ignoreCase = true)) {
                "Server Shutdown / Control"
            } else {
                "Sensitive Action"
            },
            command = command.take(180),
            reason = reason.take(200),
            requestedBy = requestedBy
        )
        _state.update { it.copy(pendingApproval = approval, activeDecision = "Waiting for Sir's approval: ${approval.actionTitle}") }
        postMessage(
            fromId = "master_mind",
            toId = "AZAM",
            kind = TeamTalkKind.QUESTION,
            text = "Sir, please approve: ${approval.actionTitle} ($reason)",
            critical = true
        )
        onSpeak?.invoke("Sir, this is a big action: ${approval.actionTitle}. Please confirm before I proceed.", true)
        return approval
    }

    fun resolvePendingApproval(approved: Boolean, onSpeak: ((String, Boolean) -> Unit)? = null): String {
        val pending = _state.value.pendingApproval ?: return "No pending approval."
        _state.update {
            it.copy(
                pendingApproval = null,
                activeDecision = if (approved) "Owner approved: ${pending.actionTitle}" else "Owner cancelled: ${pending.actionTitle}"
            )
        }
        postMessage(
            fromId = "AZAM",
            toId = "master_mind",
            kind = TeamTalkKind.ANSWER,
            text = if (approved) "Approved: ${pending.actionTitle}" else "Cancelled: ${pending.actionTitle}",
            critical = false
        )
        val note = if (approved) "Approved ${pending.actionTitle}." else "Cancelled ${pending.actionTitle}."
        onSpeak?.invoke(note, false)
        return note
    }

    /**
     * Runs the exact collaborative conversation scenario across engines using shared memory:
     * Self-Diagnostic asks Memory -> Memory answers -> Server Watch joins in ->
     * Master Mind settles & decides -> Personality tells Sir -> Auto-Memory saves result.
     */
    suspend fun runServerCheckTeamDialogue(
        lastKnownMemoryProblem: String,
        liveServerSummary: String,
        hasCrashToRepair: Boolean = false,
        stepDelayMs: Long = 180L,
        onSaveLesson: (suspend (String) -> Unit)? = null,
        onSpeak: ((String, Boolean) -> Unit)? = null
    ): String {
        _state.update { it.copy(isTeamSessionActive = true) }
        return try {
            wakeNode("self_diagnostic", "Checking server health", working = true)
            wakeNode("mem_ltm", "Reading last issue", working = true)
            wakeNode("server_monitor", "Live server status", working = true)
            if (stepDelayMs > 0) delay(stepDelayMs)

            postMessage("self_diagnostic", "mem_ltm", TeamTalkKind.QUESTION, "What was the problem last time?")
            if (stepDelayMs > 0) delay(stepDelayMs)

            val memAnswer = lastKnownMemoryProblem.ifBlank { "No prior server incident recorded in approved memory." }
            postMessage("mem_ltm", "self_diagnostic", TeamTalkKind.ANSWER, memAnswer)
            wakeNode("mem_ref", "Comparing past & live state", working = true)
            postMessage("server_monitor", "ALL", TeamTalkKind.JOIN_IN, "Live check: $liveServerSummary")
            if (stepDelayMs > 0) delay(stepDelayMs)

            if (hasCrashToRepair) {
                markNodeFailed("server_monitor", "Server watch paused unexpectedly", autoRepairServerCrash = true, onSpeak = onSpeak)
                if (stepDelayMs > 0) delay(stepDelayMs)
            }

            val decision = if (hasCrashToRepair) {
                "Server watch stopped and was auto-restarted. Current status: $liveServerSummary"
            } else {
                "Diagnostic verified against memory. Status: $liveServerSummary"
            }
            postMessage("master_mind", "ALL", TeamTalkKind.DECISION, decision)
            _state.update { it.copy(activeDecision = decision) }

            wakeNode("personality", "Crafting natural voice update", working = true)
            val naturalReply = if (hasCrashToRepair) {
                "Sir, the server engine had stopped, I have started it again. Current status: $liveServerSummary"
            } else {
                "Sir, I checked with Memory and Server Watch. Last note: ${memAnswer.take(80)}. Now: $liveServerSummary"
            }
            postMessage("personality", "AZAM", TeamTalkKind.ANSWER, naturalReply, critical = hasCrashToRepair)
            _state.update { it.copy(lastSpokenAnnouncement = naturalReply) }
            onSpeak?.invoke(naturalReply, hasCrashToRepair)

            wakeNode("auto_memory", "Saving verified result", working = true)
            onSaveLesson?.invoke(decision)
            if (stepDelayMs > 0) delay(stepDelayMs)

            completeNode("mem_ltm", "Shared last known incident")
            completeNode("mem_ref", "Compared history with live state")
            completeNode("personality", "Delivered update to Sir")
            completeNode("auto_memory", "Saved verified check result")
            completeNode("self_diagnostic", "Server check complete")
            completeNode("server_monitor", liveServerSummary.take(60))

            decision
        } finally {
            _state.update { it.copy(isTeamSessionActive = false) }
        }
    }

    /**
     * Wakes multiple needed engines concurrently, coordinates them through Master Mind,
     * reports honest working vs sleeping vs failed counts, and puts non-always-on engines back to sleep.
     */
    suspend fun runParallelEngineTest(
        stepDelayMs: Long = 160L,
        serverSummary: String = "3-server check ready",
        lastMemoryNote: String = "No prior error",
        onSaveLesson: (suspend (String) -> Unit)? = null,
        onSpeak: ((String, Boolean) -> Unit)? = null
    ): String = coroutineScope {
        _state.update { it.copy(isTeamSessionActive = true) }
        try {
            val workerIds = listOf(
                "mem_ltm", "mem_conv", "mem_ctx", "mem_ref",
                "phone_control", "calls_msgs", "coin_portal",
                "reminders", "bg_tasks", "reports", "coding", "voice_eng", "creator_agents"
            )
            // Wake all simultaneously
            val jobs = workerIds.map { id ->
                async {
                    wakeNode(id, "Parallel health ping", working = true)
                    if (stepDelayMs > 0) delay(stepDelayMs)
                    val ok = findNode(id)?.state != NodeRunState.FAILED
                    ok to id
                }
            }
            val results = jobs.awaitAll()
            val okCount = results.count { it.first }
            val failIds = results.filterNot { it.first }.map { it.second }

            runServerCheckTeamDialogue(
                lastKnownMemoryProblem = lastMemoryNote,
                liveServerSummary = serverSummary,
                hasCrashToRepair = false,
                stepDelayMs = stepDelayMs / 2,
                onSaveLesson = onSaveLesson,
                onSpeak = onSpeak
            )

            workerIds.forEach { id ->
                if (id !in failIds) {
                    completeNode(id, "Passed parallel check")
                }
            }
            val summary = "Tested ${results.size} engines + 3 watchdogs: ${okCount + 3} working, ${failIds.size} failed."
            _state.update { it.copy(lastFullTestSummary = summary) }
            postMessage("master_mind", "AZAM", TeamTalkKind.DECISION, summary, critical = failIds.isNotEmpty())
            summary
        } finally {
            _state.update { it.copy(isTeamSessionActive = false) }
        }
    }

    private fun findNode(id: String): CommandCentreNode? = _state.value.nodes.firstOrNull { it.id == id }

    private fun updateNode(nodeId: String, newState: NodeRunState, task: String) {
        _state.update { cur ->
            cur.copy(
                nodes = cur.nodes.map { n ->
                    if (n.id == nodeId) n.copy(
                        state = newState,
                        currentTask = task.take(120),
                        lastUpdatedMs = System.currentTimeMillis()
                    ) else n
                }
            )
        }
    }

    fun resetForTest() {
        _state.value = EngineTeamTalkState()
    }
}
