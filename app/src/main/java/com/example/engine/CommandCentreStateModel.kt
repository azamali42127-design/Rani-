package com.example.engine

import com.example.data.CollectiveOrchestrationLogEntity
import com.example.data.RaniTaskRecord
import com.example.data.RaniTaskStatus
import com.example.network.RaniFlyBackendClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CommandModuleState(val label: String) {
    RUNNING("Running"),
    WAITING("Waiting"),
    COMPLETED("Completed"),
    IDLE("Idle"),
    ERROR("Error"),
    OFFLINE("Offline")
}

enum class CommandTaskState(val label: String) {
    WAITING("Waiting"),
    RUNNING("Running"),
    COMPLETED("Completed"),
    ERROR("Error")
}

data class CoreIntelligenceNode(
    val id: String,
    val title: String,
    val mappedEngineIds: String,
    val description: String,
    val state: CommandModuleState,
    val detail: String,
    val sourceLabel: String,
    val lastUpdatedMs: Long
)

data class CommandCentreTaskItem(
    val id: String,
    val title: String,
    val state: CommandTaskState,
    val sourceLabel: String,
    val engineLabel: String,
    val detail: String,
    val timestampMs: Long
)

data class CommandCentreActivityItem(
    val id: String,
    val timestampMs: Long,
    val source: String,
    val title: String,
    val detail: String,
    val state: CommandModuleState
)

data class BigRaniConnectionSnapshot(
    val baseUrl: String = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
    val overallState: CommandModuleState = CommandModuleState.OFFLINE,
    val statusLabel: String = "Not checked",
    val latencyMs: Long = 0L,
    val healthHttpCode: Int = 0,
    val healthSummary: String = "",
    val enginesEndpointOk: Boolean = false,
    val enginesEndpointNote: String = "Not checked",
    val memoryEndpointOk: Boolean = false,
    val memoryEndpointNote: String = "Not checked",
    val teamTalkEndpointOk: Boolean = false,
    val teamTalkEndpointNote: String = "Not checked",
    val remoteMemory: RaniFlyBackendClient.RemoteMemorySnapshot? = null,
    val remoteEngines: RaniFlyBackendClient.RemoteEnginesSnapshot? = null,
    val remoteTeamTalk: RaniFlyBackendClient.RemoteTeamTalkSnapshot? = null,
    val lastSyncMs: Long = 0L,
    val isSyncing: Boolean = false
)

data class MemoryHubSummary(
    val state: CommandModuleState,
    val ltmActive: Int,
    val ltmPending: Int,
    val turnsCount: Int,
    val contextsCount: Int,
    val reflectionsCount: Int,
    val orchestrationsCount: Int,
    val openConflictsCount: Int,
    val storageLabel: String,
    val statusLine: String
)

data class CommandCentreUiSnapshot(
    val bigRani: BigRaniConnectionSnapshot,
    val memoryHub: MemoryHubSummary,
    val fiveEngines: List<CoreIntelligenceNode>,
    val activeTasks: List<CommandCentreTaskItem>,
    val activityLog: List<CommandCentreActivityItem>,
    val runningEnginesCount: Int,
    val waitingEnginesCount: Int,
    val errorEnginesCount: Int,
    val offlineEnginesCount: Int
)

object CommandCentreStateMapper {

    const val ID_NLU = "nlu_engine"
    const val ID_CONTEXT = "context_mapper"
    const val ID_DIALOGUE = "dialogue_manager"
    const val ID_RESPONSE = "response_generator"
    const val ID_ACTION = "action_orchestrator"

    fun formatTimestamp(timestampMs: Long): String {
        if (timestampMs <= 0L) return "--:--:--"
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    fun buildSnapshot(
        bigRani: BigRaniConnectionSnapshot,
        memoryState: CollectiveMemoryDashboardState,
        teamState: EngineTeamTalkState,
        workflow: WorkflowSnapshot,
        raniTasks: List<RaniTaskRecord>,
        automationTasks: List<AutomationTaskWithSteps>,
        recentLogs: List<CollectiveOrchestrationLogEntity>,
        syncEvents: List<CommandCentreActivityItem>,
        isLiveCallActive: Boolean,
        isSpeaking: Boolean,
        isListening: Boolean
    ): CommandCentreUiSnapshot {
        val remoteEnginesById = bigRani.remoteEngines?.engines
            ?.associateBy { it.id.lowercase(Locale.ROOT) }
            .orEmpty()
        val localNodesById = teamState.nodes.associateBy { it.id }

        val backendReachable = bigRani.overallState == CommandModuleState.RUNNING ||
            bigRani.overallState == CommandModuleState.COMPLETED ||
            bigRani.overallState == CommandModuleState.WAITING

        // 1. Main Conversation Memory hub (real combined counts, never fabricated)
        val remoteMem = bigRani.remoteMemory
        val openConflicts = maxOf(memoryState.openConflicts.size, remoteMem?.openConflicts ?: 0)
        val memState = when {
            memoryState.isRunning -> CommandModuleState.RUNNING
            openConflicts > 0 -> CommandModuleState.ERROR
            bigRani.overallState == CommandModuleState.OFFLINE &&
                memoryState.orchestrationCount == 0 &&
                memoryState.conversationalCount == 0 -> CommandModuleState.OFFLINE
            bigRani.isSyncing -> CommandModuleState.WAITING
            remoteMem != null && remoteMem.overall.equals("WORKING", ignoreCase = true) -> CommandModuleState.RUNNING
            memoryState.overall == DiagnosticHealthState.WORKING -> CommandModuleState.COMPLETED
            memoryState.overall == DiagnosticHealthState.DEGRADED -> CommandModuleState.ERROR
            else -> CommandModuleState.IDLE
        }
        val storageLabel = when {
            remoteMem != null -> "Big Rani ${remoteMem.storageDriver} + Room"
            bigRani.overallState == CommandModuleState.OFFLINE -> "Local Room (Big Rani offline)"
            bigRani.memoryEndpointNote.contains("OLD_DEPLOY") -> "Local Room (remote /api/memory pending deploy)"
            else -> "Local Room SQLite"
        }
        val memHub = MemoryHubSummary(
            state = memState,
            ltmActive = maxOf(memoryState.ltmActiveCount, remoteMem?.ltmActive ?: 0),
            ltmPending = maxOf(memoryState.ltmPendingCount, remoteMem?.ltmPending ?: 0),
            turnsCount = maxOf(memoryState.conversationalCount, remoteMem?.turns ?: 0),
            contextsCount = maxOf(memoryState.contextualCount, remoteMem?.contexts ?: 0),
            reflectionsCount = maxOf(memoryState.reflectionCount, remoteMem?.reflections ?: 0),
            orchestrationsCount = maxOf(memoryState.orchestrationCount, remoteMem?.orchestrations ?: 0),
            openConflictsCount = openConflicts,
            storageLabel = storageLabel,
            statusLine = when {
                memoryState.isRunning -> "Collective 5-layer pipeline active"
                openConflicts > 0 -> "$openConflicts memory conflict(s) need review"
                remoteMem != null -> "Synced with Big Rani • ${remoteMem.overall}"
                bigRani.lastSyncMs == 0L -> "Tap Sync to fetch Big Rani memory status"
                !bigRani.memoryEndpointOk -> "Big Rani memory: ${bigRani.memoryEndpointNote}"
                else -> "Local memory ready"
            }
        )

        val tasks = buildTasks(raniTasks, automationTasks, workflow)
        val hasRunningTask = tasks.any { it.state == CommandTaskState.RUNNING }
        val hasWaitingTask = tasks.any { it.state == CommandTaskState.WAITING }
        val hasErrorTask = tasks.any { it.state == CommandTaskState.ERROR }
        val lastLog = recentLogs.firstOrNull()

        // 2. Five Intelligence Engines (mapped directly to existing backend & Android identifiers)
        val nluRemote = remoteEnginesById["translation"] ?: remoteEnginesById["wake_word"]
        val nluLocal = localNodesById["voice_eng"]
        val nluNode = buildEngineNode(
            id = ID_NLU,
            title = "NLU Engine",
            mappedEngineIds = "translation • wake_word • VOICE_INTELLIGENCE",
            description = "Understands Urdu, Roman Urdu, English, Hindi & intent parsing",
            state = resolveEngineState(
                isFailed = nluLocal?.state == NodeRunState.FAILED ||
                    (workflow.currentStage == WorkflowStage.FAILED && workflow.activeErrorOrWarning?.contains("parse", ignoreCase = true) == true),
                isRunning = isListening || workflow.currentStage == WorkflowStage.INPUT_PARSING ||
                    nluRemote?.state.equals("awake", ignoreCase = true) ||
                    nluLocal?.state == NodeRunState.WORKING,
                isWaiting = workflow.isRetrying && workflow.currentStage == WorkflowStage.INPUT_PARSING,
                isCompleted = workflow.currentStage == WorkflowStage.COMPLETED ||
                    (lastLog != null && lastLog.language.isNotBlank()),
                backendOffline = !backendReachable && !isLiveCallActive && nluLocal?.state != NodeRunState.WORKING
            ),
            detail = when {
                isListening -> "Listening to live voice input"
                workflow.currentStage == WorkflowStage.INPUT_PARSING -> "Parsing: ${workflow.promptPreview.take(60)}"
                nluRemote != null && nluRemote.state.equals("awake", ignoreCase = true) -> nluRemote.lastSummary
                lastLog != null -> "Last: ${lastLog.language} • ${lastLog.tone}"
                !backendReachable -> "Big Rani unreachable; local voice ready when active"
                else -> nluRemote?.lastSummary ?: "Standing by for input"
            },
            sourceLabel = sourceLabelFor(nluRemote != null, backendReachable, nluLocal != null),
            lastUpdatedMs = maxOf(workflow.updatedAtMs, nluLocal?.lastUpdatedMs ?: 0L, lastLog?.createdAt ?: 0L)
        )

        val ctxRemote = remoteEnginesById["memory"]
        val ctxLocal = localNodesById["mem_ctx"]
        val ctxNode = buildEngineNode(
            id = ID_CONTEXT,
            title = "Context Mapper",
            mappedEngineIds = "memory • ORCHESTRATOR • CONTEXTUAL",
            description = "Connects active task, goals, priorities & approved LTM",
            state = resolveEngineState(
                isFailed = openConflicts > 0 || ctxLocal?.state == NodeRunState.FAILED,
                isRunning = memoryState.isRunning ||
                    workflow.currentStage == WorkflowStage.VERIFICATION ||
                    ctxRemote?.state.equals("awake", ignoreCase = true) ||
                    ctxLocal?.state == NodeRunState.WORKING,
                isWaiting = bigRani.isSyncing,
                isCompleted = memHub.contextsCount > 0 || memHub.ltmActive > 0,
                backendOffline = !backendReachable && memHub.contextsCount == 0 && !memoryState.isRunning
            ),
            detail = when {
                openConflicts > 0 -> "$openConflicts open conflict(s) in memory"
                memoryState.isRunning -> "Mapping context across 5 memory layers"
                remoteMem != null -> "Contexts: ${memHub.contextsCount} • LTM: ${memHub.ltmActive}"
                memHub.contextsCount > 0 -> "Local contexts: ${memHub.contextsCount} • LTM: ${memHub.ltmActive}"
                !backendReachable -> "Big Rani offline; no remote context yet"
                else -> "Ready to map session context"
            },
            sourceLabel = sourceLabelFor(ctxRemote != null || remoteMem != null, backendReachable, memHub.contextsCount > 0),
            lastUpdatedMs = maxOf(bigRani.lastSyncMs, ctxLocal?.lastUpdatedMs ?: 0L, lastLog?.createdAt ?: 0L)
        )

        val dlgRemote = remoteEnginesById["master_controller"] ?: remoteEnginesById["feelings"]
        val dlgLocal = localNodesById["master_mind"]
        val dlgNode = buildEngineNode(
            id = ID_DIALOGUE,
            title = "Dialogue Manager",
            mappedEngineIds = "master_controller • feelings • CONVERSATIONAL",
            description = "Manages conversation flow, tone, turns & Master Mind decisions",
            state = resolveEngineState(
                isFailed = dlgLocal?.state == NodeRunState.FAILED,
                isRunning = isLiveCallActive ||
                    teamState.isTeamSessionActive ||
                    dlgRemote?.state.equals("awake", ignoreCase = true) ||
                    dlgLocal?.state == NodeRunState.WORKING,
                isWaiting = teamState.pendingApproval != null,
                isCompleted = memHub.turnsCount > 0 || teamState.messages.isNotEmpty(),
                backendOffline = !backendReachable && !isLiveCallActive && memHub.turnsCount == 0
            ),
            detail = when {
                teamState.pendingApproval != null -> "Waiting for Sir's approval: ${teamState.pendingApproval.actionTitle}"
                isLiveCallActive -> "Live conversation active"
                teamState.isTeamSessionActive -> "Coordinating team dialogue"
                memHub.turnsCount > 0 -> "${memHub.turnsCount} turn(s) tracked • ${teamState.activeDecision.take(54)}"
                !backendReachable -> "Disconnected from Big Rani master_controller"
                else -> dlgRemote?.lastSummary ?: "Listening for conversation turns"
            },
            sourceLabel = sourceLabelFor(dlgRemote != null, backendReachable, true),
            lastUpdatedMs = maxOf(dlgLocal?.lastUpdatedMs ?: 0L, teamState.messages.firstOrNull()?.timestampMs ?: 0L)
        )

        val rspRemote = remoteEnginesById["voice_ai"] ?: remoteEnginesById["pipecat"]
        val rspLocal = localNodesById["personality"]
        val rspNode = buildEngineNode(
            id = ID_RESPONSE,
            title = "Response Generator",
            mappedEngineIds = "voice_ai • pipecat • VOICE_LIVE_STREAM",
            description = "Crafts natural spoken & written responses in user's language",
            state = resolveEngineState(
                isFailed = rspLocal?.state == NodeRunState.FAILED || workflow.currentStage == WorkflowStage.FAILED,
                isRunning = isSpeaking ||
                    workflow.currentStage == WorkflowStage.RESPONSE ||
                    rspRemote?.state.equals("awake", ignoreCase = true) ||
                    rspLocal?.state == NodeRunState.WORKING,
                isWaiting = isLiveCallActive && isListening,
                isCompleted = workflow.currentStage == WorkflowStage.COMPLETED ||
                    teamState.lastSpokenAnnouncement.isNotBlank(),
                backendOffline = !backendReachable && !isLiveCallActive && !isSpeaking
            ),
            detail = when {
                isSpeaking -> "Speaking live response"
                workflow.currentStage == WorkflowStage.RESPONSE -> "Composing response (${workflow.completionPercent}%)"
                teamState.lastSpokenAnnouncement.isNotBlank() -> teamState.lastSpokenAnnouncement.take(72)
                !backendReachable -> "Big Rani voice_ai unreachable"
                else -> rspRemote?.lastSummary ?: "Idle • awaiting response turn"
            },
            sourceLabel = sourceLabelFor(rspRemote != null, backendReachable, isLiveCallActive || teamState.lastSpokenAnnouncement.isNotBlank()),
            lastUpdatedMs = maxOf(workflow.updatedAtMs, rspLocal?.lastUpdatedMs ?: 0L)
        )

        val actRemote = remoteEnginesById["automation"] ?: remoteEnginesById["mastra"]
        val actLocal = localNodesById["bg_tasks"]
        val actNode = buildEngineNode(
            id = ID_ACTION,
            title = "Action Orchestrator",
            mappedEngineIds = "automation • mastra • AUTONOMOUS_AUTOMATION",
            description = "Executes authorized mobile actions, tools & background tasks",
            state = resolveEngineState(
                isFailed = hasErrorTask || actLocal?.state == NodeRunState.FAILED,
                isRunning = hasRunningTask ||
                    workflow.currentStage == WorkflowStage.EXECUTION ||
                    actRemote?.state.equals("awake", ignoreCase = true) ||
                    actLocal?.state == NodeRunState.WORKING,
                isWaiting = hasWaitingTask || teamState.pendingApproval != null,
                isCompleted = tasks.any { it.state == CommandTaskState.COMPLETED },
                backendOffline = !backendReachable && tasks.isEmpty()
            ),
            detail = when {
                hasErrorTask -> "${tasks.count { it.state == CommandTaskState.ERROR }} task(s) failed — inspect Active Tasks"
                hasRunningTask -> "${tasks.count { it.state == CommandTaskState.RUNNING }} task(s) running"
                hasWaitingTask -> "${tasks.count { it.state == CommandTaskState.WAITING }} task(s) waiting"
                tasks.isNotEmpty() -> "${tasks.count { it.state == CommandTaskState.COMPLETED }} completed task(s)"
                !backendReachable -> "Big Rani automation offline"
                else -> actRemote?.lastSummary ?: "No active actions queued"
            },
            sourceLabel = sourceLabelFor(actRemote != null, backendReachable, tasks.isNotEmpty()),
            lastUpdatedMs = maxOf(tasks.firstOrNull()?.timestampMs ?: 0L, actLocal?.lastUpdatedMs ?: 0L, workflow.updatedAtMs)
        )

        val fiveEngines = listOf(nluNode, ctxNode, dlgNode, rspNode, actNode)
        val activityLog = buildActivityLog(
            syncEvents = syncEvents,
            teamMessages = teamState.messages,
            recentLogs = recentLogs,
            workflow = workflow
        )

        return CommandCentreUiSnapshot(
            bigRani = bigRani,
            memoryHub = memHub,
            fiveEngines = fiveEngines,
            activeTasks = tasks,
            activityLog = activityLog,
            runningEnginesCount = fiveEngines.count { it.state == CommandModuleState.RUNNING },
            waitingEnginesCount = fiveEngines.count { it.state == CommandModuleState.WAITING },
            errorEnginesCount = fiveEngines.count { it.state == CommandModuleState.ERROR },
            offlineEnginesCount = fiveEngines.count { it.state == CommandModuleState.OFFLINE }
        )
    }

    private fun buildEngineNode(
        id: String,
        title: String,
        mappedEngineIds: String,
        description: String,
        state: CommandModuleState,
        detail: String,
        sourceLabel: String,
        lastUpdatedMs: Long
    ) = CoreIntelligenceNode(
        id = id,
        title = title,
        mappedEngineIds = mappedEngineIds,
        description = description,
        state = state,
        detail = detail.take(120),
        sourceLabel = sourceLabel,
        lastUpdatedMs = lastUpdatedMs
    )

    private fun resolveEngineState(
        isFailed: Boolean,
        isRunning: Boolean,
        isWaiting: Boolean,
        isCompleted: Boolean,
        backendOffline: Boolean
    ): CommandModuleState = when {
        isFailed -> CommandModuleState.ERROR
        isRunning -> CommandModuleState.RUNNING
        isWaiting -> CommandModuleState.WAITING
        backendOffline -> CommandModuleState.OFFLINE
        isCompleted -> CommandModuleState.COMPLETED
        else -> CommandModuleState.IDLE
    }

    private fun sourceLabelFor(hasRemote: Boolean, backendReachable: Boolean, hasLocal: Boolean): String = when {
        hasRemote && hasLocal -> "Big Rani + Local"
        hasRemote -> "Big Rani"
        !backendReachable && hasLocal -> "Local (offline)"
        !backendReachable -> "Disconnected"
        hasLocal -> "Local"
        else -> "Standby"
    }

    private fun buildTasks(
        raniTasks: List<RaniTaskRecord>,
        automationTasks: List<AutomationTaskWithSteps>,
        workflow: WorkflowSnapshot
    ): List<CommandCentreTaskItem> {
        val items = mutableListOf<CommandCentreTaskItem>()

        if (workflow.currentStage != WorkflowStage.IDLE && workflow.taskId.isNotBlank()) {
            val wState = when (workflow.currentStage) {
                WorkflowStage.COMPLETED -> CommandTaskState.COMPLETED
                WorkflowStage.FAILED -> CommandTaskState.ERROR
                WorkflowStage.INPUT_PARSING, WorkflowStage.VERIFICATION,
                WorkflowStage.EXECUTION, WorkflowStage.RESPONSE ->
                    if (workflow.isRetrying) CommandTaskState.WAITING else CommandTaskState.RUNNING
                WorkflowStage.IDLE -> CommandTaskState.WAITING
            }
            items += CommandCentreTaskItem(
                id = "wf_${workflow.taskId}",
                title = workflow.promptPreview.ifBlank { "Active workflow" },
                state = wState,
                sourceLabel = "Workflow",
                engineLabel = workflow.selectedEngine.ifBlank { "master_controller" },
                detail = "${workflow.currentStage.label} • ${workflow.completionPercent}%" +
                    (workflow.activeErrorOrWarning?.let { " • $it" } ?: ""),
                timestampMs = workflow.updatedAtMs
            )
        }

        raniTasks.take(12).forEach { t ->
            val st = when (t.statusEnum) {
                RaniTaskStatus.PENDING -> CommandTaskState.WAITING
                RaniTaskStatus.RUNNING -> CommandTaskState.RUNNING
                RaniTaskStatus.DONE -> CommandTaskState.COMPLETED
                RaniTaskStatus.FAILED -> CommandTaskState.ERROR
            }
            val ts = t.updatedAt?.toDate()?.time ?: t.createdAt?.toDate()?.time ?: 0L
            items += CommandCentreTaskItem(
                id = "rt_${t.id}",
                title = t.prompt.ifBlank { "Task ${t.id.take(6)}" },
                state = st,
                sourceLabel = "Cloud Task",
                engineLabel = t.selectedEngine,
                detail = when (st) {
                    CommandTaskState.ERROR -> t.errorMessage.orEmpty().ifBlank { "Failed" }
                    CommandTaskState.COMPLETED -> t.resultSummary.orEmpty().ifBlank { "Completed" }
                    CommandTaskState.RUNNING -> "Server: ${t.serverUsed ?: "Big Rani"}"
                    CommandTaskState.WAITING -> "Waiting in queue"
                }.take(100),
                timestampMs = ts
            )
        }

        automationTasks.take(12).forEach { aw ->
            val t = aw.task
            val st = when (t.status.uppercase(Locale.ROOT)) {
                "RUNNING" -> CommandTaskState.RUNNING
                "COMPLETED", "DONE" -> CommandTaskState.COMPLETED
                "FAILED", "ERROR" -> CommandTaskState.ERROR
                else -> CommandTaskState.WAITING
            }
            items += CommandCentreTaskItem(
                id = "at_${t.id}",
                title = t.title.ifBlank { t.goalPrompt.take(50) },
                state = st,
                sourceLabel = "Automation",
                engineLabel = "automation",
                detail = t.reportSummary.ifBlank {
                    "Steps: ${t.currentStepIndex}/${t.totalSteps} (${t.status})"
                }.take(100),
                timestampMs = t.updatedAt
            )
        }

        return items.sortedWith(
            compareBy<CommandCentreTaskItem> {
                when (it.state) {
                    CommandTaskState.RUNNING -> 0
                    CommandTaskState.ERROR -> 1
                    CommandTaskState.WAITING -> 2
                    CommandTaskState.COMPLETED -> 3
                }
            }.thenByDescending { it.timestampMs }
        ).take(20)
    }

    private fun buildActivityLog(
        syncEvents: List<CommandCentreActivityItem>,
        teamMessages: List<TeamTalkMessage>,
        recentLogs: List<CollectiveOrchestrationLogEntity>,
        workflow: WorkflowSnapshot
    ): List<CommandCentreActivityItem> {
        val entries = mutableListOf<CommandCentreActivityItem>()
        entries.addAll(syncEvents)

        teamMessages.take(20).forEach { msg ->
            val st = when (msg.kind) {
                TeamTalkKind.ALERT -> CommandModuleState.ERROR
                TeamTalkKind.QUESTION -> CommandModuleState.WAITING
                TeamTalkKind.ANSWER, TeamTalkKind.DECISION -> CommandModuleState.COMPLETED
                TeamTalkKind.JOIN_IN, TeamTalkKind.STATUS ->
                    if (msg.text.startsWith("Working:", ignoreCase = true)) CommandModuleState.RUNNING else CommandModuleState.IDLE
            }
            entries += CommandCentreActivityItem(
                id = "tt_${msg.id}",
                timestampMs = msg.timestampMs,
                source = "${msg.fromLabel} → ${msg.toLabel}",
                title = msg.kind.tag,
                detail = msg.text,
                state = st
            )
        }

        recentLogs.take(10).forEach { log ->
            val st = when {
                !log.verified -> CommandModuleState.ERROR
                log.severity.equals("HIGH", ignoreCase = true) -> CommandModuleState.WAITING
                else -> CommandModuleState.COMPLETED
            }
            entries += CommandCentreActivityItem(
                id = "cm_${log.id}",
                timestampMs = log.createdAt,
                source = "${log.selectedEngine} • ${log.language}",
                title = if (log.verified) "Memory Run" else "Unverified Run",
                detail = log.problemSummary.ifBlank { log.selectedAgent },
                state = st
            )
        }

        workflow.eventHistory.takeLast(6).forEachIndexed { idx, line ->
            entries += CommandCentreActivityItem(
                id = "wfe_${workflow.taskId}_$idx",
                timestampMs = (workflow.updatedAtMs - (6 - idx)).coerceAtLeast(0L),
                source = "Workflow",
                title = workflow.currentStage.label,
                detail = line,
                state = when (workflow.currentStage) {
                    WorkflowStage.FAILED -> CommandModuleState.ERROR
                    WorkflowStage.COMPLETED -> CommandModuleState.COMPLETED
                    WorkflowStage.IDLE -> CommandModuleState.IDLE
                    else -> CommandModuleState.RUNNING
                }
            )
        }

        return entries
            .sortedByDescending { it.timestampMs }
            .distinctBy { it.id }
            .take(35)
    }
}
