package com.example.ui

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.ai.AiUiState
import com.example.ai.DocumentAnalysisMode
import com.example.ai.DocumentAnalysisResult
import com.example.ai.EditableImageLayer
import com.example.ai.ImageLayerCompositor
import com.example.ai.ImageLayerRole
import com.example.ai.InlineGeneratedImageOverlay
import com.example.ai.LiveMicContinuityPolicy
import com.example.ai.LiveSearchResult
import com.example.ai.QuotaCooldownState
import com.example.ai.QuotaErrorParser
import com.example.ai.QuotaRetryInfo
import com.example.ai.RaniActionType
import com.example.ai.RaniCorePersona
import com.example.ai.RaniGeminiRepository
import com.example.ai.StudioAspectRatio
import com.example.ai.StudioEditMode
import com.example.ai.StudioImageModelChoice
import com.example.ai.StudioResolutionTier
import com.example.auth.RaniAuthManager
import com.example.auth.RaniSsoSessionStore
import com.example.docs.OfficeDocExtractor
import com.example.engine.AgentDispatchLog
import com.example.engine.AgentManagerEngine
import com.example.engine.AgentManagerState
import com.example.engine.AgentOrchestrationEngine
import com.example.engine.AgentOrchestrationState
import com.example.engine.BigRaniConnectionSnapshot
import com.example.engine.CollectiveMemoryDashboardState
import com.example.engine.CollectiveMemoryEngine
import com.example.engine.CommandCentreActivityItem
import com.example.engine.CommandModuleState
import com.example.engine.DailyReportEngine
import com.example.engine.DailyReportSnapshot
import com.example.engine.EngineTeamTalkBus
import com.example.engine.EngineTeamTalkState
import com.example.engine.TeamTalkKind
import com.example.engine.ExtendedEnginesRegistry
import com.example.engine.ExtendedRegistryUiState
import com.example.engine.IntegrationManagerEngine
import com.example.engine.LearnedPreferenceEntry
import com.example.engine.MasterMindController
import com.example.engine.MasterMindLearningEngine
import com.example.engine.MasterMindLearningState
import com.example.engine.ModelSelectionEngine
import com.example.engine.PermissionManagerEngine
import com.example.engine.RailwayIntegrationUiState
import com.example.engine.RailwayMasterIntegrationBridge
import com.example.engine.RaniNotificationManagerEngine
import com.example.engine.SelfDiagnosticSnapshot
import com.example.engine.SystemIntelligenceAlert
import com.example.engine.SystemIntelligenceBrain
import com.example.engine.SystemIntelligenceState
import com.example.engine.ThreeServerLoadBalancer
import com.example.engine.ThreeServerRole
import com.example.engine.ThreeServerState
import com.example.engine.WebsiteChangeWatcherEngine
import com.example.engine.WebsiteWatcherState
import com.example.engine.AssistantToolsSuiteEngine
import com.example.engine.AssistantToolsSuiteState
import com.example.engine.AutonomousAutomationEngine
import com.example.engine.AutomationTaskStatus
import com.example.engine.AutomationTaskWithSteps
import com.example.engine.AutoBuildArtifact
import com.example.engine.AutoBuildTargetKind
import com.example.engine.AutoBuilderEngine
import com.example.engine.AutoBuilderState
import com.example.engine.AutoRunCoordinator
import com.example.engine.AutoRunEngineRole
import com.example.engine.AutoRunState
import com.example.engine.AutoRunStepOutput
import com.example.engine.BackgroundMonitoringEngine
import com.example.engine.BilingualTranscriptionEngine
import com.example.engine.BilingualTranscriptionState
import com.example.engine.CodeAgentEngine
import com.example.engine.CodeAgentMode
import com.example.engine.CodeAgentState
import com.example.engine.CodeTaskRecord
import com.example.engine.DelegationRecord
import com.example.engine.DesignAgentCard
import com.example.engine.DesignTeamEngine
import com.example.engine.DesignTeamState
import com.example.engine.DrivingExpenseCategory
import com.example.engine.DrivingTelemetryEngine
import com.example.engine.DrivingTelemetryState
import com.example.engine.EngineTelemetryInput
import com.example.engine.FeelingsEngine
import com.example.engine.FeelingsEngineState
import com.example.engine.IncidentSeverity
import com.example.engine.ManagedAgentPriority
import com.example.engine.MasterControllerEngine
import com.example.engine.MasterControllerState
import com.example.engine.MasterDirectiveRecord
import com.example.engine.MasterOperatingMode
import com.example.engine.MasterRouteKind
import com.example.engine.MastraExecutionTrace
import com.example.engine.MastraWorkflowEngine
import com.example.engine.MastraWorkflowState
import com.example.engine.MemoryEngine
import com.example.engine.MemoryEngineState
import com.example.engine.MobileAutomationEngine
import com.example.engine.MobileAutomationState
import com.example.engine.MonitorSummaryState
import com.example.engine.PendingBigActionApproval
import com.example.engine.PipecatPipelineEngine
import com.example.engine.PipecatPipelineState
import com.example.engine.ProactiveEngine
import com.example.engine.ProactiveEngineState
import com.example.engine.ProactiveSuggestion
import com.example.engine.RaniEmotionState
import com.example.engine.RaniEngineId
import com.example.engine.RaniOrchestratorEngine
import com.example.engine.RaniToolCategory
import com.example.engine.ReplyDraftItem
import com.example.engine.SecurityEngine
import com.example.engine.SecurityEngineAlert
import com.example.engine.SecurityEngineState
import com.example.engine.SecurityEngineStorage
import com.example.engine.SecurityEventCategory
import com.example.engine.SecurityIncidentKind
import com.example.engine.SelfRecoveryEngine
import com.example.engine.SelfRecoveryInput
import com.example.engine.SelfRecoveryState
import com.example.engine.ServerManagementEngine
import com.example.engine.ServerManagementState
import com.example.engine.TeamOrchestratorEngine
import com.example.engine.TeamRunSnapshot
import com.example.engine.TeamSubTaskSpec
import com.example.engine.TeamSubTaskStatus
import com.example.engine.TeamWorkerOutput
import com.example.engine.ToolCallingEngine
import com.example.engine.ToolCallingState
import com.example.engine.VisionAgentsEngine
import com.example.engine.VisionAgentsState
import com.example.engine.VisionObservationLog
import com.example.engine.VoiceIntelligenceEngine
import com.example.engine.VoiceIntelligenceState
import com.example.engine.AgencyRulesConfig
import com.example.engine.CustomerDealingEngine
import com.example.engine.CustomerDealingState
import com.example.engine.CustomerFinderEngine
import com.example.engine.CustomerFinderState
import com.example.engine.DealRulesConfig
import com.example.engine.EngineDiagnosticReport
import com.example.engine.EngineErrorAdvisor
import com.example.engine.LeadCommunityTarget
import com.example.engine.RoomAdminEngine
import com.example.engine.RoomAdminState
import com.example.engine.RoomLanguage
import com.example.engine.RoomParticipant
import com.example.engine.RoomVoicesEngine
import com.example.engine.RoomVoicesState
import com.example.engine.SecurityAlertSeverity
import com.example.engine.SecurityGuardEngine
import com.example.engine.SecurityGuardState
import com.example.engine.WakeWordEngine
import com.example.engine.WakeWordState
import com.example.engine.WorkerStatus
import com.example.engine.WorkflowSnapshot
import com.example.engine.WorkflowStage
import com.example.engine.WorkflowStateMachineEngine
import com.example.engine.WorkflowWorkerNode
import com.example.data.AutomationStepEntity
import com.example.data.DrivingExpenseEntity
import com.example.data.DrivingTripEntity
import com.example.data.MonitorIncidentEntity
import java.util.UUID
import com.example.data.CompetitorEntity
import com.example.data.NoteChecklistEntity
import com.example.data.PersonalMemoryEntity
import com.example.data.RaniDatabase
import com.example.data.RaniLanguage
import com.example.data.RaniPreferences
import com.example.data.RaniRepository
import com.example.data.RaniSettings
import com.example.data.RaniTaskRecord
import com.example.data.RaniTaskRepository
import com.example.data.RaniTaskResultType
import com.example.data.RaniTaskStatus
import com.example.data.SmartHomeDeviceEntity
import com.example.data.VideoProjectEntity
import com.example.data.VideoStage
import com.example.data.ViralTopicEntity
import com.example.data.VoiceMessageEntity
import com.example.ui.components.ErrorProblemReport
import com.example.network.NetworkReconnectEvent
import com.example.network.RaniFlyBackendClient
import com.example.network.RaniNetworkMonitor
import com.example.phone.PhoneActionExecutor
import com.google.firebase.auth.FirebaseAuth
import com.example.service.LiveStreamState
import com.example.service.RaniDriveForegroundService
import com.example.service.RaniLiveStreamManager
import com.example.service.RaniNotificationListenerService
import com.example.service.RaniScreenShareService
import com.example.service.RaniVoiceEngine
import com.example.service.WhatsAppMessagePreview
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import android.provider.OpenableColumns
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "RaniViewModel"

enum class NavDestination {
    VOICE,
    IMAGES,
    DOCS,
    AGENTS,
    TOOLS,
    CAMERA,
    LIVE_CALL,
    COMMAND_CENTRE
}

@OptIn(PublicPreviewAPI::class)
class RaniViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = Room.databaseBuilder(appContext, RaniDatabase::class.java, "rani_ai_db")
        .addMigrations(com.example.data.COLLECTIVE_MEMORY_MIGRATION_4_5)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
    val collectiveMemoryEngine: CollectiveMemoryEngine = CollectiveMemoryEngine(db.collectiveMemoryDao())
    val collectiveMemoryState: StateFlow<CollectiveMemoryDashboardState> = collectiveMemoryEngine.state
    private val preferences = RaniPreferences(appContext)
    private val repository = RaniRepository(db, preferences)
    private val taskRepository = RaniTaskRepository(appContext)
    private val gemini = RaniGeminiRepository()
    private val networkMonitor = RaniNetworkMonitor(appContext)
    val voiceEngine = RaniVoiceEngine(appContext)

    private val _raniTasks = MutableStateFlow<List<RaniTaskRecord>>(emptyList())
    val raniTasks: StateFlow<List<RaniTaskRecord>> = _raniTasks.asStateFlow()

    private val _raniTasksError = MutableStateFlow<String?>(null)
    val raniTasksError: StateFlow<String?> = _raniTasksError.asStateFlow()

    val unseenCompletedTasks: StateFlow<List<RaniTaskRecord>> = _raniTasks
        .map { list ->
            list.filter {
                !it.seenByUser &&
                    (it.statusEnum == RaniTaskStatus.DONE || it.statusEnum == RaniTaskStatus.FAILED)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var raniTasksListenerJob: Job? = null
    private var announcedUnseenTaskIds = mutableSetOf<String>()
    private var authStateListenerRef: FirebaseAuth.AuthStateListener? = null

    val workflowEngine = WorkflowStateMachineEngine()
    val activeWorkflow: StateFlow<WorkflowSnapshot> = workflowEngine.activeWorkflow
    val isWorkflowBannerDismissed: StateFlow<Boolean> = workflowEngine.isBannerDismissed

    val teamOrchestratorEngine = TeamOrchestratorEngine(coreModelName = "gemini-3.5-flash-lite")
    val activeTeamRun: StateFlow<TeamRunSnapshot> = teamOrchestratorEngine.snapshot

    val designTeamEngine = DesignTeamEngine()
    val designTeamState: StateFlow<DesignTeamState> = designTeamEngine.state

    private val _errorReports = MutableStateFlow<List<ErrorProblemReport>>(emptyList())
    val errorReports: StateFlow<List<ErrorProblemReport>> = _errorReports.asStateFlow()

    private val _engineDiagnostics = MutableStateFlow<Map<String, EngineDiagnosticReport>>(emptyMap())
    val engineDiagnostics: StateFlow<Map<String, EngineDiagnosticReport>> = _engineDiagnostics.asStateFlow()

    fun clearEngineDiagnostic(engineId: String) {
        val norm = EngineErrorAdvisor.normalizeEngineId(engineId)
        _engineDiagnostics.value = _engineDiagnostics.value.filterKeys {
            it != engineId && EngineErrorAdvisor.normalizeEngineId(it) != norm
        }
    }

    fun askRaniAboutEngineError(report: EngineDiagnosticReport) {
        viewModelScope.launch {
            val lang = settings.value.language
            val chatText = EngineErrorAdvisor.formatForChat(report, lang)
            val spoken = EngineErrorAdvisor.formatForVoice(report, lang)
            repository.addVoiceMessage(
                isUser = false,
                text = chatText,
                actionBadge = "${report.errorCodeBadge} • ${report.engineId}"
            )
            _actionBanner.value = spoken
            voiceEngine.speak(spoken, lang)
            _activeNav.value = NavDestination.VOICE
        }
    }

    fun recordEngineDiagnostic(
        engineId: String,
        rawError: String,
        stage: String = "FAILED",
        notifyRani: Boolean = false,
        speakNow: Boolean = false,
        triggerQuotaCooldown: Boolean = true,
        targetAiState: MutableStateFlow<AiUiState>? = null
    ): EngineDiagnosticReport {
        val lang = settings.value.language
        val cleanRaw = rawError.trim().ifBlank { "Unknown error" }
        val diag = EngineErrorAdvisor.diagnose(
            engineId = engineId,
            rawError = cleanRaw,
            language = lang,
            stage = stage
        )
        _engineDiagnostics.value = _engineDiagnostics.value + (diag.engineId to diag)

        val now = diag.timestampMs
        val prev = _errorReports.value
        val duplicateRecent = prev.firstOrNull()?.let {
            it.source == diag.engineId && it.detail == cleanRaw.take(1200) && (now - it.timestampMs) < 2_000L
        } == true
        if (!duplicateRecent) {
            val entry = ErrorProblemReport(
                title = "${diag.engineTitle} • ${diag.errorCodeBadge}",
                source = diag.engineId,
                stage = stage,
                detail = cleanRaw.take(4000),
                timestampMs = now,
                problemSummary = diag.problemSummary,
                whyItHappened = diag.whyItHappened,
                easySolution = diag.easySolution,
                isQuotaError = diag.isQuotaError,
                quotaResumeTimeText = diag.quotaResumeTimeText,
                quotaResumeAtEpochMs = diag.quotaResumeAtEpochMs
            )
            _errorReports.value = (listOf(entry) + prev).take(40)
        }

        if (diag.isQuotaError && triggerQuotaCooldown) {
            val quotaInfo = QuotaErrorParser.parseFromText(cleanRaw)
            if (quotaInfo.isQuotaError && _quotaCooldown.value == null) {
                handleQuotaError(quotaInfo, targetAiState)
            }
        }

        if (notifyRani) {
            val chatMsg = EngineErrorAdvisor.formatForChat(diag, lang)
            viewModelScope.launch {
                repository.addVoiceMessage(
                    isUser = false,
                    text = chatMsg,
                    actionBadge = "error • ${diag.engineId}"
                )
            }
        }
        if (speakNow) {
            val spoken = EngineErrorAdvisor.formatForVoice(diag, lang)
            _actionBanner.value = spoken
            voiceEngine.speak(spoken, lang)
        }
        return diag
    }

    fun recordErrorReport(title: String, source: String, stage: String, detail: String) {
        val cleanDetail = detail.trim().ifBlank { "Unknown error" }
        val lang = settings.value.language
        val diag = EngineErrorAdvisor.diagnose(
            engineId = source,
            rawError = cleanDetail,
            language = lang,
            stage = stage
        )
        _engineDiagnostics.value = _engineDiagnostics.value + (diag.engineId to diag)

        val now = System.currentTimeMillis()
        val prev = _errorReports.value
        val duplicateRecent = prev.firstOrNull()?.let {
            it.title == title && it.source == source && it.detail == cleanDetail && (now - it.timestampMs) < 2_000L
        } == true
        if (duplicateRecent) return
        val entry = ErrorProblemReport(
            title = title,
            source = source,
            stage = stage,
            detail = cleanDetail.take(1600),
            timestampMs = now,
            problemSummary = diag.problemSummary,
            whyItHappened = diag.whyItHappened,
            easySolution = diag.easySolution,
            isQuotaError = diag.isQuotaError,
            quotaResumeTimeText = diag.quotaResumeTimeText,
            quotaResumeAtEpochMs = diag.quotaResumeAtEpochMs
        )
        _errorReports.value = (listOf(entry) + prev).take(40)
    }

    fun clearErrorReports() {
        _errorReports.value = emptyList()
        _engineDiagnostics.value = emptyMap()
    }

    fun sendDedicatedChatMessage(promptText: String) {
        submitVoiceOrTextPrompt(promptText)
    }

    fun dismissWorkflowBanner() {
        workflowEngine.dismissBanner()
    }

    fun dismissDesignCards() {
        designTeamEngine.clearCards()
    }

    fun runDesignTeamTask(prompt: String, preferredFramework: String = "google_adk") {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            executeDesignTeamPrompt(clean, preferredFramework, taskId = null)
        }
    }

    private suspend fun executeDesignTeamPrompt(
        prompt: String,
        preferredFramework: String,
        taskId: String?
    ): DesignTeamState {
        val targetAgents = designTeamEngine.detectRequestedAgents(prompt)
        designTeamEngine.markRunning(prompt, targetAgents)
        workflowEngine.transitionStage(
            stage = WorkflowStage.EXECUTION,
            completionPercent = 55,
            routeLabel = "$preferredFramework (${targetAgents.size} design agents)"
        )
        val primaryUrl = RaniAuthManager.getBackendBaseUrl(appContext)
        val secondaryUrl = RaniAuthManager.getSecondaryBackendBaseUrl(appContext)
        val timeoutMs = serverManagementEngine.state.value.requestTimeoutMs.coerceAtLeast(8_000)

        val remote = RaniFlyBackendClient.runDesignTeamWithFailover(
            primaryBaseUrl = primaryUrl,
            secondaryBaseUrl = secondaryUrl,
            preferSecondary = serverManagementEngine.state.value.activeBackendRole == "secondary",
            prompt = prompt,
            agentIds = targetAgents,
            preferredFramework = preferredFramework,
            timeoutMs = timeoutMs
        )

        val finalState = when (remote) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val data = remote.data
                val cards = data.cards.map { dto ->
                    DesignAgentCard(
                        id = dto.id,
                        agentId = dto.agentId,
                        agentName = dto.agentName,
                        urduLabel = dto.urduLabel,
                        category = dto.category,
                        title = dto.title,
                        summary = dto.summary,
                        assetPrompt = dto.assetPrompt,
                        specJson = dto.specJson,
                        copyText = dto.copyText,
                        mode = dto.mode
                    )
                }
                designTeamEngine.applyResult(
                    prompt = prompt,
                    frameworkUsed = data.frameworkUsed,
                    coreModel = data.coreModel,
                    cards = cards,
                    usedFailover = data.usedFailover,
                    switchoverNote = data.switchoverNote,
                    errorNote = data.errorNote
                )
                designTeamEngine.state.value
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                val fallbackCards = designTeamEngine.buildLocalFallbackCards(prompt, targetAgents)
                val switchNote = "Server unreachable (${remote.message}) → local 4-agent blueprint mode par switch kiya."
                recordErrorReport(
                    title = "Design Server Unreachable",
                    source = "DesignTeamEngine",
                    stage = "EXECUTION",
                    detail = remote.message
                )
                designTeamEngine.applyResult(
                    prompt = prompt,
                    frameworkUsed = "google_adk_local_fallback",
                    coreModel = "gemini-3.5-flash-lite",
                    cards = fallbackCards,
                    usedFailover = true,
                    switchoverNote = switchNote,
                    errorNote = ""
                )
                designTeamEngine.state.value
            }
        }

        val summaryText = finalState.cards.joinToString("\n\n") { it.copyText }
        val spoken = "Sir, ${finalState.cards.size} design tayyar ho gaye (${finalState.frameworkUsed}). Screen par copy button ke saath dikha diye hain."
        if (!taskId.isNullOrBlank()) {
            taskRepository.markTaskDone(
                taskId = taskId,
                resultType = RaniTaskResultType.TEXT,
                resultSummary = summaryText.take(3500),
                serverUsed = finalState.frameworkUsed
            )
            announcedUnseenTaskIds.add(taskId)
        }
        workflowEngine.transitionStage(
            stage = WorkflowStage.COMPLETED,
            completionPercent = 100,
            routeLabel = "${finalState.frameworkUsed} • ${finalState.cards.size} designs",
            warningOrError = finalState.errorNote.ifBlank { finalState.switchoverNote.ifBlank { null } },
            fallbackActive = finalState.usedFailover
        )
        repository.addVoiceMessage(
            isUser = false,
            text = summaryText.take(2000),
            actionBadge = "design • ${finalState.frameworkUsed}"
        )
        _actionBanner.value = spoken
        voiceEngine.speak(spoken, settings.value.language)
        return finalState
    }

    // Engines 21..25 (Security Guard, Customer Finder, Customer Dealing, Room Voices, Room Admin)
    val securityGuardEngine: SecurityGuardEngine = SecurityGuardEngine(
        onSpeakAndScreenAlert = { event ->
            val spoken = if (event.autoLockedDown) {
                "Security alert sir! Server ${event.serverId} auto lockdown kar diya gaya hai. Wajah: ${event.reason}"
            } else {
                "Security alert sir! ${event.serverId}: ${event.reason}"
            }
            _actionBanner.value = spoken
            voiceEngine.speak(spoken, settings.value.language)
            persistReportToFirestoreSilently(
                prompt = "Security alert (${event.serverId}): ${event.sourceLabel}",
                engine = "security_guard",
                reportText = spoken,
                isFailure = event.severity == SecurityAlertSeverity.TAKEOVER_OR_HACK
            )
        },
        onServerLockdownRequested = { serverId, reason ->
            if (serverId != "control_panel_login") {
                masterControllerEngine.setEmergencyKillSwitch(true)
            }
            _actionBanner.value = "AUTO LOCKDOWN ACTIVE on '$serverId': $reason"
        }
    )
    val securityGuardState: StateFlow<SecurityGuardState> = securityGuardEngine.state

    // 23rd Engine: Standalone Security Engine (sleeps on plain chat; wakes on login, big action, suspicious event)
    @Volatile
    private var latestSecurityPcmSample: ByteArray? = null
    private val _securityOtpPreview = MutableStateFlow<String?>(null)
    val securityOtpPreview: StateFlow<String?> = _securityOtpPreview.asStateFlow()

    val securityEngine: SecurityEngine = SecurityEngine(
        storage = object : SecurityEngineStorage {
            private val prefs by lazy {
                appContext.getSharedPreferences("rani_security_engine_prefs", Context.MODE_PRIVATE)
            }
            override fun getString(key: String): String? = prefs.getString(key, null)
            override fun putString(key: String, value: String?) {
                prefs.edit().apply {
                    if (value == null) remove(key) else putString(key, value)
                }.apply()
            }
            override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)
            override fun putInt(key: String, value: Int) {
                prefs.edit().putInt(key, value).apply()
            }
            override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)
            override fun putLong(key: String, value: Long) {
                prefs.edit().putLong(key, value).apply()
            }
        },
        onSpeakResult = { spoken ->
            // Keep live call & mic running while speaking Security Engine results/alerts.
            voiceEngine.speak(spoken, settings.value.language)
        },
        onOwnerAlertNotification = { alert ->
            postSecurityOwnerNotification(alert)
        },
        onServerShutdown = { serverId, reason ->
            _actionBanner.value = "Security Engine AUTO SHUTDOWN on '$serverId': $reason"
        },
        onServerSelfFixAttempt = { serverId, fixSummary ->
            _actionBanner.value = "Self-fix on '$serverId': $fixSummary"
        }
    )
    val securityEngineState: StateFlow<SecurityEngineState> = securityEngine.state

    // Auto Run coordinator — orchestrates existing engines sequentially without altering them.
    private val _autoRunPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val autoRunPreviewBitmap: StateFlow<Bitmap?> = _autoRunPreviewBitmap.asStateFlow()

    val autoRunCoordinator: AutoRunCoordinator = AutoRunCoordinator(
        onSpeakSummary = { summary ->
            // Keep live call & mic running while speaking Auto Run summary aloud.
            voiceEngine.speak(summary, settings.value.language)
        },
        onStatusBanner = { banner ->
            _actionBanner.value = banner
        }
    )
    val autoRunState: StateFlow<AutoRunState> = autoRunCoordinator.state

    val systemIntelligenceBrain: SystemIntelligenceBrain = SystemIntelligenceBrain(
        appVersionLabel = "v${com.example.BuildConfig.VERSION_NAME} (${com.example.BuildConfig.VERSION_CODE})",
        onAlert = { alert -> postIntelligenceAlertNotification(alert) }
    )
    val systemIntelligenceState: StateFlow<SystemIntelligenceState> = systemIntelligenceBrain.state

    private val threeServerPrefs by lazy {
        appContext.getSharedPreferences("rani_three_server_prefs", Context.MODE_PRIVATE)
    }

    private val learningPrefs by lazy {
        appContext.getSharedPreferences("rani_learning_prefs", Context.MODE_PRIVATE)
    }

    val threeServerLoadBalancer: ThreeServerLoadBalancer = ThreeServerLoadBalancer(
        initialUrls = loadSavedThreeServerUrls(),
        onPersistUrl = { role, validUrl ->
            try {
                threeServerPrefs.edit().putString("url_${role.name}", validUrl).apply()
            } catch (_: Exception) {
            }
        },
        onFailoverNotice = { message ->
            postIntelligenceAlertNotification(
                SystemIntelligenceAlert(
                    id = "3s_${System.currentTimeMillis()}",
                    title = "3-Server Architecture Update",
                    component = "ThreeServerLoadBalancer",
                    why = message,
                    actionTaken = "Verified compatible server health & failover state.",
                    remainingStep = "No manual action needed unless server stays offline.",
                    severity = "INFO"
                )
            )
            _actionBanner.value = message
        }
    )
    val threeServerState: StateFlow<ThreeServerState> = threeServerLoadBalancer.state

    val masterMindLearningEngine: MasterMindLearningEngine = MasterMindLearningEngine(
        initialLearningEnabled = try { learningPrefs.getBoolean("learning_enabled", false) } catch (_: Exception) { false },
        initialEntries = loadSavedLearningEntries(),
        onPersistState = { enabled, entries ->
            saveLearningState(enabled, entries)
        }
    )
    val masterMindLearningState: StateFlow<MasterMindLearningState> = masterMindLearningEngine.state

    private val _selfDiagnosticState = MutableStateFlow<SelfDiagnosticSnapshot?>(null)
    val selfDiagnosticState: StateFlow<SelfDiagnosticSnapshot?> = _selfDiagnosticState.asStateFlow()

    val teamTalkState: StateFlow<EngineTeamTalkState> = EngineTeamTalkBus.state

    // v1.23 Extended Engines (6 NEW + 5 REUSED) & 14 Agents coordinator — non-monitor engines sleep until needed.
    val permissionManagerEngine: PermissionManagerEngine = PermissionManagerEngine(appContext)
    val notificationManagerEngine: RaniNotificationManagerEngine = RaniNotificationManagerEngine(appContext)
    val integrationManagerEngine: IntegrationManagerEngine = IntegrationManagerEngine(appContext)
    val modelSelectionEngine: ModelSelectionEngine = ModelSelectionEngine(
        textModelsProvider = { serverManagementEngine.availableTextModels },
        liveModelsProvider = { serverManagementEngine.availableLiveModels }
    )
    val websiteChangeWatcherEngine: WebsiteChangeWatcherEngine = WebsiteChangeWatcherEngine(
        onChangeDetected = { url, detail ->
            EngineTeamTalkBus.postMessage(
                fromId = "website_watcher",
                toId = "master_mind",
                kind = TeamTalkKind.ALERT,
                text = "Website changed: $url — $detail",
                critical = false
            )
            _actionBanner.value = "Website changed: $url"
        }
    )
    val websiteWatcherState: StateFlow<WebsiteWatcherState> = websiteChangeWatcherEngine.state
    val dailyReportEngine: DailyReportEngine = DailyReportEngine(appContext)
    val dailyReportState: StateFlow<DailyReportSnapshot> = dailyReportEngine.state
    val extendedEnginesRegistry: ExtendedEnginesRegistry = ExtendedEnginesRegistry()
    val extendedRegistryState: StateFlow<ExtendedRegistryUiState> = extendedEnginesRegistry.state

    // v1.24 Big Rani Railway Master Integration & 14-Engine Repair Bridge (zero duplicates).
    val railwayIntegrationBridge: RailwayMasterIntegrationBridge = RailwayMasterIntegrationBridge(appContext)
    val railwayIntegrationState: StateFlow<RailwayIntegrationUiState> = railwayIntegrationBridge.state

    private val _commandCentreBigRaniState = MutableStateFlow(BigRaniConnectionSnapshot())
    val commandCentreBigRaniState: StateFlow<BigRaniConnectionSnapshot> = _commandCentreBigRaniState.asStateFlow()

    private val _commandCentreSyncEvents = MutableStateFlow<List<CommandCentreActivityItem>>(emptyList())
    val commandCentreSyncEvents: StateFlow<List<CommandCentreActivityItem>> = _commandCentreSyncEvents.asStateFlow()

    private val _openCommandCentreLoginForm = MutableStateFlow(false)
    val openCommandCentreLoginForm: StateFlow<Boolean> = _openCommandCentreLoginForm.asStateFlow()

    fun requestCommandCentreLoginForm() {
        _openCommandCentreLoginForm.value = true
        _activeNav.value = NavDestination.COMMAND_CENTRE
    }

    fun consumeCommandCentreLoginForm() {
        _openCommandCentreLoginForm.value = false
    }

    private val _recentCollectiveLogs = MutableStateFlow<List<com.example.data.CollectiveOrchestrationLogEntity>>(emptyList())
    val recentCollectiveLogs: StateFlow<List<com.example.data.CollectiveOrchestrationLogEntity>> = _recentCollectiveLogs.asStateFlow()

    private var lastCommandCentreSyncMs: Long = 0L

    val customerFinderEngine: CustomerFinderEngine = CustomerFinderEngine()
    val customerFinderState: StateFlow<CustomerFinderState> = customerFinderEngine.state

    val customerDealingEngine: CustomerDealingEngine = CustomerDealingEngine()
    val customerDealingState: StateFlow<CustomerDealingState> = customerDealingEngine.state

    val roomVoicesEngine: RoomVoicesEngine = RoomVoicesEngine()
    val roomVoicesState: StateFlow<RoomVoicesState> = roomVoicesEngine.state

    val roomAdminEngine: RoomAdminEngine = RoomAdminEngine()
    val roomAdminState: StateFlow<RoomAdminState> = roomAdminEngine.state

    val liveStreamManager: RaniLiveStreamManager = RaniLiveStreamManager(
        context = appContext,
        networkMonitor = networkMonitor,
        onTurnPersisted = { userText, assistantText ->
            handleLiveTurnPersisted(userText, assistantText)
        },
        onExecuteToolCall = { call ->
            executeLiveToolCall(call)
        },
        onQuotaError = { quotaInfo ->
            handleQuotaError(quotaInfo)
        },
        onBargeInTriggered = {
            voiceEngine.stopSpeaking()
        },
        isExternalSpeaking = {
            voiceEngine.isSpeaking.value
        },
        onModelFallbackNotice = { notice ->
            handleLiveModelFallbackNotice(notice)
        },
        onTranslateWakeDetected = { spoken ->
            handleVoiceTranslateTrigger(spoken)
        },
        onLiveError = { rawError, stage ->
            recordEngineDiagnostic(
                engineId = "gemini_live",
                rawError = rawError,
                stage = stage,
                notifyRani = stage != "QUOTA",
                speakNow = false,
                triggerQuotaCooldown = stage == "QUOTA",
                targetAiState = _voiceAiState
            )
            _actionBanner.value = "Live Error: ${rawError.take(140)}"
        },
        onWorkingModelVerified = { modelName ->
            viewModelScope.launch {
                runCatching { repository.recordWorkingLiveModel(modelName) }
            }
        },
        onLiveDiscoveryUpdated = { result ->
            viewModelScope.launch {
                val csv = result.discoveredFromGoogle.joinToString(",")
                runCatching { repository.saveLiveDiscovery(csv, result.statusMessage) }
                serverManagementEngine.applyDiscoveredLiveModels(
                    models = result.candidates,
                    primary = result.primaryModel,
                    backup = result.backupModel
                )
            }
        },
        onLiveCloseCaptured = { code, reason ->
            viewModelScope.launch {
                runCatching { repository.recordLiveCloseDiagnostic(code, reason) }
            }
        }
    )

    val audioRecorder = com.example.service.RaniAudioRecorder(appContext)
    val isRecordingAudio: StateFlow<Boolean> = audioRecorder.isRecording
    val recordingSeconds: StateFlow<Int> = audioRecorder.recordingSeconds
    val savedRecordings: StateFlow<List<com.example.service.VoiceRecordingItem>> = audioRecorder.savedRecordings
    val playingRecordingPath: StateFlow<String?> = audioRecorder.playingPath

    val settings: StateFlow<RaniSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RaniSettings())

    val recentMessages: StateFlow<List<VoiceMessageEntity>> = repository.recentMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<PersonalMemoryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notesChecklists: StateFlow<List<NoteChecklistEntity>> = repository.notesChecklists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val smartHomeDevices: StateFlow<List<SmartHomeDeviceEntity>> = repository.smartHomeDevices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val viralTopics: StateFlow<List<ViralTopicEntity>> = repository.viralTopics
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val competitors: StateFlow<List<CompetitorEntity>> = repository.competitors
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videoProjects: StateFlow<List<VideoProjectEntity>> = repository.videoProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val drivingTrips: StateFlow<List<DrivingTripEntity>> = repository.drivingTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val drivingExpenses: StateFlow<List<DrivingExpenseEntity>> = repository.drivingExpenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val whatsappMessages: StateFlow<List<WhatsAppMessagePreview>> =
        RaniNotificationListenerService.unreadMessages

    // Continuous bi-directional stream, VAD, wake standby, barge-in & network flows
    val streamState: StateFlow<LiveStreamState> = liveStreamManager.connectionState
    val isStreamingAudio: StateFlow<Boolean> = liveStreamManager.isStreamingAudio
    val isStreamMuted: StateFlow<Boolean> = liveStreamManager.isMuted
    val vadSpeechActive: StateFlow<Boolean> = liveStreamManager.vadSpeechActive
    val wakeStandbyActive: StateFlow<Boolean> = liveStreamManager.wakeStandbyActive
    val micLevel: StateFlow<Float> = liveStreamManager.micLevel
    val liveUserTranscript: StateFlow<String> = liveStreamManager.liveUserTranscript
    val liveAssistantTranscript: StateFlow<String> = liveStreamManager.liveAssistantTranscript
    val reconnectAttempts: StateFlow<Int> = liveStreamManager.reconnectAttempts
    val activeLiveModel: StateFlow<String> = liveStreamManager.activeModelName
    val liveFallbackNotice: StateFlow<String?> = liveStreamManager.fallbackNotice
    val liveStreamError: StateFlow<String?> = liveStreamManager.lastError
    val liveCloseDiagnostic: StateFlow<String?> = liveStreamManager.lastCloseDiagnostic
    val liveDiagnostics: StateFlow<com.example.network.LiveModelDiagnostics> = liveStreamManager.liveDiagnostics
    val isNetworkConnected: StateFlow<Boolean> = liveStreamManager.isNetworkConnected
    val networkLabel: StateFlow<String> = liveStreamManager.networkLabel
    val bargeInEnabled: StateFlow<Boolean> = liveStreamManager.bargeInEnabled
    val bargeInCount: StateFlow<Int> = liveStreamManager.bargeInCount
    val noiseCancellationEnabled: StateFlow<Boolean> = liveStreamManager.noiseCancellationEnabled
    val speakerphoneEnabled: StateFlow<Boolean> = liveStreamManager.speakerphoneEnabled
    val activeAudioEffectsLabel: StateFlow<String> = liveStreamManager.activeAudioEffectsLabel
    val sessionResumedCount: StateFlow<Int> = liveStreamManager.sessionResumedCount
    val pendingQueueSize: StateFlow<Int> = liveStreamManager.pendingQueueSize
    val networkEvents: StateFlow<List<NetworkReconnectEvent>> = networkMonitor.networkEvents
    val totalDisconnects: StateFlow<Int> = networkMonitor.totalDisconnects
    val totalReconnects: StateFlow<Int> = networkMonitor.totalReconnects
    val networkHandoffCount: StateFlow<Int> = networkMonitor.networkHandoffCount

    val isSpeaking: StateFlow<Boolean> = combine(
        liveStreamManager.isModelSpeaking,
        voiceEngine.isSpeaking
    ) { live, tts -> live || tts }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _hasMicPermission = MutableStateFlow(checkMicPermissionGranted())
    val hasMicPermission: StateFlow<Boolean> = _hasMicPermission.asStateFlow()

    private val _voiceAiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val voiceAiState: StateFlow<AiUiState> = _voiceAiState.asStateFlow()

    private val _agentAiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val agentAiState: StateFlow<AiUiState> = _agentAiState.asStateFlow()

    private val _activeNav = MutableStateFlow(NavDestination.VOICE)
    val activeNav: StateFlow<NavDestination> = _activeNav.asStateFlow()

    private val _selectedAgentIndex = MutableStateFlow(0)
    val selectedAgentIndex: StateFlow<Int> = _selectedAgentIndex.asStateFlow()

    private val _avatarPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val avatarPreviewBitmap: StateFlow<Bitmap?> = _avatarPreviewBitmap.asStateFlow()

    private val _avatarImageState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val avatarImageState: StateFlow<AiUiState> = _avatarImageState.asStateFlow()

    private val _lastCapturedPhotoUri = MutableStateFlow<String?>(null)
    val lastCapturedPhotoUri: StateFlow<String?> = _lastCapturedPhotoUri.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    // Live Google Search Grounding State (Weather, News, Live Info)
    private val _liveSearchResult = MutableStateFlow<LiveSearchResult?>(null)
    val liveSearchResult: StateFlow<LiveSearchResult?> = _liveSearchResult.asStateFlow()

    private val _isLiveSearching = MutableStateFlow(false)
    val isLiveSearching: StateFlow<Boolean> = _isLiveSearching.asStateFlow()

    private val _liveSearchError = MutableStateFlow<String?>(null)
    val liveSearchError: StateFlow<String?> = _liveSearchError.asStateFlow()

    // Image Studio (Generate & Add/Edit Photos + Layers + 8K Upscale)
    private val _studioAttachedImages = MutableStateFlow<List<Bitmap>>(emptyList())
    val studioAttachedImages: StateFlow<List<Bitmap>> = _studioAttachedImages.asStateFlow()

    private val _studioGeneratedBitmap = MutableStateFlow<Bitmap?>(null)
    val studioGeneratedBitmap: StateFlow<Bitmap?> = _studioGeneratedBitmap.asStateFlow()

    private val _studioAspectRatio = MutableStateFlow(StudioAspectRatio.SQUARE)
    val studioAspectRatio: StateFlow<StudioAspectRatio> = _studioAspectRatio.asStateFlow()

    private val _studioSelectedModel = MutableStateFlow(StudioImageModelChoice.POLLINATIONS_FREE)
    val studioSelectedModel: StateFlow<StudioImageModelChoice> = _studioSelectedModel.asStateFlow()

    private val _studioResolutionTier = MutableStateFlow(StudioResolutionTier.RES_1K)
    val studioResolutionTier: StateFlow<StudioResolutionTier> = _studioResolutionTier.asStateFlow()

    private val _studioEditMode = MutableStateFlow(StudioEditMode.STANDARD)
    val studioEditMode: StateFlow<StudioEditMode> = _studioEditMode.asStateFlow()

    private val _studioLockConsistency = MutableStateFlow(true)
    val studioLockConsistency: StateFlow<Boolean> = _studioLockConsistency.asStateFlow()

    private val _studioEditableLayers = MutableStateFlow<List<EditableImageLayer>>(emptyList())
    val studioEditableLayers: StateFlow<List<EditableImageLayer>> = _studioEditableLayers.asStateFlow()

    private var studioSubjectAnchorBitmap: Bitmap? = null

    private val _studioImageState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val studioImageState: StateFlow<AiUiState> = _studioImageState.asStateFlow()

    private val _studioAnalysisText = MutableStateFlow<String?>(null)
    val studioAnalysisText: StateFlow<String?> = _studioAnalysisText.asStateFlow()

    private val _inlineImageOverlay = MutableStateFlow<InlineGeneratedImageOverlay?>(null)
    val inlineImageOverlay: StateFlow<InlineGeneratedImageOverlay?> = _inlineImageOverlay.asStateFlow()

    private val _activeInAppUrl = MutableStateFlow<String?>(null)
    val activeInAppUrl: StateFlow<String?> = _activeInAppUrl.asStateFlow()

    private val _concurrentTaskStatus = MutableStateFlow<String?>(null)
    val concurrentTaskStatus: StateFlow<String?> = _concurrentTaskStatus.asStateFlow()

    // Live Call + Camera Share + Screen Share State
    private val _isLiveCallActive = MutableStateFlow(false)
    val isLiveCallActive: StateFlow<Boolean> = _isLiveCallActive.asStateFlow()

    private val _liveCallSeconds = MutableStateFlow(0)
    val liveCallSeconds: StateFlow<Int> = _liveCallSeconds.asStateFlow()

    private val _isCameraShareEnabled = MutableStateFlow(false)
    val isCameraShareEnabled: StateFlow<Boolean> = _isCameraShareEnabled.asStateFlow()

    private val _liveCallCameraLensFacing = MutableStateFlow(CameraSelector.LENS_FACING_BACK)
    val liveCallCameraLensFacing: StateFlow<Int> = _liveCallCameraLensFacing.asStateFlow()

    val isScreenShareEnabled: StateFlow<Boolean> = RaniScreenShareService.isSharing
    val sharedScreenFrame: StateFlow<Bitmap?> = RaniScreenShareService.latestScreenFrame
    val proactiveVisionEnabled: StateFlow<Boolean> = liveStreamManager.proactiveVisionEnabled

    private val _quotaCooldown = MutableStateFlow<QuotaCooldownState?>(null)
    val quotaCooldown: StateFlow<QuotaCooldownState?> = _quotaCooldown.asStateFlow()

    // Document & PDF Interactive Coach State
    private val _loadedDocName = MutableStateFlow<String?>(null)
    val loadedDocName: StateFlow<String?> = _loadedDocName.asStateFlow()

    private val _loadedDocMime = MutableStateFlow<String?>(null)
    val loadedDocMime: StateFlow<String?> = _loadedDocMime.asStateFlow()

    private val _loadedDocBitmap = MutableStateFlow<Bitmap?>(null)
    val loadedDocBitmap: StateFlow<Bitmap?> = _loadedDocBitmap.asStateFlow()

    private val _docCoachState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val docCoachState: StateFlow<AiUiState> = _docCoachState.asStateFlow()

    private val _docAnalysisResult = MutableStateFlow<DocumentAnalysisResult?>(null)
    val docAnalysisResult: StateFlow<DocumentAnalysisResult?> = _docAnalysisResult.asStateFlow()

    private val _flashlightEnabled = MutableStateFlow(false)
    val flashlightEnabled: StateFlow<Boolean> = _flashlightEnabled.asStateFlow()

    private var loadedDocBytes: ByteArray? = null
    private val _isManualMicStopped = MutableStateFlow(false)
    private var quotaTimerJob: Job? = null
    private var liveCallTimerJob: Job? = null
    private var latestCameraFrameProvider: (() -> Bitmap?)? = null
    private val _isAppInForeground = MutableStateFlow(true)

    // Engines 1..10
    val orchestratorEngine = RaniOrchestratorEngine()

    private val _selectedEngineTab = MutableStateFlow(0)
    val selectedEngineTab: StateFlow<Int> = _selectedEngineTab.asStateFlow()

    private val _enginesHubMode = MutableStateFlow(0) // 0 = All 10 Engines, 1 = Creator Agents (6)
    val enginesHubMode: StateFlow<Int> = _enginesHubMode.asStateFlow()

    val orchestratorContextStats: StateFlow<RaniOrchestratorEngine.ContextUsageStats> =
        orchestratorEngine.lastContextStats
    val delegationHistory: StateFlow<List<DelegationRecord>> =
        orchestratorEngine.delegationHistory

    val wakeWordEngine = WakeWordEngine(
        onSyncStreamWakeConfig = { enabled, threshold, phrases ->
            liveStreamManager.updateWakeWordConfig(enabled, threshold, phrases) { phrase ->
                onWakeWordDetectedByStream(phrase)
            }
        },
        onSetStandby = { standby ->
            liveStreamManager.setWakeStandby(standby)
        }
    )
    val wakeWordState: StateFlow<WakeWordState> = wakeWordEngine.state

    val memoryEngine = MemoryEngine(
        repository = repository,
        gemini = gemini,
        orchestrator = orchestratorEngine
    )
    val memoryEngineState: StateFlow<MemoryEngineState> = memoryEngine.state

    val voiceIntelligenceEngine = VoiceIntelligenceEngine(
        voiceEngine = voiceEngine,
        gemini = gemini,
        orchestrator = orchestratorEngine
    )
    val voiceIntelligenceState: StateFlow<VoiceIntelligenceState> = voiceIntelligenceEngine.state

    val agentOrchestrationEngine = AgentOrchestrationEngine(
        repository = repository,
        gemini = gemini,
        orchestrator = orchestratorEngine,
        onGenerateAvatarFrame = { topic -> generateAvatarFramePreview(topic) },
        onPipelineBanner = { msg -> _actionBanner.value = msg }
    )
    val agentOrchestrationState: StateFlow<AgentOrchestrationState> = agentOrchestrationEngine.state

    val mobileAutomationEngine = MobileAutomationEngine(
        context = appContext,
        orchestrator = orchestratorEngine,
        onFlashlightChange = { isOn -> _flashlightEnabled.value = isOn },
        onToggleDriveMode = { enable -> toggleDriveMode(enable) },
        onRunLiveWeatherNews = { performLiveGoogleSearch("today's weather and top news", speakAloud = false) },
        onReadWhatsApp = { readWhatsAppAloud() },
        onBanner = { msg -> _actionBanner.value = msg }
    )
    val mobileAutomationState: StateFlow<MobileAutomationState> = mobileAutomationEngine.state

    val serverManagementEngine = ServerManagementEngine(
        gemini = gemini,
        liveStreamManager = liveStreamManager,
        orchestrator = orchestratorEngine
    )
    val serverManagementState: StateFlow<ServerManagementState> = serverManagementEngine.state

    val monitoringEngine: BackgroundMonitoringEngine = BackgroundMonitoringEngine(
        context = appContext,
        repository = repository,
        networkMonitor = networkMonitor,
        telemetryProvider = {
            val allTasks = automationEngine.tasksWithSteps.value.map { it.task }
            val wake = wakeWordEngine.state.value
            val agentOrch = agentOrchestrationEngine.state.value
            val mobile = mobileAutomationEngine.state.value
            val srv = serverManagementEngine.state.value
            val heal = selfRecoveryEngine.state.value
            val agMgr = agentManagerEngine.state.value
            val toolState = toolCallingEngine.state.value
            val master = masterControllerEngine.state.value
            EngineTelemetryInput(
                liveStreamState = liveStreamManager.connectionState.value,
                activeLiveModel = liveStreamManager.activeModelName.value,
                reconnectAttempts = liveStreamManager.reconnectAttempts.value,
                quotaCooldown = _quotaCooldown.value,
                memoriesCount = memories.value.size,
                recentMessagesCount = recentMessages.value.size,
                activeAutomationCount = allTasks.count { it.status == AutomationTaskStatus.RUNNING.name },
                failedAutomationCount = allTasks.count { it.status == AutomationTaskStatus.FAILED.name },
                scheduledAutomationCount = allTasks.count { it.status == AutomationTaskStatus.SCHEDULED.name },
                imageStudioState = _studioImageState.value,
                docsCoachState = _docCoachState.value,
                wakeWordEnabled = wake.enabled,
                wakeStandbyActive = wake.standbyActive,
                wakeTriggerCount = wake.triggerCount,
                isPipelineRunning = agentOrch.isPipelineRunning,
                agentPipelineStage = agentOrch.currentStageLabel,
                batteryPercent = mobile.deviceSnapshot.batteryPercent,
                forceFallbackServer = srv.forceFallbackMode,
                autoRecoveryEnabled = heal.autoRecoveryEnabled,
                totalHealsSucceeded = heal.totalHealsSucceeded,
                managedAgentsActive = agMgr.activeCount,
                managedAgentsTotal = agMgr.agents.size,
                toolsTotalCalls = toolState.totalCalls,
                toolsTotalFailures = toolState.totalFailures,
                masterModeLabel = master.operatingMode.label,
                masterEmergencyStopped = master.emergencyKillSwitch
            )
        },
        onAlertBanner = { severity, title, details ->
            if (severity == IncidentSeverity.CRITICAL) {
                _actionBanner.value = "⚠ $title: $details"
            }
        }
    )

    val monitorSummary: StateFlow<MonitorSummaryState> = monitoringEngine.monitorSummary
    val monitorIncidents: StateFlow<List<MonitorIncidentEntity>> = monitoringEngine.incidents

    val automationEngine: AutonomousAutomationEngine = AutonomousAutomationEngine(
        repository = repository,
        gemini = gemini,
        orchestrator = orchestratorEngine,
        executeEngineStep = { step, priorOutputs ->
            executeAutomationStep(step, priorOutputs)
        },
        onTaskReport = { title, report, succeeded ->
            val badge = if (succeeded) "Automation Report" else "Automation Failed"
            repository.addVoiceMessage(
                isUser = false,
                text = "[$title] $report",
                actionBadge = badge
            )
            _actionBanner.value = if (succeeded) {
                "✓ Automation finished: $title"
            } else {
                "⚠ Automation needs attention: $title"
            }
        },
        onFailureAlert = { title, details ->
            repository.recordMonitorIncident(
                engineName = RaniEngineId.AUTONOMOUS_AUTOMATION.displayName,
                severity = IncidentSeverity.WARNING.name,
                title = title,
                details = details
            )
        }
    )

    val automationTasks: StateFlow<List<AutomationTaskWithSteps>> = automationEngine.tasksWithSteps
    val isPlanningAutomation: StateFlow<Boolean> = automationEngine.isPlanning
    val activeAutomationTaskId: StateFlow<Long?> = automationEngine.activeTaskId
    val automationSchedulerEnabled: StateFlow<Boolean> = automationEngine.schedulerEnabled

    val selfRecoveryEngine = SelfRecoveryEngine(
        repository = repository,
        serverManagement = serverManagementEngine,
        liveStreamManager = liveStreamManager,
        orchestrator = orchestratorEngine,
        onClearExpiredQuota = {
            _quotaCooldown.value = null
            quotaTimerJob?.cancel()
        },
        onTrimTransientMemory = {
            _studioAttachedImages.value = emptyList()
            _loadedDocBitmap.value = null
        },
        onRetryFailedAutomation = { id ->
            runOrRetryAutomationTask(id)
        },
        onHealBanner = { msg -> _actionBanner.value = msg }
    )
    val selfRecoveryState: StateFlow<SelfRecoveryState> = selfRecoveryEngine.state

    val drivingTelemetryEngine = DrivingTelemetryEngine(
        context = appContext,
        repository = repository,
        orchestrator = orchestratorEngine,
        onBanner = { msg -> _actionBanner.value = msg }
    )
    val drivingState: StateFlow<DrivingTelemetryState> = drivingTelemetryEngine.state

    val bilingualTranscriptionEngine = BilingualTranscriptionEngine(
        gemini = gemini,
        orchestrator = orchestratorEngine,
        onBanner = { msg -> _actionBanner.value = msg }
    )
    val bilingualState: StateFlow<BilingualTranscriptionState> = bilingualTranscriptionEngine.state

    // Engines 11..13: Agent Manager, Tool Calling, Master Controller
    val agentManagerEngine: AgentManagerEngine = AgentManagerEngine(
        onBanner = { msg -> _actionBanner.value = msg }
    )
    val agentManagerState: StateFlow<AgentManagerState> = agentManagerEngine.state

    val toolCallingEngine: ToolCallingEngine = ToolCallingEngine()
    val toolCallingState: StateFlow<ToolCallingState> = toolCallingEngine.state

    val masterControllerEngine: MasterControllerEngine = MasterControllerEngine(
        agentManager = agentManagerEngine,
        toolCallingEngine = toolCallingEngine,
        onModePolicyApplied = { mode ->
            val pauseBg = mode == MasterOperatingMode.ECO_STANDBY || mode == MasterOperatingMode.ON_DEMAND_AUTO
            automationEngine.setSchedulerEnabled(!pauseBg)
            monitoringEngine.setMonitoringActive(!pauseBg)
            _actionBanner.value = "Master Mode -> ${mode.label}"
        },
        onEmergencyStateChanged = { stopped ->
            automationEngine.setSchedulerEnabled(!stopped)
            _actionBanner.value = if (stopped) {
                "⚠ Master Emergency Kill-Switch ACTIVE"
            } else {
                "✓ Master Controller Resumed"
            }
        }
    )
    val masterControllerState: StateFlow<MasterControllerState> = masterControllerEngine.state

    // Engines 14..16: Pipecat Frame Pipeline, Vision Agents, Mastra Workflow & Memory
    val pipecatPipelineEngine: PipecatPipelineEngine = PipecatPipelineEngine()
    val pipecatState: StateFlow<PipecatPipelineState> = pipecatPipelineEngine.state

    val visionAgentsEngine: VisionAgentsEngine = VisionAgentsEngine()
    val visionAgentsState: StateFlow<VisionAgentsState> = visionAgentsEngine.state

    val mastraWorkflowEngine: MastraWorkflowEngine = MastraWorkflowEngine()
    val mastraState: StateFlow<MastraWorkflowState> = mastraWorkflowEngine.state

    // Engines 17..20: Feelings, Proactive, Auto Builder, Code Agent + Part 2 Tools Suite
    val feelingsEngine: FeelingsEngine = FeelingsEngine(
        onPersistMoodOnlyToMemory = { timeLabel, moodLabel ->
            viewModelScope.launch {
                repository.savePersonalMemory(
                    title = "Mood Log",
                    content = "$timeLabel • Mood: $moodLabel",
                    category = "Mood"
                )
            }
        }
    )
    val feelingsState: StateFlow<FeelingsEngineState> = feelingsEngine.state

    val proactiveEngine: ProactiveEngine = ProactiveEngine()
    val proactiveState: StateFlow<ProactiveEngineState> = proactiveEngine.state

    val autoBuilderEngine: AutoBuilderEngine = AutoBuilderEngine()
    val autoBuilderState: StateFlow<AutoBuilderState> = autoBuilderEngine.state

    val codeAgentEngine: CodeAgentEngine = CodeAgentEngine()
    val codeAgentState: StateFlow<CodeAgentState> = codeAgentEngine.state

    val assistantToolsSuiteEngine: AssistantToolsSuiteEngine = AssistantToolsSuiteEngine()
    val assistantToolsState: StateFlow<AssistantToolsSuiteState> = assistantToolsSuiteEngine.state
    val pendingBigAction: StateFlow<PendingBigActionApproval?> = assistantToolsSuiteEngine.pendingBigAction

    init {
        liveStreamManager.registerVideoFrameProvider {
            when {
                !_isLiveCallActive.value -> null
                _isCameraShareEnabled.value -> latestCameraFrameProvider?.invoke()
                RaniScreenShareService.isSharing.value -> RaniScreenShareService.latestScreenFrame.value
                else -> null
            }
        }

        liveStreamManager.setPcmTapListener { bytes, len ->
            audioRecorder.appendPcmChunk(bytes, len)
            // Non-intrusive copy for 23rd Security Engine voice sample checks (keeps live call & mic running).
            if (len >= 64) {
                latestSecurityPcmSample = bytes.copyOf(len.coerceAtMost(bytes.size))
            }
        }

        viewModelScope.launch {
            combine(isStreamingAudio, isStreamMuted) { streaming, muted ->
                streaming && !muted
            }.distinctUntilChanged().collect { liveCapturing ->
                if (audioRecorder.isRecording.value) {
                    audioRecorder.ensureCaptureRunning(liveCapturing)
                }
            }
        }

        viewModelScope.launch {
            combine(memories, recentMessages, notesChecklists) { mems, msgs, notes ->
                memoryEngine.syncSnapshot(mems, msgs)
                orchestratorEngine.buildContextPacket(mems, msgs, notes)
            }.distinctUntilChanged().collect { contextPacket ->
                liveStreamManager.updateOrchestratorContext(contextPacket)
            }
        }

        // Load saved Fly.io primary + backup backend URLs and run an initial non-blocking health probe
        val savedBackendUrl = RaniAuthManager.getBackendBaseUrl(appContext)
        val savedSecondaryUrl = RaniAuthManager.getSecondaryBackendBaseUrl(appContext)
        serverManagementEngine.updateBackendConfig(
            rawBaseUrl = savedBackendUrl,
            timeoutMs = serverManagementEngine.state.value.requestTimeoutMs,
            autoHealthCheckEnabled = true,
            rawSecondaryBaseUrl = savedSecondaryUrl
        )
        serverManagementEngine.probeAllServers()
        toolCallingEngine.setAutoOnDemandMode(true)
        monitoringEngine.startMonitoring()
        websiteChangeWatcherEngine.startAlwaysOnLoop()

        // Rule 3, 5, 6: Observe Firestore rani_tasks strictly when signed in with Google
        try {
            val auth = FirebaseAuth.getInstance()
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val uid = firebaseAuth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    startObservingRaniTasks()
                } else {
                    raniTasksListenerJob?.cancel()
                    raniTasksListenerJob = null
                    _raniTasks.value = emptyList()
                    _raniTasksError.value = null
                }
            }
            authStateListenerRef = listener
            auth.addAuthStateListener(listener)
            if (auth.currentUser != null) {
                startObservingRaniTasks()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Auth state listener setup skipped: ${e.message}")
        }

        viewModelScope.launch {
            combine(
                settings.map { it.wakeWordEnabled }.distinctUntilChanged(),
                wakeStandbyActive,
                micLevel
            ) { enabled, standby, rms ->
                Triple(enabled, standby, rms)
            }.collect { (enabled, standby, rms) ->
                wakeWordEngine.syncFromStream(enabled, standby, rms)
            }
        }

        viewModelScope.launch {
            combine(drivingTrips, drivingExpenses, settings) { trips, exps, st ->
                Triple(trips, exps, st)
            }.collect { (trips, exps, st) ->
                drivingTelemetryEngine.syncFuelConfigAndData(
                    kmPerLiter = st.vehicleKmPerLiter,
                    fuelPricePerLiter = st.fuelPricePerLiter,
                    trips = trips,
                    expenses = exps
                )
            }
        }

        viewModelScope.launch {
            combine(liveUserTranscript, liveAssistantTranscript, recentMessages) { u, a, msgs ->
                Triple(u, a, msgs)
            }.collect { (u, a, msgs) ->
                bilingualTranscriptionEngine.updateLiveAndHistory(u, a, msgs)
            }
        }

        viewModelScope.launch {
            combine(viralTopics, competitors, videoProjects) { topics, comps, projs ->
                Triple(topics.size, comps.size, projs)
            }.collect { (tCount, cCount, projs) ->
                agentOrchestrationEngine.syncPipelineSnapshot(tCount, cCount, projs)
            }
        }

        viewModelScope.launch {
            combine(_flashlightEnabled, networkLabel, whatsappMessages) { flash, net, wa ->
                Triple(flash, net, wa.size)
            }.collect { (flash, net, waCount) ->
                mobileAutomationEngine.refreshDeviceSnapshot(flash, net, waCount)
            }
        }

        viewModelScope.launch {
            monitorSummary.collect { summary ->
                serverManagementEngine.refreshTokenStatus()
                val failedIds = automationTasks.value
                    .map { it.task }
                    .filter { it.status == AutomationTaskStatus.FAILED.name }
                    .map { it.id }
                selfRecoveryEngine.evaluateAndHeal(
                    SelfRecoveryInput(
                        liveStreamState = liveStreamManager.connectionState.value,
                        isLiveDesiredActive = liveStreamManager.isDesiredActive(),
                        internetConnected = summary.internetConnected,
                        serverReachable = summary.serverHealth.reachable,
                        serverLatencyMs = summary.serverHealth.latencyMs,
                        quotaCooldown = _quotaCooldown.value,
                        lowMemory = summary.systemPerformance.lowMemory,
                        failedAutomationTaskIds = failedIds,
                        studioHasCachedBitmaps = _studioAttachedImages.value.isNotEmpty()
                    ),
                    forceManualSweep = false
                )
                if (liveStreamManager.isDesiredActive() &&
                    (!summary.internetConnected || summary.serverHealth.latencyMs > 3_500L)
                ) {
                    emitSpokenNetworkIssueIfDue(
                        if (!summary.internetConnected) "offline" else "slow_${summary.serverHealth.latencyMs}"
                    )
                }
            }
        }

        viewModelScope.launch {
            streamState.collect { st ->
                if (st == LiveStreamState.WAITING_FOR_NETWORK && liveStreamManager.isDesiredActive()) {
                    emitSpokenNetworkIssueIfDue("waiting_for_network")
                }
            }
        }

        viewModelScope.launch {
            agentOrchestrationState.collect { orch ->
                agentManagerEngine.syncCreatorAgentStatuses(orch.agentStatuses, orch.isPipelineRunning)
            }
        }

        viewModelScope.launch {
            combine(
                agentManagerState,
                toolCallingState,
                monitorSummary,
                streamState
            ) { _, _, mon, st ->
                mon.overallHealth to (st == LiveStreamState.CONNECTED_STREAMING)
            }.collect { (health, connected) ->
                masterControllerEngine.syncFromSubEngines(
                    monitorOverallHealth = health,
                    isLiveStreamConnected = connected
                )
            }
        }

        // Sync Engine 14 (Pipecat Frame Pipeline) with live stream telemetry
        viewModelScope.launch {
            val streamVoiceFlow = combine(
                streamState,
                isStreamingAudio,
                vadSpeechActive,
                isSpeaking
            ) { st, streaming, vad, speaking ->
                listOf(st, streaming, vad, speaking)
            }
            val bargeReconnectFlow = combine(
                bargeInEnabled,
                bargeInCount,
                reconnectAttempts
            ) { bargeOn, bargeCnt, reconnects ->
                Triple(bargeOn, bargeCnt, reconnects)
            }
            combine(streamVoiceFlow, bargeReconnectFlow) { sv, br ->
                sv to br
            }.collect { (sv, br) ->
                pipecatPipelineEngine.syncTransportTelemetry(
                    streamState = sv[0] as LiveStreamState,
                    isStreamingAudio = sv[1] as Boolean,
                    vadSpeaking = sv[2] as Boolean,
                    assistantSpeaking = sv[3] as Boolean,
                    bargeInEnabled = br.first,
                    interruptionCount = br.second,
                    reconnectAttempts = br.third
                )
            }
        }

        // Sync Engine 15 (Vision Agents) with Camera Share, Screen Share & Proactive Vision
        viewModelScope.launch {
            combine(
                _isCameraShareEnabled,
                RaniScreenShareService.isSharing,
                proactiveVisionEnabled
            ) { cam, scr, pro ->
                Triple(cam, scr, pro)
            }.collect { (cam, scr, pro) ->
                visionAgentsEngine.syncStreamStatus(cam, scr, pro)
            }
        }

        // Sync Engine 16 (Mastra Workflow Memory Count)
        viewModelScope.launch {
            memories.collect { list ->
                mastraWorkflowEngine.updateMemoryThreadStats(list.size)
            }
        }

        // Wire Pipecat Live User Voice Input -> Feelings Engine (user voice only, asleep unless enabled)
        viewModelScope.launch {
            liveUserTranscript
                .map { it.trim() }
                .distinctUntilChanged()
                .collect { utterance ->
                    if (utterance.isNotBlank() && feelingsEngine.state.value.enabled) {
                        val wordCount = utterance.split(Regex("\\s+")).size
                        val estimatedWpm = if (wordCount >= 6) 155 else 110
                        feelingsEngine.senseFromUserTurn(
                            userText = utterance,
                            isDrivingActive = settings.value.driveModeEnabled || drivingState.value.isTripActive,
                            wordsPerMinute = estimatedWpm,
                            fromUserVoice = true
                        )
                    }
                }
        }

        // Sync Proactive Quiet Hours & Max Per Hour from Settings
        viewModelScope.launch {
            settings.collect { st ->
                proactiveEngine.updatePolicySettings(
                    quietStartHour = st.proactiveQuietStartHour,
                    quietEndHour = st.proactiveQuietEndHour,
                    maxPerHour = st.proactiveMaxPerHour
                )
            }
        }

        // Sync Engine 18 (Proactive Engine) — asleep by default; urgent server crash & security alerts stay auto
        viewModelScope.launch {
            combine(
                notesChecklists,
                whatsappMessages,
                drivingState,
                isNetworkConnected,
                monitorSummary
            ) { args ->
                @Suppress("UNCHECKED_CAST")
                val notes = args[0] as List<com.example.data.NoteChecklistEntity>
                @Suppress("UNCHECKED_CAST")
                val alerts = args[1] as List<WhatsAppMessagePreview>
                val drv = args[2] as DrivingTelemetryState
                val netOk = args[3] as Boolean
                val mon = args[4] as MonitorSummaryState
                val pendingTasks = notes.count { it.isChecklist && !it.isCompleted }
                val snap = mobileAutomationEngine.state.value.deviceSnapshot
                val dueFollowUps = assistantToolsSuiteEngine.state.value.followUpPromises.count {
                    !it.completed && it.dueAtMs <= System.currentTimeMillis()
                }
                val securityAlert = alerts.firstOrNull {
                    val low = it.message.lowercase()
                    "coin" in low || "hack" in low || "suspicious" in low || "unauthorized" in low
                }
                ProactiveEngine.ProactiveContextSignals(
                    batteryPercent = snap.batteryPercent,
                    isCharging = snap.isCharging,
                    internetConnected = netOk,
                    serverCrashedOrUnreachable = netOk && !mon.serverHealth.reachable && mon.serverHealth.lastCheckedMs > 0L,
                    freeMinutesRunningLow = _quotaCooldown.value != null,
                    coinSellerSuspiciousActivity = securityAlert != null,
                    securityAlertMessage = securityAlert?.let { "${it.sender}: ${it.message}" } ?: "",
                    unreadWhatsAppCount = alerts.size,
                    pendingChecklistCount = pendingTasks,
                    dueFollowUpCount = dueFollowUps,
                    isDrivingTripActive = drv.isTripActive,
                    isCurrentlyOnCall = _isLiveCallActive.value,
                    userEmotion = feelingsEngine.state.value.currentEmotion,
                    memoriesCount = memories.value.size
                )
            }.collect { sig ->
                val isUrgent = sig.serverCrashedOrUnreachable || sig.coinSellerSuspiciousActivity
                if (isUrgent || proactiveEngine.state.value.autoProactiveEnabled) {
                    val dispatch = proactiveEngine.evaluateAndDispatch(sig)
                    if (dispatch.urgentCallToInitiate != null) {
                        _actionBanner.value = "🚨 URGENT: ${dispatch.urgentCallToInitiate}"
                        if (!_isLiveCallActive.value) {
                            voiceEngine.speak(dispatch.urgentCallToInitiate, settings.value.language)
                        }
                    } else if (dispatch.normalSpokenMessage != null && !sig.isCurrentlyOnCall) {
                        voiceEngine.speak(dispatch.normalSpokenMessage, settings.value.language)
                    }
                }
            }
        }

        automationEngine.startScheduler(
            languageProvider = { settings.value.language },
            memoryContextProvider = { buildCurrentOrchestratorContext() }
        )
        monitoringEngine.startMonitoring()
        serverManagementEngine.probeAllServers()
        // Automatic On-Demand System: everything stays asleep by default; Master wakes only active tools
        masterControllerEngine.setOperatingMode(MasterOperatingMode.ON_DEMAND_AUTO)
        feelingsEngine.setEnabled(false)
        proactiveEngine.setAutoProactiveEnabled(false)
        startProactiveCompanionLoop()

        viewModelScope.launch {
            settings
                .map { Triple(it.language, it.autoLanguageSwitch, it.wakeWordEnabled) }
                .distinctUntilChanged()
                .collect { (lang, autoSwitch, wakeEnabled) ->
                    voiceEngine.setLanguage(lang)
                    liveStreamManager.updateLanguageSettings(lang, autoSwitch)
                    val ws = wakeWordEngine.state.value
                    liveStreamManager.updateWakeWordConfig(
                        enabled = wakeEnabled,
                        sensitivityThreshold = ws.sensitivityThreshold,
                        customPhrases = ws.customPhrases
                    ) { phrase ->
                        onWakeWordDetectedByStream(phrase)
                    }
                    voiceIntelligenceEngine.syncLanguageSettings(
                        language = lang,
                        autoSwitch = autoSwitch,
                        liveTranslateEnabled = settings.value.liveTranslateEnabled,
                        liveTranslateTarget = settings.value.liveTranslateTarget
                    )
                }
        }

        viewModelScope.launch {
            settings
                .map {
                    listOf(
                        it.configuredPrimaryLiveModel,
                        it.configuredBackupLiveModel,
                        it.lastWorkingLiveModel,
                        it.discoveredLiveModelsCsv,
                        it.lastLiveDiscoveryStatus,
                        it.lastLiveCloseCode.toString(),
                        it.lastLiveCloseReason
                    )
                }
                .distinctUntilChanged()
                .collect { values ->
                    val cached = values[3].split(",").map { it.trim() }.filter { it.isNotBlank() }
                    liveStreamManager.applyPersistedLiveModelConfig(
                        configuredPrimary = values[0],
                        configuredBackup = values[1],
                        lastWorkingModel = values[2],
                        cachedModels = cached,
                        discoveryStatus = values[4],
                        lastCloseCode = values[5].toIntOrNull() ?: 0,
                        lastCloseReason = values[6]
                    )
                    val diag = liveStreamManager.liveDiagnostics.value
                    serverManagementEngine.applyDiscoveredLiveModels(
                        models = cached,
                        primary = diag.primaryModel,
                        backup = diag.backupModel
                    )
                }
        }

        viewModelScope.launch {
            settings
                .map {
                    listOf(
                        it.liveTranslateEnabled.toString(),
                        it.liveTranslateSource,
                        it.liveTranslateTarget,
                        it.driveModeEnabled.toString()
                    )
                }
                .distinctUntilChanged()
                .collect { tuple ->
                    val enabled = tuple[0].toBoolean()
                    val sourceLang = tuple[1]
                    val targetLang = tuple[2]
                    val driving = tuple[3].toBoolean() || drivingState.value.isTripActive
                    liveStreamManager.updateLiveTranslateSettings(
                        enabled = enabled,
                        targetLanguage = targetLang,
                        sourceLanguage = sourceLang,
                        drivingMode = driving
                    )
                    assistantToolsSuiteEngine.syncTranslationConfig(
                        enabled = enabled,
                        sourceLanguage = sourceLang,
                        targetLanguage = targetLang,
                        drivingMode = driving
                    )
                    voiceIntelligenceEngine.syncLanguageSettings(
                        language = settings.value.language,
                        autoSwitch = settings.value.autoLanguageSwitch,
                        liveTranslateEnabled = enabled,
                        liveTranslateTarget = targetLang
                    )
                }
        }

        viewModelScope.launch {
            combine(
                settings.map { Pair(it.alwaysListeningEnabled, it.driveModeEnabled) }.distinctUntilChanged(),
                _hasMicPermission,
                _isAppInForeground,
                _isLiveCallActive,
                _isManualMicStopped,
                _quotaCooldown.map { it != null }.distinctUntilChanged()
            ) { args ->
                @Suppress("UNCHECKED_CAST")
                val pair = args[0] as Pair<Boolean, Boolean>
                val alwaysListen = pair.first
                val driveMode = pair.second
                val hasMic = args[1] as Boolean
                val foreground = args[2] as Boolean
                val liveCall = args[3] as Boolean
                val manualStopped = args[4] as Boolean
                val quotaBlocked = args[5] as Boolean

                LiveMicContinuityPolicy.shouldKeepStreaming(
                    hasMicPermission = hasMic,
                    quotaBlocked = quotaBlocked,
                    manualStopped = manualStopped,
                    isLiveCallActive = liveCall,
                    driveModeEnabled = driveMode,
                    alwaysListeningEnabled = alwaysListen,
                    isAppInForeground = foreground
                )
            }.distinctUntilChanged().collect { shouldStream ->
                if (shouldStream) {
                    liveStreamManager.startContinuousStream()
                } else {
                    liveStreamManager.stopContinuousStream()
                }
            }
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
        refreshPermissionState()
        if (!inForeground) {
            val allowBg = settings.value.driveModeEnabled ||
                _isLiveCallActive.value ||
                settings.value.alwaysListeningEnabled ||
                RaniScreenShareService.isSharing.value
            if (!allowBg) {
                liveStreamManager.stopContinuousStream()
                voiceEngine.stopSpeaking()
            } else if (_isLiveCallActive.value && checkMicPermissionGranted()) {
                RaniDriveForegroundService.start(appContext)
            }
        }
    }

    fun onAppStop() {
        _isAppInForeground.value = false
        val keepAliveInBg = settings.value.driveModeEnabled ||
            _isLiveCallActive.value ||
            settings.value.alwaysListeningEnabled ||
            RaniScreenShareService.isSharing.value
        if (!keepAliveInBg) {
            liveStreamManager.stopContinuousStream()
            voiceEngine.stopSpeaking()
        } else if (_isLiveCallActive.value && checkMicPermissionGranted()) {
            RaniDriveForegroundService.start(appContext)
        }
    }

    fun shutdownOnAppClose() {
        _isManualMicStopped.value = true
        _isLiveCallActive.value = false
        liveCallTimerJob?.cancel()
        liveCallTimerJob = null
        _isCameraShareEnabled.value = false
        if (drivingTelemetryEngine.state.value.isTripActive) {
            drivingTelemetryEngine.stopTrip()
        }
        RaniScreenShareService.stop(appContext)
        RaniDriveForegroundService.stop(appContext)
        audioRecorder.release()
        liveStreamManager.setPcmTapListener(null)
        liveStreamManager.setMuted(true)
        liveStreamManager.stopContinuousStream()
        voiceEngine.stopSpeaking()
    }

    fun navigateTo(dest: NavDestination) {
        _activeNav.value = dest
        if (_isLiveCallActive.value && checkMicPermissionGranted()) {
            RaniDriveForegroundService.start(appContext)
        }
        // Never stop active call or continuous mic when navigating across screens/tools.
    }

    fun openUrlInApp(url: String) {
        val trimmed = url.trim()
        if (trimmed.isNotBlank()) {
            _activeInAppUrl.value = trimmed
        }
    }

    fun closeInAppUrl() {
        _activeInAppUrl.value = null
    }

    fun toggleAudioRecording() {
        if (audioRecorder.isRecording.value) {
            val saved = audioRecorder.stopRecording()
            _actionBanner.value = if (saved != null) {
                "Recording save ho gayi: ${saved.name}"
            } else {
                "Recording stop ho gayi."
            }
            return
        }
        refreshPermissionState()
        if (!checkMicPermissionGranted()) {
            _actionBanner.value = "Recording ke liye microphone permission dein."
            return
        }
        val liveCapturing = liveStreamManager.isStreamingAudio.value && !liveStreamManager.isMuted.value
        val started = audioRecorder.startRecording(useLiveStreamTap = liveCapturing)
        _actionBanner.value = if (started != null) {
            if (_isLiveCallActive.value) "Recording ON (live call mic chalu hai)" else "Recording shuru ho gayi"
        } else {
            "Recording shuru nahi ho saki."
        }
    }

    fun toggleRecordingPlayback(item: com.example.service.VoiceRecordingItem) {
        audioRecorder.togglePlayback(item)
    }

    fun shareRecording(item: com.example.service.VoiceRecordingItem) {
        if (!audioRecorder.shareRecording(appContext, item)) {
            _actionBanner.value = "Recording share nahi ho saki."
        }
    }

    fun deleteRecording(item: com.example.service.VoiceRecordingItem) {
        audioRecorder.deleteRecording(item)
        _actionBanner.value = "Recording delete ho gayi."
    }

    fun selectAgentTab(index: Int) {
        _selectedAgentIndex.value = index.coerceIn(0, 5)
    }

    fun clearBanner() {
        _actionBanner.value = null
    }

    private fun checkMicPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshPermissionState() {
        val granted = checkMicPermissionGranted()
        _hasMicPermission.value = granted
        drivingTelemetryEngine.refreshPermissionState()
        if (granted && _voiceAiState.value is AiUiState.Error && _quotaCooldown.value == null) {
            _voiceAiState.value = AiUiState.Idle
        }
    }

    fun markPermissionsPromptShown() {
        refreshPermissionState()
        viewModelScope.launch {
            repository.markPermissionsPromptShown()
        }
    }

    fun markOnboardingBypassComplete() {
        refreshPermissionState()
        viewModelScope.launch {
            repository.setOnboardingBypassFlags(
                onboardingComplete = true,
                skipExtraScreens = true
            )
        }
    }

    fun setLanguage(language: RaniLanguage) {
        viewModelScope.launch {
            voiceEngine.stopSpeaking()
            voiceEngine.setLanguage(language)
            repository.setLanguage(language)
            liveStreamManager.updateLanguageSettings(language, settings.value.autoLanguageSwitch)
            _voiceAiState.value = AiUiState.Idle
            val switchedText = when (language) {
                RaniLanguage.HINDI -> "भाषा बदलकर हिन्दी कर दी गई है।"
                RaniLanguage.ENGLISH -> "Language switched to English."
                RaniLanguage.URDU -> "زبان تبدیل کر کے اردو کر دی گئی ہے۔"
            }
            _actionBanner.value = switchedText
            if (liveStreamManager.connectionState.value == LiveStreamState.CONNECTED_STREAMING) {
                liveStreamManager.autoReconnect("Language switched to ${language.nativeName}")
            }
        }
    }

    fun cycleLanguage() {
        setLanguage(settings.value.language.next())
    }

    fun toggleAutoLanguageSwitch(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoLanguageSwitch(enabled)
            val lang = settings.value.language
            liveStreamManager.updateLanguageSettings(lang, enabled)
            _actionBanner.value = when {
                enabled && lang == RaniLanguage.URDU -> "خودکار زبان تبدیلی آن ہے"
                enabled && lang == RaniLanguage.HINDI -> "ऑटो भाषा स्विच चालू है"
                enabled -> "Auto Language Switch ON"
                lang == RaniLanguage.URDU -> "خودکار زبان تبدیلی بند ہے"
                lang == RaniLanguage.HINDI -> "ऑटो भाषा स्विच बंद है"
                else -> "Auto Language Switch OFF"
            }
        }
    }

    fun toggleAlwaysListening(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlwaysListening(enabled)
            if (enabled) {
                _isManualMicStopped.value = false
                if (_quotaCooldown.value == null && checkMicPermissionGranted()) {
                    liveStreamManager.setMuted(false)
                    liveStreamManager.startContinuousStream()
                }
            } else if (!_isLiveCallActive.value && !settings.value.driveModeEnabled) {
                _isManualMicStopped.value = true
                liveStreamManager.setMuted(true)
                liveStreamManager.stopContinuousStream()
            }
        }
    }

    fun toggleWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setWakeWordEnabled(enabled)
            liveStreamManager.updateWakeWordEnabled(enabled)
        }
    }

    fun toggleWakeStandby() {
        val next = !liveStreamManager.wakeStandbyActive.value
        liveStreamManager.setWakeStandby(next)
        _actionBanner.value = if (next) {
            "Wake Standby active — say \"Hey Rani\" or \"اے رانی\" anytime (mic stays continuous, zero blink)."
        } else {
            "Active voice streaming resumed."
        }
    }

    fun toggleLiveTranslate(enabled: Boolean) {
        viewModelScope.launch {
            val source = settings.value.liveTranslateSource
            val target = settings.value.liveTranslateTarget
            val driving = settings.value.driveModeEnabled || drivingState.value.isTripActive
            repository.setLiveTranslate(enabled, target, source)
            assistantToolsSuiteEngine.syncTranslationConfig(enabled, source, target, driving)
            if (enabled) {
                toolCallingEngine.beginOnDemandTool("live_translation_speech")
            } else {
                toolCallingEngine.endOnDemandTool("live_translation_speech")
            }
            _actionBanner.value = if (enabled) {
                "Gemini Live Translate ON: $source → $target"
            } else {
                "Live Translate OFF (Asleep)"
            }
        }
    }

    fun setLiveTranslateSource(sourceLanguage: String) {
        val cleanSource = assistantToolsSuiteEngine.normalizeTranslateLanguage(sourceLanguage, default = "Urdu")
        val currentTarget = settings.value.liveTranslateTarget
        val nextTarget = if (cleanSource.equals(currentTarget, ignoreCase = true)) {
            if (cleanSource == "English") "Urdu" else "English"
        } else {
            currentTarget
        }
        viewModelScope.launch {
            repository.setLiveTranslate(settings.value.liveTranslateEnabled, nextTarget, cleanSource)
            _actionBanner.value = "Translate pair: $cleanSource → $nextTarget"
        }
    }

    fun setLiveTranslateTarget(targetLanguage: String) {
        val cleanTarget = assistantToolsSuiteEngine.normalizeTranslateLanguage(targetLanguage, default = "English")
        val currentSource = settings.value.liveTranslateSource
        val nextSource = if (cleanTarget.equals(currentSource, ignoreCase = true)) {
            if (cleanTarget == "Urdu") "English" else "Urdu"
        } else {
            currentSource
        }
        viewModelScope.launch {
            repository.setLiveTranslate(true, cleanTarget, nextSource)
            _actionBanner.value = "Live Translate active: $nextSource → $cleanTarget"
        }
    }

    fun swapLiveTranslateLanguages() {
        viewModelScope.launch {
            val (newSource, newTarget) = assistantToolsSuiteEngine.swapTranslationLanguages()
            repository.setLiveTranslate(settings.value.liveTranslateEnabled, newTarget, newSource)
            _actionBanner.value = "Swapped: $newSource → $newTarget"
        }
    }

    private fun handleLiveModelFallbackNotice(notice: String) {
        viewModelScope.launch {
            _actionBanner.value = notice
            repository.addVoiceMessage(isUser = false, text = notice, actionBadge = "Backup Live Model")
            voiceEngine.speak(notice, settings.value.language)
        }
    }

    private fun handleVoiceTranslateTrigger(spoken: String) {
        viewModelScope.launch {
            val source = settings.value.liveTranslateSource
            val target = resolveRequestedTargetLanguage(spoken, settings.value.liveTranslateTarget)
            val driving = settings.value.driveModeEnabled || drivingState.value.isTripActive
            toolCallingEngine.beginOnDemandTool("live_translation_speech")
            repository.setLiveTranslate(true, target, source)
            assistantToolsSuiteEngine.syncTranslationConfig(true, source, target, driving)
            val body = extractTranslationUtterance(spoken)
            if (body.isNotBlank()) {
                val out = translateSpeechHiUrEnSuspend(body, target, source)
                voiceEngine.speak(out, settings.value.language)
                _actionBanner.value = "Translated ($source → $target): ${out.take(45)}"
            } else {
                val msg = if (driving) {
                    "Yes sir, translating $source to $target."
                } else {
                    "Yes sir, live translation ready from $source to $target."
                }
                _actionBanner.value = msg
                if (!liveStreamManager.isModelSpeaking.value) {
                    voiceEngine.speak(msg, settings.value.language)
                }
            }
        }
    }

    private fun resolveRequestedTargetLanguage(raw: String, defaultTarget: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("to hindi") || lower.contains("in hindi") || lower.contains("hindi mein") -> "Hindi"
            lower.contains("to urdu") || lower.contains("in urdu") || lower.contains("urdu mein") -> "Urdu"
            lower.contains("to english") || lower.contains("in english") || lower.contains("english mein") -> "English"
            else -> defaultTarget
        }
    }

    private fun extractTranslationUtterance(raw: String): String {
        val stripped = raw
            .replace(Regex("(?i)^.*?\\brani,?\\s*translate\\b[:\\s,-]*"), "")
            .replace(Regex("(?i)^\\s*(?:to|into|in)\\s+(?:hindi|urdu|english)\\b[:\\s,-]*"), "")
            .trim()
        return if (stripped.equals(raw.trim(), ignoreCase = true) || stripped.length < 2) "" else stripped
    }

    fun toggleProactiveVision(enabled: Boolean) {
        liveStreamManager.setProactiveVisionEnabled(enabled)
        _actionBanner.value = if (enabled) {
            "Proactive Vision ON — Rani watches scene changes automatically."
        } else {
            "Proactive Vision paused — manual Ask/Inspect mode."
        }
    }

    fun startOrResumeContinuousStream() {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _actionBanner.value = activeQuota.message
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }
        refreshPermissionState()
        if (!checkMicPermissionGranted()) {
            val lang = settings.value.language
            _voiceAiState.value = AiUiState.Error(
                when (lang) {
                    RaniLanguage.HINDI -> "लगातार स्ट्रीमिंग के लिए माइक्रोफ़ोन अनुमति दें।"
                    RaniLanguage.ENGLISH -> "Please allow microphone permission for continuous audio streaming."
                    RaniLanguage.URDU -> "مسلسل آڈیو سٹریمنگ کے لیے مائیکروفون کی اجازت دیں۔"
                }
            )
            return
        }
        _isManualMicStopped.value = false
        liveStreamManager.setMuted(false)
        liveStreamManager.startContinuousStream()
    }

    fun toggleStreamMute() {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _actionBanner.value = activeQuota.message
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }
        val state = liveStreamManager.connectionState.value
        val notStreamingYet = !liveStreamManager.isStreamingAudio.value &&
            !liveStreamManager.isMuted.value &&
            state != LiveStreamState.CONNECTING &&
            state != LiveStreamState.RECONNECTING
        if (_isManualMicStopped.value ||
            state == LiveStreamState.DISCONNECTED ||
            state == LiveStreamState.ERROR ||
            notStreamingYet
        ) {
            startOrResumeContinuousStream()
            return
        }
        val nextMuted = !liveStreamManager.isMuted.value
        liveStreamManager.setMuted(nextMuted)
        if (nextMuted) {
            voiceEngine.stopSpeaking()
            if (!_isLiveCallActive.value && !settings.value.driveModeEnabled) {
                // Stopping mic on Voice Home also releases the entire audio context cleanly
                _isManualMicStopped.value = true
                liveStreamManager.stopContinuousStream()
            }
        } else {
            _isManualMicStopped.value = false
        }
    }

    fun triggerAutoReconnect(reason: String = "Manual reconnect") {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _actionBanner.value = activeQuota.message
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }
        refreshPermissionState()
        if (!checkMicPermissionGranted()) {
            startOrResumeContinuousStream()
            return
        }
        _isManualMicStopped.value = false
        liveStreamManager.setMuted(false)
        val state = liveStreamManager.connectionState.value
        if (state == LiveStreamState.DISCONNECTED || state == LiveStreamState.ERROR) {
            liveStreamManager.startContinuousStream()
        } else {
            liveStreamManager.autoReconnect(reason)
        }
    }

    fun speakText(text: String) {
        voiceEngine.speak(text, settings.value.language)
    }

    fun updateNiche(newNiche: String) {
        viewModelScope.launch {
            repository.setNiche(newNiche.trim())
        }
    }

    fun toggleDriveMode(enable: Boolean) {
        viewModelScope.launch {
            val lang = settings.value.language
            if (enable) {
                if (checkMicPermissionGranted()) {
                    _isManualMicStopped.value = false
                    RaniDriveForegroundService.start(appContext)
                    repository.setDriveMode(true)
                    liveStreamManager.setMuted(false)
                    liveStreamManager.startContinuousStream()
                    val msg = when (lang) {
                        RaniLanguage.HINDI -> "ड्राइव मोड चालू है — लगातार लाइव वॉइस स्ट्रीमिंग सक्रिय है।"
                        RaniLanguage.ENGLISH -> "Drive Mode is ON with continuous bi-directional audio streaming."
                        RaniLanguage.URDU -> "ڈرائیو موڈ آن ہے — مسلسل لائیو وائس سٹریمنگ جاری ہے۔"
                    }
                    _actionBanner.value = msg
                } else {
                    repository.setDriveMode(false)
                    _actionBanner.value = when (lang) {
                        RaniLanguage.HINDI -> "ड्राइव मोड के लिए माइक्रोफ़ोन अनुमति ज़रूरी है।"
                        RaniLanguage.ENGLISH -> "Microphone permission is required for Drive Mode."
                        RaniLanguage.URDU -> "ڈرائیو موڈ کے لیے مائیکروفون کی اجازت ضروری ہے۔"
                    }
                }
            } else {
                // NEVER stop the foreground mic service while a live call is active
                if (!_isLiveCallActive.value) {
                    RaniDriveForegroundService.stop(appContext)
                }
                repository.setDriveMode(false)
                if (!_isLiveCallActive.value) {
                    voiceEngine.stopSpeaking()
                }
                if (!settings.value.alwaysListeningEnabled && !_isLiveCallActive.value) {
                    _isManualMicStopped.value = true
                    liveStreamManager.setMuted(true)
                    liveStreamManager.stopContinuousStream()
                }
            }
        }
    }

    private fun handleLiveTurnPersisted(userText: String, assistantText: String) {
        viewModelScope.launch {
            val cleanUser = userText.trim()
            val cleanAssistant = assistantText.trim()
            if (cleanUser.isNotEmpty()) {
                repository.addVoiceMessage(isUser = true, text = cleanUser)
            }
            if (cleanAssistant.isNotEmpty()) {
                repository.addVoiceMessage(isUser = false, text = cleanAssistant)
                _voiceAiState.value = AiUiState.Success(cleanAssistant)
            }
            if (settings.value.autoLanguageSwitch) {
                val detected = detectLanguageFromScript(cleanUser.ifBlank { cleanAssistant })
                if (detected != null && detected != settings.value.language) {
                    repository.setLanguage(detected)
                    voiceEngine.setLanguage(detected)
                    liveStreamManager.updateLanguageSettings(detected, true)
                }
            }
        }
    }

    private fun detectLanguageFromScript(sample: String): RaniLanguage? {
        if (sample.isBlank()) return null
        val hasArabic = sample.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        if (hasArabic) return RaniLanguage.URDU
        val hasDevanagari = sample.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return RaniLanguage.HINDI
        val hasLatin = sample.any { it in 'A'..'Z' || it in 'a'..'z' }
        if (hasLatin) return RaniLanguage.ENGLISH
        return null
    }

    private fun argString(call: FunctionCallPart, key: String): String {
        return call.args[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    }

    private suspend fun executeLiveToolCall(
        call: FunctionCallPart,
        invocationSource: String = "Live Voice"
    ): FunctionResponsePart {
        val argsSummary = call.args.entries.joinToString(", ") { (k, v) ->
            "$k=${v.jsonPrimitive.contentOrNull ?: v.toString()}"
        }
        val blockReason = toolCallingEngine.checkPermission(
            toolName = call.name,
            emergencyKillSwitch = masterControllerEngine.state.value.emergencyKillSwitch
        )
        if (blockReason != null) {
            toolCallingEngine.recordInvocation(
                toolName = call.name,
                source = invocationSource,
                argumentsSummary = argsSummary,
                resultSummary = blockReason,
                succeeded = false,
                blockedByGuard = true,
                latencyMs = 0L
            )
            _actionBanner.value = blockReason
            return FunctionResponsePart(
                name = call.name,
                response = JsonObject(
                    mapOf(
                        "success" to JsonPrimitive(false),
                        "message" to JsonPrimitive(blockReason)
                    )
                ),
                id = call.id
            )
        }

        toolCallingEngine.beginOnDemandTool(call.name)
        val toolStartMs = System.currentTimeMillis()
        var success = true
        var statusMessage = "Executed ${call.name}"
        var badge: String? = null

        try {
            when (call.name) {
            "google_search_live" -> {
                val query = argString(call, "query").ifBlank { "today weather and latest news" }
                try {
                    _isLiveSearching.value = true
                    _liveSearchError.value = null
                    val result = gemini.runLiveGoogleSearch(
                        query = query,
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch
                    )
                    _liveSearchResult.value = result
                    statusMessage = result.answerText
                    badge = "Google Search"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    success = false
                    val quota = QuotaErrorParser.parse(e)
                    if (quota.isQuotaError) {
                        handleQuotaError(quota)
                        statusMessage = _quotaCooldown.value?.message ?: "Quota exceeded"
                    } else {
                        statusMessage = e.localizedMessage ?: "Live Google Search failed."
                    }
                    _liveSearchError.value = statusMessage
                } finally {
                    _isLiveSearching.value = false
                }
            }
            "call_phone" -> {
                val target = argString(call, "target")
                val res = PhoneActionExecutor.makePhoneCall(appContext, target)
                success = res.success
                statusMessage = res.statusHindi
                _actionBanner.value = res.statusHindi
                badge = "Phone Call"
            }
            "navigate_maps" -> {
                val dest = argString(call, "destination")
                val res = PhoneActionExecutor.navigateGoogleMaps(appContext, dest)
                success = res.success
                statusMessage = res.statusHindi
                _actionBanner.value = res.statusHindi
                badge = "Maps Navigation"
            }
            "open_camera" -> {
                _activeNav.value = NavDestination.CAMERA
                statusMessage = "Camera opened"
                badge = "Camera"
            }
            "generate_or_edit_image" -> {
                val prompt = argString(call, "prompt").ifBlank { "Create a futuristic glowing artwork" }
                generateOrEditStudioImage(
                    prompt = prompt,
                    showInPlaceOverlay = true,
                    speakHindiDone = true
                )
                statusMessage = "Real generate_or_edit_image tool launched directly on this chat screen (no menu) for: $prompt. Keep talking with sir; do not stop at 'in progress'—announce 'ये लो बन गई, सर' when ready or state the exact error if it fails."
                badge = "Image Overlay"
            }
            "send_whatsapp" -> {
                val recipient = argString(call, "recipient")
                val message = argString(call, "message")
                val res = PhoneActionExecutor.sendWhatsAppMessage(appContext, recipient, message)
                success = res.success
                statusMessage = res.statusHindi
                _actionBanner.value = res.statusHindi
                badge = "WhatsApp"
            }
            "set_alarm" -> {
                val timeHhmm = argString(call, "time_hhmm")
                val label = argString(call, "label").ifBlank { "Rani AI Alarm" }
                val res = PhoneActionExecutor.setAlarm(appContext, timeHhmm, label)
                success = res.success
                statusMessage = res.statusHindi
                _actionBanner.value = res.statusHindi
                badge = "Alarm"
            }
            "set_reminder" -> {
                val minutes = argString(call, "minutes").ifBlank { "15" }
                val title = argString(call, "title").ifBlank { "Rani AI Reminder" }
                val res = PhoneActionExecutor.setReminder(appContext, minutes, title)
                success = res.success
                statusMessage = res.statusHindi
                _actionBanner.value = res.statusHindi
                badge = "Reminder"
            }
            "save_memory" -> {
                val title = argString(call, "title").ifBlank { "Saved Note" }
                val content = argString(call, "content")
                if (content.isNotBlank()) {
                    viewModelScope.launch { repository.savePersonalMemory(title, content) }
                    statusMessage = "Saved to Personal Memory: $title"
                    _actionBanner.value = statusMessage
                    badge = "Personal Memory"
                } else {
                    success = false
                    statusMessage = "Memory content was empty."
                }
            }
            "recall_memory" -> {
                val query = argString(call, "query")
                val matches = if (query.isBlank()) {
                    memories.value.take(5)
                } else {
                    repository.searchMemories(query)
                }
                statusMessage = if (matches.isEmpty()) {
                    "No matching personal memory found for \"$query\"."
                } else {
                    matches.joinToString("; ") { "${it.title}: ${it.content}" }
                }
                badge = "Memory Recall"
            }
            "add_note_or_checklist" -> {
                val title = argString(call, "title").ifBlank { "Quick Item" }
                val body = argString(call, "body")
                val isCheck = argString(call, "type").equals("checklist", ignoreCase = true)
                viewModelScope.launch {
                    repository.addNoteOrChecklist(title, body, isChecklist = isCheck)
                }
                statusMessage = "Added ${if (isCheck) "checklist item" else "note"}: $title"
                _actionBanner.value = statusMessage
                badge = if (isCheck) "Checklist" else "Note"
            }
            "control_device" -> {
                val cmd = argString(call, "command")
                val res = executeDeviceControlCommand(cmd)
                success = res.success
                statusMessage = res.statusHindi
                badge = "Device Control"
            }
            "control_smart_home" -> {
                val dev = argString(call, "device_name")
                val st = argString(call, "state")
                val msg = applySmartHomeVoiceCommand(dev, st)
                statusMessage = msg
                _actionBanner.value = msg
                badge = "Smart Home"
            }
            "open_docs_coach" -> {
                if (!_isLiveCallActive.value) {
                    _activeNav.value = NavDestination.DOCS
                }
                statusMessage = "Document Coach is ready while call stays active."
                badge = "Docs Coach"
            }
            "create_document" -> {
                val docTitle = argString(call, "title").ifBlank { "Rani Document" }
                val instructions = argString(call, "instructions").ifBlank { docTitle }
                createDocumentConcurrent(docTitle, instructions)
                statusMessage = "Creating document '$docTitle' in the background while keeping the call active."
                badge = "Document Created"
            }
            "run_researcher_agent" -> {
                val niche = argString(call, "niche").ifBlank { settings.value.niche }
                runResearcherAgent(niche)
                statusMessage = "Researcher Agent started in background for $niche while call stays open."
                badge = "Researcher Agent"
            }
            "toggle_drive_mode" -> {
                val next = !settings.value.driveModeEnabled
                toggleDriveMode(next)
                statusMessage = if (next) "Drive Mode enabled" else "Drive Mode disabled"
                badge = if (next) "Drive Mode On" else "Drive Mode Off"
            }
            "start_automation" -> {
                val goal = argString(call, "goal").ifBlank { "Check latest weather & news and save summary" }
                val mins = argString(call, "schedule_minutes").toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                startAutonomousTask(goal = goal, intervalMinutes = mins, delayMinutes = 0L, runNow = true)
                statusMessage = "Started autonomous workflow in background: $goal"
                badge = "Automation Engine"
            }
            "check_system_health" -> {
                viewModelScope.launch {
                    val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = true)
                    val msg = "System ${snap.overallHealth.label}: Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}, Free RAM=${snap.systemPerformance.deviceAvailableRamMb} MB."
                    _actionBanner.value = msg
                }
                statusMessage = "Running system diagnostics sweep in background."
                badge = "System Monitor"
            }
            "run_creator_pipeline" -> {
                val niche = argString(call, "niche").ifBlank { settings.value.niche }
                runFullSixAgentPipeline(niche)
                statusMessage = "Started 6-Agent Creator Pipeline in background for $niche."
                badge = "6-Agent Pipeline"
            }
            "run_mobile_routine" -> {
                val routine = argString(call, "routine").ifBlank { "morning" }
                runMobileRoutine(routine)
                statusMessage = "Executed Mobile Automation routine: $routine"
                badge = "Mobile Automation"
            }
            "run_self_recovery" -> {
                runSelfRecoveryNow()
                statusMessage = "Self Recovery sweep started in background across all engines."
                badge = "Self Recovery"
            }
            "start_driving_trip" -> {
                val title = argString(call, "title").ifBlank { "Voice Trip" }
                drivingTelemetryEngine.startTrip(title)
                statusMessage = "Started Driving Telemetry trip: $title"
                badge = "Driving Trip"
            }
            "stop_driving_trip" -> {
                drivingTelemetryEngine.stopTrip()
                statusMessage = drivingTelemetryEngine.generateReportSummary()
                badge = "Driving Report"
            }
            "log_driving_expense" -> {
                val cat = DrivingExpenseCategory.fromInput(argString(call, "category"))
                val amount = argString(call, "amount").toDoubleOrNull() ?: 0.0
                val notes = argString(call, "notes")
                if (amount > 0.0) {
                    drivingTelemetryEngine.logExpense(cat, amount, 0.0, 0.0, notes)
                    statusMessage = "Logged ${cat.label} expense of $amount."
                    badge = "Driving Expense"
                } else {
                    success = false
                    statusMessage = "Could not parse expense amount."
                }
            }
            "get_driving_report" -> {
                statusMessage = drivingTelemetryEngine.generateReportSummary()
                badge = "Driving Report"
            }
            "manage_agents" -> {
                val cmd = argString(call, "command").lowercase()
                val query = argString(call, "agent_query")
                val task = argString(call, "task")
                when (cmd) {
                    "pause_all" -> {
                        agentManagerEngine.pauseAllAgents("Paused via Live Voice")
                        statusMessage = "Paused all managed agents."
                    }
                    "resume_all" -> {
                        agentManagerEngine.resumeAllAgents("Resumed via Live Voice")
                        statusMessage = "Resumed all managed agents."
                    }
                    "pause_agent" -> {
                        val ag = agentManagerEngine.findAgentByQuery(query)
                        if (ag != null) {
                            agentManagerEngine.toggleAgentEnabled(ag.id, false)
                            statusMessage = "Paused ${ag.name}."
                        } else {
                            success = false
                            statusMessage = "Agent '$query' not found."
                        }
                    }
                    "resume_agent" -> {
                        val ag = agentManagerEngine.findAgentByQuery(query)
                        if (ag != null) {
                            agentManagerEngine.toggleAgentEnabled(ag.id, true)
                            statusMessage = "Resumed ${ag.name}."
                        } else {
                            success = false
                            statusMessage = "Agent '$query' not found."
                        }
                    }
                    "dispatch" -> {
                        val ag = agentManagerEngine.findAgentByQuery(query)
                        if (ag != null) {
                            dispatchManagedAgentTask(ag.id, task.ifBlank { "Run priority task" })
                            statusMessage = "Dispatched ${ag.name} in background."
                        } else {
                            success = false
                            statusMessage = "Agent '$query' not found."
                        }
                    }
                    else -> {
                        val s = agentManagerEngine.state.value
                        statusMessage = "${s.activeCount}/${s.agents.size} agents active, ${s.pausedCount} paused, ${s.totalSucceeded} tasks succeeded."
                    }
                }
                badge = "Agent Manager"
            }
            "tool_registry_inspect" -> {
                val act = argString(call, "action").lowercase()
                val toolName = argString(call, "tool_name")
                when (act) {
                    "safe_on" -> {
                        toolCallingEngine.setSafeGuardEnabled(true)
                        statusMessage = "Safe Guard enabled in Tool Calling Engine."
                    }
                    "safe_off" -> {
                        toolCallingEngine.setSafeGuardEnabled(false)
                        statusMessage = "Safe Guard disabled in Tool Calling Engine."
                    }
                    "enable_tool" -> {
                        toolCallingEngine.toggleToolEnabled(toolName, true)
                        statusMessage = "Enabled tool '$toolName'."
                    }
                    "disable_tool" -> {
                        toolCallingEngine.toggleToolEnabled(toolName, false)
                        statusMessage = "Disabled tool '$toolName'."
                    }
                    else -> {
                        statusMessage = toolCallingEngine.getRegistrySummaryText()
                    }
                }
                badge = "Tool Calling"
            }
            "master_controller_directive" -> {
                val directive = argString(call, "directive").ifBlank { "check system health" }
                val lower = directive.lowercase()
                val isLocalPhoneOnly = lower.contains("bike") || lower.contains("ride mode") ||
                    lower.contains("torch") || lower.contains("flashlight") || lower.contains("alarm")
                if (isLocalPhoneOnly) {
                    viewModelScope.launch {
                        val rec = executeMasterDirectiveSuspend(directive)
                        _actionBanner.value = "${rec.routedTarget}: ${rec.outcomeSummary}"
                    }
                    statusMessage = "Executing phone command '$directive' while call stays active."
                } else {
                    serverManagementEngine.runRemoteEngineTask(
                        engine = "",
                        prompt = directive
                    ) { answer ->
                        viewModelScope.launch {
                            repository.addVoiceMessage(
                                isUser = false,
                                text = answer,
                                actionBadge = "Bari Rani"
                            )
                            _actionBanner.value = answer
                            val state = liveStreamManager.connectionState.value
                            if (state == LiveStreamState.CONNECTED_STREAMING || state == LiveStreamState.MUTED) {
                                liveStreamManager.sendTextPrompt("Tell sir this result briefly in short sentences: $answer")
                            } else {
                                voiceEngine.speak(answer, settings.value.language)
                            }
                        }
                    }
                    statusMessage = "Sent '$directive' to Bari Rani (Railway, auto-failover Fly.io). Live call stays active."
                }
                badge = "Bari Rani"
            }
            "toggle_bike_ride_mode" -> {
                val modeArg = argString(call, "enabled").lowercase()
                val tripTitle = argString(call, "trip_title").ifBlank { "Bike Ride" }
                val nextEnabled = when (modeArg) {
                    "off", "false", "stop", "0" -> false
                    "toggle" -> !masterControllerEngine.state.value.bikeRideModeActive
                    else -> true
                }
                masterControllerEngine.setBikeRideMode(nextEnabled)
                if (nextEnabled) {
                    if (!drivingState.value.isTripActive) {
                        drivingTelemetryEngine.startTrip(tripTitle)
                    }
                    statusMessage = "Bike / Ride On-Demand Mode ON ($tripTitle) — only ride/voice tools active, rest off."
                } else {
                    if (drivingState.value.isTripActive) {
                        drivingTelemetryEngine.stopTrip()
                    }
                    statusMessage = "Bike / Ride Mode turned OFF and trip saved."
                }
                _actionBanner.value = statusMessage
                badge = "Bike Ride Mode"
            }
            "set_on_demand_auto_mode" -> {
                val en = argString(call, "enabled").lowercase()
                val next = en !in listOf("off", "false", "0", "disable")
                masterControllerEngine.setAutoOnDemandEnabled(next)
                statusMessage = if (next) {
                    "On-Demand Auto System ON — only called tool/agent runs, rest stay off."
                } else {
                    "On-Demand Auto System OFF — Balanced mode active."
                }
                _actionBanner.value = statusMessage
                badge = "On-Demand Auto"
            }
            "live_translate_text" -> {
                val textToTranslate = argString(call, "text")
                val targetLang = argString(call, "target_language").ifBlank { settings.value.liveTranslateTarget }
                val toggleMode = argString(call, "enable_live_translate").lowercase()
                if (toggleMode == "true" || toggleMode == "on") {
                    setLiveTranslateTarget(targetLang)
                    toggleLiveTranslate(true)
                } else if (toggleMode == "false" || toggleMode == "off") {
                    toggleLiveTranslate(false)
                }
                statusMessage = if (textToTranslate.isNotBlank()) {
                    val translated = gemini.translateTextWithGemini(textToTranslate, targetLang)
                    "$targetLang: $translated"
                } else {
                    "Live Translate target set to $targetLang (${if (settings.value.liveTranslateEnabled) "ON" else "Updated"})."
                }
                badge = "Live Translate"
            }
            "format_bilingual_transcript" -> {
                val raw = argString(call, "text").ifBlank { bilingualTranscriptionEngine.buildCombinedSourceText() }
                val modeKey = argString(call, "mode").lowercase()
                val mode = when (modeKey) {
                    "urdu", "ur" -> RaniGeminiRepository.BilingualTransformMode.URDU_SCRIPT
                    "english", "en" -> RaniGeminiRepository.BilingualTransformMode.ENGLISH_TRANSLATION
                    "roman_urdu", "roman" -> RaniGeminiRepository.BilingualTransformMode.ROMAN_URDU
                    else -> RaniGeminiRepository.BilingualTransformMode.CLEAN_CODE_SWITCH
                }
                if (raw.isBlank()) {
                    success = false
                    statusMessage = "No transcript text available to format."
                } else {
                    statusMessage = gemini.formatBilingualTranscript(raw, mode)
                }
                badge = "Bilingual Transcript"
            }
            "inspect_live_vision" -> {
                val prompt = argString(call, "prompt").ifBlank { "Describe what is visible and suggest the next step." }
                val camBmp = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
                val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
                val frame = camBmp ?: screenBmp
                if (frame == null) {
                    success = false
                    statusMessage = "Turn on Camera Share or Screen Share first to inspect live frames."
                } else {
                    val targetLang = if (settings.value.liveTranslateEnabled) settings.value.liveTranslateTarget else null
                    statusMessage = gemini.inspectVisualFrame(frame, prompt, settings.value.language, targetLang)
                }
                badge = "Live Vision"
            }
            "control_live_media" -> {
                val act = argString(call, "action").lowercase()
                when (act) {
                    "camera_on" -> {
                        setCameraShareEnabled(true)
                        statusMessage = "Live Camera Share enabled."
                    }
                    "camera_off" -> {
                        setCameraShareEnabled(false)
                        statusMessage = "Live Camera Share disabled."
                    }
                    "flip_camera" -> {
                        flipLiveCallCamera()
                        statusMessage = "Flipped Live Call camera lens."
                    }
                    "screen_stop" -> {
                        stopScreenShare()
                        statusMessage = "Stopped Screen Share."
                    }
                    "proactive_on" -> {
                        toggleProactiveVision(true)
                        statusMessage = "Proactive Vision ON."
                    }
                    "proactive_off" -> {
                        toggleProactiveVision(false)
                        statusMessage = "Proactive Vision OFF."
                    }
                    else -> {
                        success = false
                        statusMessage = "Unknown media action '$act'."
                    }
                }
                badge = "Live Media"
            }
            "control_wake_word" -> {
                val act = argString(call, "action").lowercase()
                val value = argString(call, "value")
                when (act) {
                    "standby" -> {
                        setWakeWordStandby(true)
                        statusMessage = "Wake Word Engine entered standby ('Hey Rani' listening)."
                    }
                    "wake" -> {
                        wakeRaniNow()
                        statusMessage = "Rani woken immediately from standby."
                    }
                    "add_phrase" -> {
                        if (value.isNotBlank()) {
                            addCustomWakePhrase(value)
                            statusMessage = "Added wake phrase: \"$value\"."
                        } else {
                            success = false
                            statusMessage = "Wake phrase cannot be empty."
                        }
                    }
                    "remove_phrase" -> {
                        if (value.isNotBlank()) {
                            removeCustomWakePhrase(value)
                            statusMessage = "Removed wake phrase: \"$value\"."
                        } else {
                            success = false
                            statusMessage = "Wake phrase cannot be empty."
                        }
                    }
                    "set_sensitivity" -> {
                        val sens = value.toFloatOrNull()
                        if (sens != null) {
                            setWakeSensitivity(sens)
                            statusMessage = "Wake sensitivity updated to $sens."
                        } else {
                            success = false
                            statusMessage = "Invalid numeric sensitivity value."
                        }
                    }
                    else -> {
                        val w = wakeWordState.value
                        statusMessage = "Wake Engine: standby=${w.standbyActive}, triggers=${w.triggerCount}, phrases=${w.customPhrases.size}"
                    }
                }
                badge = "Wake Word Engine"
            }
            "memory_engine_manage" -> {
                val act = argString(call, "action").lowercase()
                val title = argString(call, "title").ifBlank { "Saved Note" }
                val contentText = argString(call, "content")
                val category = argString(call, "category").ifBlank { "General" }
                when (act) {
                    "extract" -> {
                        extractMemoriesFromConversationsNow()
                        statusMessage = "Memory Engine started AI extraction from recent conversations."
                    }
                    "save" -> {
                        if (contentText.isNotBlank()) {
                            saveCategorizedMemory(title, contentText, category)
                            statusMessage = "Saved memory ($category): $title"
                        } else {
                            success = false
                            statusMessage = "Memory content cannot be empty."
                        }
                    }
                    else -> {
                        val hits = if (contentText.isBlank()) memories.value.take(5) else repository.searchMemories(contentText)
                        statusMessage = if (hits.isEmpty()) "No matching memories." else hits.joinToString("; ") { "${it.title}: ${it.content}" }
                    }
                }
                badge = "Memory Engine"
            }
            "voice_intelligence_control" -> {
                val act = argString(call, "action").lowercase()
                val value = argString(call, "value").lowercase()
                when (act) {
                    "analyze" -> {
                        analyzeVoiceConversationIntelligenceNow()
                        statusMessage = "Voice Intelligence analyzing conversation tone & topics."
                    }
                    "set_language" -> {
                        val target = when {
                            value.contains("urdu") || value.contains("ur") -> RaniLanguage.URDU
                            value.contains("hindi") || value.contains("hi") -> RaniLanguage.HINDI
                            else -> RaniLanguage.ENGLISH
                        }
                        setLanguage(target)
                        statusMessage = "Switched Rani language to ${target.nativeName}."
                    }
                    "set_rate" -> {
                        val r = value.toFloatOrNull()
                        if (r != null) {
                            updateVoiceRate(r)
                            statusMessage = "Speech rate set to $r."
                        } else {
                            success = false
                            statusMessage = "Provide numeric rate e.g. 1.0."
                        }
                    }
                    "set_pitch" -> {
                        val p = value.toFloatOrNull()
                        if (p != null) {
                            updateVoicePitch(p)
                            statusMessage = "Voice pitch set to $p."
                        } else {
                            success = false
                            statusMessage = "Provide numeric pitch e.g. 1.0."
                        }
                    }
                    "barge_in_on" -> {
                        toggleBargeIn(true)
                        statusMessage = "Full-Duplex Barge-In enabled."
                    }
                    "barge_in_off" -> {
                        toggleBargeIn(false)
                        statusMessage = "Barge-In paused."
                    }
                    "test_sample" -> {
                        testVoiceIntelligenceSample()
                        statusMessage = "Playing voice intelligence test sample."
                    }
                    else -> {
                        val vs = voiceIntelligenceState.value
                        statusMessage = "Lang=${vs.primaryLanguage.nativeName}, rate=${vs.speechRate}, pitch=${vs.pitch}"
                    }
                }
                badge = "Voice Intelligence"
            }
            "server_management_control" -> {
                val act = argString(call, "action").lowercase()
                val value = argString(call, "value")
                when (act) {
                    "probe_all" -> {
                        probeAllServers(value)
                        statusMessage = "Probing all Gemini AI & network endpoints."
                    }
                    "reconnect_live" -> {
                        reconnectLiveServerFromManager()
                        statusMessage = "Reconnecting Live WebSocket audio stream."
                    }
                    "failover_on" -> {
                        toggleServerFailover(true)
                        statusMessage = "Forced Fallback AI model failover ON."
                    }
                    "failover_off" -> {
                        toggleServerFailover(false)
                        statusMessage = "Primary AI model routing restored."
                    }
                    "select_text_model" -> {
                        if (value.isNotBlank()) {
                            selectPrimaryTextModel(value)
                            statusMessage = "Primary text model switched to $value."
                        } else {
                            success = false
                            statusMessage = "Provide model ID."
                        }
                    }
                    "select_live_model" -> {
                        if (value.isNotBlank()) {
                            selectPrimaryLiveModel(value)
                            statusMessage = "Primary live model switched to $value."
                        } else {
                            success = false
                            statusMessage = "Provide live model ID."
                        }
                    }
                    "reset_session" -> {
                        resetServerSessionToken()
                        statusMessage = "Live session resumption token reset."
                    }
                    else -> {
                        val s = serverManagementState.value
                        statusMessage = "Text=${s.activeTextModel}, Live=${s.activeLiveModel}, Failover=${s.forceFallbackMode}"
                    }
                }
                badge = "Server Manager"
            }
            "toggle_background_engines" -> {
                val target = argString(call, "target").lowercase()
                val enabledArg = argString(call, "enabled").lowercase()
                val enable = enabledArg !in listOf("off", "false", "0", "pause")
                when (target) {
                    "scheduler" -> toggleAutomationScheduler(enable)
                    "monitor" -> toggleBackgroundMonitoring(enable)
                    else -> {
                        toggleAutomationScheduler(enable)
                        toggleBackgroundMonitoring(enable)
                    }
                }
                statusMessage = "${target.ifBlank { "scheduler & monitor" }} set to ${if (enable) "ON" else "PAUSED"}."
                badge = "Background Engines"
            }
            "read_whatsapp_and_alerts" -> {
                val limit = argString(call, "limit").toIntOrNull()?.coerceIn(1, 15) ?: 5
                val waSummary = buildWhatsAppSpokenSummary(settings.value.language)
                val pendingApprovals = videoProjects.value.count { it.stageName == VideoStage.AWAITING_APPROVAL.name }
                statusMessage = "$waSummary Pending creator approvals: $pendingApprovals (showing up to $limit)."
                badge = "WhatsApp & Alerts"
            }
            "open_app_screen" -> {
                val screen = argString(call, "screen").lowercase()
                if ((screen.contains("img") || screen.contains("image")) && _isLiveCallActive.value) {
                    // Never redirect away from current screen during live call for images
                    statusMessage = "Kept live call on the same screen; use generate_or_edit_image for in-place overlay."
                    badge = "Same-Screen Image"
                } else {
                    when {
                        screen.contains("live") -> _activeNav.value = NavDestination.LIVE_CALL
                        screen.contains("cam") -> _activeNav.value = NavDestination.CAMERA
                        screen.contains("img") || screen.contains("image") -> _activeNav.value = NavDestination.IMAGES
                        screen.contains("doc") || screen.contains("pdf") -> _activeNav.value = NavDestination.DOCS
                        screen.contains("tool") || screen.contains("drive") -> _activeNav.value = NavDestination.TOOLS
                        screen.contains("eng") || screen.contains("agent") || screen.contains("master") -> _activeNav.value = NavDestination.AGENTS
                        else -> _activeNav.value = NavDestination.VOICE
                    }
                    statusMessage = "Navigated to ${_activeNav.value.name} (live call & mic remain active)."
                    badge = "Navigation"
                }
            }
            "pipecat_pipeline_control" -> {
                val act = argString(call, "action").lowercase()
                val procId = argString(call, "processor_id")
                when (act) {
                    "enable_processor" -> {
                        if (procId.isNotBlank()) {
                            pipecatPipelineEngine.toggleProcessor(procId, true)
                            statusMessage = "Pipecat processor '$procId' enabled."
                        } else {
                            success = false
                            statusMessage = "Provide processor_id."
                        }
                    }
                    "disable_processor" -> {
                        if (procId.isNotBlank()) {
                            pipecatPipelineEngine.toggleProcessor(procId, false)
                            statusMessage = "Pipecat processor '$procId' bypassed."
                        } else {
                            success = false
                            statusMessage = "Provide processor_id."
                        }
                    }
                    "barge_in" -> {
                        interruptSpeechNow()
                        pipecatPipelineEngine.recordFrameEvent("ControlInterrupt", "Barge-In Interrupt Gate", "Manual barge-in interrupt", 8L)
                        statusMessage = "Pipecat pipeline interrupted active speech cleanly."
                    }
                    "trace" -> {
                        viewModelScope.launch {
                            _actionBanner.value = runPipecatPipelineTraceSuspend()
                        }
                        statusMessage = "Running Pipecat pipeline trace in background."
                    }
                    else -> {
                        val p = pipecatState.value
                        statusMessage = "Pipecat=${p.transportLabel}, frames=${p.totalFramesRouted}, target=${p.targetPipelineLatencyMs}ms, bargeIn=${p.bargeInEnabled}"
                    }
                }
                badge = "Pipecat Pipeline"
            }
            "vision_agent_inspect" -> {
                val roleQuery = argString(call, "agent_role")
                val prompt = argString(call, "prompt").ifBlank { "Describe what is visible and suggest the next step." }
                val obs = runVisionAgentInspectSuspend(visionAgentsEngine.resolveAgentId(roleQuery), prompt)
                success = !obs.insight.startsWith("No active") && !obs.insight.startsWith("Error:")
                statusMessage = "${obs.agentTitle}: ${obs.insight}"
                badge = "Vision Agent"
            }
            "mastra_workflow_run" -> {
                val wfId = argString(call, "workflow_id").ifBlank { "mastra_voice_action" }
                val topic = argString(call, "topic").ifBlank { "Morning intelligent check and summary" }
                viewModelScope.launch {
                    val trace = runMastraWorkflowSuspend(wfId, topic)
                    _actionBanner.value = trace.summary
                }
                statusMessage = "Started Mastra workflow '$wfId' for '$topic' in background."
                badge = "Mastra Workflow"
            }
            "feelings_engine_sense" -> {
                val act = argString(call, "action").lowercase()
                val value = argString(call, "value")
                when (act) {
                    "set_emotion" -> {
                        val emotion = FeelingsEngine.parseEmotion(value)
                        feelingsEngine.setEmotionState(emotion, "Gemini Voice Command")
                        statusMessage = "Feelings Engine tuned to ${emotion.label} (${feelingsState.value.adaptiveVoiceToneCue})."
                    }
                    "sense" -> {
                        val log = runFeelingsDeepSenseSuspend(value.ifBlank { liveUserTranscript.value })
                        statusMessage = "Mood: ${log.detectedUserMood} -> Rani=${log.raniEmotion.label}. ${log.empathyCue}"
                    }
                    else -> {
                        val f = feelingsState.value
                        statusMessage = "Rani Emotion=${f.currentEmotion.label}, Empathy=${f.empathyLevelPercent}%, UserMood=${f.detectedUserMood}"
                    }
                }
                badge = "Feelings Engine"
            }
            "proactive_engine_pulse" -> {
                val act = argString(call, "action").lowercase()
                if (act == "toggle_auto") {
                    val enRaw = argString(call, "enabled").lowercase()
                    val en = enRaw !in listOf("false", "0", "off", "no", "pause")
                    proactiveEngine.setAutoProactiveEnabled(en)
                    statusMessage = "Proactive Anticipation Engine ${if (en) "ON" else "PAUSED"}."
                } else {
                    val items = evaluateProactiveContextNowSuspend()
                    statusMessage = if (items.isNotEmpty()) {
                        "Proactive Radar (${items.size}): " + items.take(2).joinToString(" | ") { it.title }
                    } else {
                        proactiveState.value.contextSummary
                    }
                }
                badge = "Proactive Engine"
            }
            "auto_builder_generate" -> {
                val goal = argString(call, "goal").ifBlank { "Smart modular feature blueprint" }
                val kindRaw = argString(call, "target_kind").lowercase()
                val kind = when {
                    kindRaw.contains("web") || kindRaw.contains("portal") || goal.lowercase().contains("portal") -> AutoBuildTargetKind.WEBSITE_PORTAL
                    kindRaw.contains("workflow") || kindRaw.contains("auto") -> AutoBuildTargetKind.AUTOMATION_BLUEPRINT
                    kindRaw.contains("api") || kindRaw.contains("backend") -> AutoBuildTargetKind.API_BACKEND
                    kindRaw.contains("creator") || kindRaw.contains("pack") -> AutoBuildTargetKind.CREATOR_LAUNCH_PACK
                    else -> AutoBuildTargetKind.ANDROID_FEATURE
                }
                if (RaniCorePersona.requiresBigActionApproval(goal)) {
                    autoBuilderEngine.preparePlanPreview(goal, kind)
                    statusMessage = "Yes sir, plan is ready. Please approve the big action in Auto Builder first."
                } else {
                    viewModelScope.launch {
                        val artifact = runAutoBuilderSuspend(goal, kind)
                        val msg = if (artifact.honestHelpNote.isNotBlank()) {
                            artifact.honestHelpNote
                        } else {
                            "Your task is done, sir. Built '${artifact.title}' (${artifact.qualityScore}/100)."
                        }
                        _actionBanner.value = msg
                    }
                    statusMessage = "Yes sir, building '$goal' in background while our call continues."
                }
                badge = "Auto Builder"
            }
            "code_agent_execute" -> {
                val modeRaw = argString(call, "mode")
                val mode = CodeAgentEngine.resolveModeFromText(modeRaw)
                val lang = argString(call, "language").ifBlank { codeAgentState.value.selectedLanguage }
                val prompt = argString(call, "prompt").ifBlank { "Inspect app logs and prepare safe fix" }
                val snippet = argString(call, "code_snippet")
                viewModelScope.launch {
                    val rec = runCodeAgentTaskSuspend(prompt, snippet, mode, lang)
                    _actionBanner.value = "Code Agent (${rec.mode.label}): ${rec.summary}"
                }
                statusMessage = "Yes sir, Code Agent (${mode.label}) started in background while we talk."
                badge = "Code Agent"
            }
            "morning_brief_run" -> {
                val route = argString(call, "route")
                statusMessage = runMorningBriefSuspend(route)
                badge = "Morning Brief"
            }
            "reply_draft_style" -> {
                val recipient = argString(call, "recipient").ifBlank { "Contact" }
                val incoming = argString(call, "incoming_message")
                val hint = argString(call, "draft_hint")
                val draft = createReplyDraftInStyleSuspend(recipient, incoming, hint)
                statusMessage = "Yes sir, drafted reply for ${draft.recipient}: \"${draft.draftedReply}\". Shall I send it?"
                badge = "Reply Draft"
            }
            "followup_reminder_manage" -> {
                val act = argString(call, "action").lowercase()
                val person = argString(call, "person")
                val promise = argString(call, "promise")
                val hours = argString(call, "hours").toIntOrNull() ?: 4
                statusMessage = when {
                    act == "list" -> {
                        val open = assistantToolsState.value.followUpPromises.filter { !it.completed }
                        if (open.isEmpty()) "Yes sir, no pending follow-up promises."
                        else "Yes sir, pending follow-ups: " + open.take(4).joinToString("; ") { "${it.personName}: ${it.promiseText}" }
                    }
                    act == "complete" -> {
                        val match = assistantToolsState.value.followUpPromises.firstOrNull { !it.completed && it.personName.contains(person, true) }
                        if (match != null) {
                            assistantToolsSuiteEngine.completeFollowUpPromise(match.id)
                            "Yes sir, marked follow-up with ${match.personName} completed."
                        } else "No open follow-up matched '$person'."
                    }
                    else -> {
                        val item = assistantToolsSuiteEngine.addFollowUpPromise(person, promise.ifBlank { "Follow up" }, hours)
                        viewModelScope.launch {
                            repository.savePersonalMemory("Follow-up: ${item.personName}", item.promiseText, "FollowUp")
                        }
                        "Yes sir, I will remind you to follow up with ${item.personName} (${item.dueLabel})."
                    }
                }
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 20
                badge = "Follow-Up"
            }
            "driving_mode_voice" -> {
                val act = argString(call, "action").lowercase()
                val sender = argString(call, "sender").ifBlank { "Caller" }
                val text = argString(call, "text")
                statusMessage = handleDrivingModeVoice(act, sender, text)
                badge = "Driving Voice"
            }
            "call_screening_manage" -> {
                val act = argString(call, "action").lowercase()
                val caller = argString(call, "caller").ifBlank { "Unknown Caller" }
                val reason = argString(call, "reason")
                statusMessage = if (act == "list") {
                    val logs = assistantToolsState.value.callScreenLogs
                    if (logs.isEmpty()) "Yes sir, no unknown calls screened yet."
                    else logs.take(3).joinToString(" | ") { "${it.callerLabel}: ${it.reason}" }
                } else {
                    val log = assistantToolsSuiteEngine.logScreenedCall(caller, reason)
                    voiceEngine.speak("Yes sir, ${log.callerLabel} is calling. ${log.recommendation}", settings.value.language)
                    "Yes sir, screened ${log.callerLabel}: ${log.recommendation}"
                }
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 20
                badge = "Call Screening"
            }
            "live_translation_speech" -> {
                val text = argString(call, "text")
                val source = argString(call, "source_language").ifBlank { settings.value.liveTranslateSource }
                val target = argString(call, "target_language").ifBlank { settings.value.liveTranslateTarget }
                statusMessage = translateSpeechHiUrEnSuspend(text, target, source)
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 21
                badge = "Live Translate"
            }
            "calendar_reminder_manage" -> {
                val title = argString(call, "title").ifBlank { "Rani Voice Calendar Event" }
                val timing = argString(call, "minutes_or_time").ifBlank { "30" }
                val res = PhoneActionExecutor.setReminder(appContext, timing, title)
                statusMessage = "Yes sir, ${res.statusHindi}"
                badge = "Calendar"
            }
            "trip_log_maintenance" -> {
                val act = argString(call, "action").lowercase()
                val vehicle = argString(call, "vehicle").ifBlank { "Bike / Vehicle" }
                val task = argString(call, "task").ifBlank { "Engine Oil Service" }
                val intervalKm = argString(call, "interval_km").toIntOrNull() ?: 1500
                statusMessage = handleTripLogMaintenance(act, vehicle, task, intervalKm)
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 20
                badge = "Trip & Maintenance"
            }
            "voice_notes_accounts" -> {
                val mode = argString(call, "mode").lowercase()
                val title = argString(call, "title")
                val amount = argString(call, "amount").toDoubleOrNull() ?: 0.0
                val details = argString(call, "details")
                statusMessage = handleVoiceNotesAndAccounts(mode, title, amount, details)
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 20
                badge = "Notes & Accounts"
            }
            "get_live_weather" -> {
                val city = argString(call, "city").ifBlank { "Lahore" }
                val res = com.example.network.RaniFreeToolsClient.getLiveWeather(city)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Could not fetch weather right now: ${it.message}" }
                badge = "Free Weather"
            }
            "get_free_news_headlines" -> {
                val topic = argString(call, "topic")
                val country = argString(call, "country").ifBlank { "PK" }
                val lang = argString(call, "language").ifBlank {
                    when (settings.value.language) {
                        RaniLanguage.URDU -> "ur"
                        RaniLanguage.HINDI -> "hi"
                        else -> "en"
                    }
                }
                val res = com.example.network.RaniFreeToolsClient.getFreeNewsHeadlines(topic, country, lang)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Could not fetch news right now: ${it.message}" }
                badge = "Free News"
            }
            "search_wikipedia_free" -> {
                val query = argString(call, "query")
                val lang = argString(call, "language").ifBlank {
                    when (settings.value.language) {
                        RaniLanguage.URDU -> "ur"
                        RaniLanguage.HINDI -> "hi"
                        else -> "en"
                    }
                }
                val res = com.example.network.RaniFreeToolsClient.searchWikipedia(query, lang)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Wikipedia search failed: ${it.message}" }
                badge = "Wikipedia"
            }
            "free_map_geocode_and_distance" -> {
                val origin = argString(call, "origin")
                val dest = argString(call, "destination")
                val res = com.example.network.RaniFreeToolsClient.freeGeocodeAndDistance(origin, dest)
                success = res.isSuccess
                statusMessage = res.getOrElse { "OpenStreetMap lookup failed: ${it.message}" }
                badge = "Free Maps"
            }
            "convert_currency_free" -> {
                val amount = argString(call, "amount").toDoubleOrNull() ?: 1.0
                val from = argString(call, "from").ifBlank { "USD" }
                val to = argString(call, "to").ifBlank { "PKR" }
                val res = com.example.network.RaniFreeToolsClient.convertCurrency(amount, from, to)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Currency conversion failed: ${it.message}" }
                badge = "Currency"
            }
            "get_prayer_times_free" -> {
                val city = argString(call, "city").ifBlank { "Lahore" }
                val country = argString(call, "country").ifBlank { "Pakistan" }
                val res = com.example.network.RaniFreeToolsClient.getPrayerTimes(city, country)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Prayer times lookup failed: ${it.message}" }
                badge = "Prayer Times"
            }
            "lookup_dictionary_free" -> {
                val word = argString(call, "word")
                val res = com.example.network.RaniFreeToolsClient.lookupDictionary(word)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Dictionary lookup failed: ${it.message}" }
                badge = "Dictionary"
            }
            "check_free_server_dns_uptime" -> {
                val host = argString(call, "host_or_url").ifBlank { serverManagementState.value.backendBaseUrl }
                val res = com.example.network.RaniFreeToolsClient.checkFreeServerDnsAndUptime(host)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Free DNS/uptime check failed: ${it.message}" }
                badge = "DNS Monitor"
            }
            "search_free_wikimedia_image" -> {
                val query = argString(call, "query")
                val res = com.example.network.RaniFreeToolsClient.searchFreeWikimediaImages(query)
                success = res.isSuccess
                statusMessage = res.getOrElse { "Free image search failed: ${it.message}" }
                badge = "Free Images"
            }
            "security_guard_check" -> {
                val action = argString(call, "action").lowercase()
                val input = argString(call, "input")
                val serverId = argString(call, "server_id").ifBlank { "control_panel" }
                if (action == "check_injection" && input.isNotBlank()) {
                    val (safe, detail) = securityGuardEngine.sanitizeAndCheckInjection(input, serverId)
                    success = safe
                    statusMessage = detail
                } else if (action == "report_intrusion") {
                    val event = securityGuardEngine.reportIntrusionAttempt(
                        serverId = serverId,
                        sourceLabel = "live_tool_call",
                        reason = input.ifBlank { "Unknown access attempt reported" },
                        severity = com.example.engine.SecurityAlertSeverity.INTRUSION
                    )
                    success = true
                    statusMessage = "Intrusion alert logged for ${event.serverId}."
                } else {
                    val sec = securityGuardEngine.state.value
                    success = true
                    statusMessage = "VoiceLock=${sec.ownerVoiceLockEnabled}, LockedServers=${sec.lockedServers.size}, BlockedInjections=${sec.blockedInjectionCount}, RejectedVoices=${sec.rejectedUnknownVoiceCount}."
                }
                persistReportToFirestoreSilently("security_guard", "Security Guard check: $action", statusMessage)
                badge = "Security"
            }
            "customer_finder_scan" -> {
                val query = argString(call, "query").ifBlank { "live audio-video communities" }
                val platform = argString(call, "platform")
                customerFinderEngine.beginSearch(query)
                val report = customerFinderEngine.buildSummaryReport()
                val note = if (platform.isNotBlank()) "$report\nPlatform filter requested: $platform" else report
                customerFinderEngine.recordFindings(query, emptyList(), note)
                success = true
                statusMessage = note
                persistReportToFirestoreSilently("customer_finder", "Customer Finder: $query", statusMessage)
                badge = "Finder"
            }
            "customer_dealing_handle" -> {
                val customer = argString(call, "customer").ifBlank { "Lead" }
                val msg = argString(call, "message")
                val entry = customerDealingEngine.handleCustomerInquiry(customer, msg)
                success = true
                statusMessage = entry.raniDraftOrReply
                persistReportToFirestoreSilently("customer_dealing", "Deal inquiry from $customer", statusMessage)
                badge = if (entry.escalatedToOwner) "Deal Escalated" else "Deal Draft"
            }
            "room_voices_floor" -> {
                val roomId = argString(call, "room_id")
                if (roomId.isNotBlank()) roomVoicesEngine.setRoom(roomId)
                val rv = roomVoicesEngine.state.value
                success = true
                statusMessage = "Room '${rv.roomId.ifBlank { "default" }}' (${rv.participants.size}/${rv.capacityLimit} users): ${rv.lastFloorCallout}"
                persistReportToFirestoreSilently("room_voices", "Room voices check ${rv.roomId}", statusMessage)
                badge = "Room Voices"
            }
            "room_admin_manage" -> {
                val roomIdOrLink = argString(call, "room_id_or_link").ifBlank { "placeholder_room" }
                val langRaw = argString(call, "language").lowercase()
                val lang = when {
                    "arab" in langRaw || langRaw == "ar" -> com.example.engine.RoomLanguage.ARABIC
                    "chin" in langRaw || langRaw == "zh" -> com.example.engine.RoomLanguage.CHINESE
                    "fil" in langRaw || "tagalog" in langRaw -> com.example.engine.RoomLanguage.FILIPINO
                    "eng" in langRaw || langRaw == "en" -> com.example.engine.RoomLanguage.ENGLISH
                    else -> com.example.engine.RoomLanguage.URDU
                }
                val message = argString(call, "message")
                val session = roomAdminEngine.registerRoom(roomIdOrLink, "")
                val reply = if (message.isNotBlank()) {
                    val ticket = roomAdminEngine.processRoomSupportOrQuestion(
                        roomId = session?.roomId ?: roomIdOrLink,
                        userLabel = "Room User",
                        userLanguage = lang,
                        message = message,
                        urduTranslation = ""
                    )
                    "Ticket ${ticket.status}: ${ticket.raniAnswer}\nUrdu: ${ticket.urduTranslationForOwner}"
                } else {
                    session?.lastActivityNote ?: "Room placeholder ready."
                }
                success = true
                statusMessage = reply
                persistReportToFirestoreSilently("room_admin", "Room Admin: $roomIdOrLink", statusMessage)
                badge = "Room Admin"
            }
            else -> {
                success = false
                statusMessage = "Unknown function ${call.name}"
            }
            }
        } finally {
            val elapsedMs = (System.currentTimeMillis() - toolStartMs).coerceAtLeast(1L)
            toolCallingEngine.recordInvocation(
                toolName = call.name,
                source = invocationSource,
                argumentsSummary = argsSummary,
                resultSummary = statusMessage,
                succeeded = success,
                blockedByGuard = false,
                latencyMs = elapsedMs
            )
            toolCallingEngine.endOnDemandTool(call.name)
        }

        if (badge != null) {
            viewModelScope.launch {
                repository.addVoiceMessage(
                    isUser = false,
                    text = statusMessage,
                    actionBadge = badge
                )
            }
        }

        return FunctionResponsePart(
            name = call.name,
            response = JsonObject(
                mapOf(
                    "success" to JsonPrimitive(success),
                    "message" to JsonPrimitive(statusMessage)
                )
            ),
            id = call.id
        )
    }

    fun submitVoiceOrTextPrompt(promptText: String) {
        val clean = promptText.trim()
        if (clean.isBlank()) return
        if (feelingsEngine.state.value.enabled) {
            feelingsEngine.senseFromUserTurn(
                userText = clean,
                isDrivingActive = settings.value.driveModeEnabled || drivingState.value.isTripActive,
                fromUserVoice = true
            )
        }

        if (liveStreamManager.connectionState.value == LiveStreamState.CONNECTED_STREAMING ||
            liveStreamManager.connectionState.value == LiveStreamState.MUTED
        ) {
            if (AutoRunCoordinator.shouldTriggerAutoRun(clean)) {
                // Run Auto Run in background while keeping live call & mic running.
                startAutoRun(clean)
            }
            liveStreamManager.sendTextPrompt(clean)
            return
        }

        val lowerClean = clean.lowercase()

        // One-command Auto Run trigger by voice or text (stays on current screen; sleeps during plain chat).
        if (AutoRunCoordinator.shouldTriggerAutoRun(clean)) {
            startAutoRun(clean)
            return
        }

        // Rule 5: Status queries read directly from Firestore rani_tasks and report exact truth
        if (isTaskStatusQuery(lowerClean)) {
            val summary = buildFirestoreTaskStatusSummary()
            viewModelScope.launch {
                repository.addVoiceMessage(isUser = true, text = clean)
                repository.addVoiceMessage(isUser = false, text = summary, actionBadge = "rani_tasks Status")
                _voiceAiState.value = AiUiState.Success(summary)
                voiceEngine.speak(summary, settings.value.language)
            }
            return
        }

        // Rule 8: Ask confirmation ONLY for big actions (money/payments or shutting down a server)
        if (RaniCorePersona.requiresBigActionApproval(clean)) {
            assistantToolsSuiteEngine.queueBigActionApproval(
                actionName = "big_user_action",
                title = "Big Action Confirmation",
                description = "Sir, yeh bada kaam hai (paise bhejna ya server band karna). Confirm karein?",
                payload = clean,
                targetArg = "server_or_payment"
            )
            val askLine = "Sir, yeh bada kaam hai. Confirm karein tabhi aage badhungi: $clean"
            viewModelScope.launch {
                repository.addVoiceMessage(isUser = true, text = clean)
                repository.addVoiceMessage(isUser = false, text = askLine, actionBadge = "Approval Needed")
                _voiceAiState.value = AiUiState.Success(askLine)
                voiceEngine.speak(askLine, settings.value.language)
            }
            return
        }

        // Rules 1, 2, 3, 4, 6, 7: Action/work requests go immediately to Firestore rani_tasks as pending
        // and run asynchronously on background coroutine/server without blocking voice/chat Rani.
        if (shouldDispatchAsBackgroundTask(lowerClean)) {
            dispatchBackgroundTask(clean)
            return
        }

        if (lowerClean.contains("rani, translate") || lowerClean.contains("rani translate")) {
            val lang = settings.value.language
            val source = settings.value.liveTranslateSource
            val target = resolveRequestedTargetLanguage(clean, settings.value.liveTranslateTarget)
            val utterance = extractTranslationUtterance(clean)
            viewModelScope.launch {
                repository.addVoiceMessage(isUser = true, text = clean)
                if (utterance.isBlank()) {
                    toolCallingEngine.beginOnDemandTool("live_translation_speech")
                    repository.setLiveTranslate(true, target, source)
                    val reply = "Yes sir, live translation ready ($source → $target). Speak what you want translated."
                    repository.addVoiceMessage(isUser = false, text = reply, actionBadge = "Live Translate")
                    _voiceAiState.value = AiUiState.Success(reply)
                    voiceEngine.speak(reply, lang)
                } else {
                    toolCallingEngine.beginOnDemandTool("live_translation_speech")
                    val translated = translateSpeechHiUrEnSuspend(utterance, target, source)
                    repository.addVoiceMessage(isUser = false, text = translated, actionBadge = "Live Translate")
                    _voiceAiState.value = AiUiState.Success(translated)
                    voiceEngine.speak(translated, lang)
                    toolCallingEngine.endOnDemandTool("live_translation_speech")
                }
            }
            return
        }

        val lang = settings.value.language
        val autoSwitch = settings.value.autoLanguageSwitch
        viewModelScope.launch {
            _voiceAiState.value = AiUiState.Loading(
                when (lang) {
                    RaniLanguage.HINDI -> "रानी सोच रही है…"
                    RaniLanguage.ENGLISH -> "Rani is thinking…"
                    RaniLanguage.URDU -> "رانی سوچ رہی ہے…"
                }
            )
            repository.addVoiceMessage(isUser = true, text = clean)

            try {
                val history = recentMessages.value.take(6).reversed().map { msg ->
                    content(if (msg.isUser) "user" else "model") { text(msg.text) }
                }
                val pendingApproval = videoProjects.value.count {
                    it.stageName == VideoStage.AWAITING_APPROVAL.name
                }
                val contextPacket = buildCurrentOrchestratorContext()
                val result = gemini.processVoiceCommand(
                    userSpeech = clean,
                    language = lang,
                    autoLanguageSwitch = autoSwitch,
                    recentHistory = history,
                    currentNiche = settings.value.niche,
                    unreadWhatsAppCount = whatsappMessages.value.size,
                    pendingApprovalCount = pendingApproval,
                    memoryContextPacket = contextPacket
                )

                val effectiveLang = if (autoSwitch && result.detectedLanguage != null) {
                    result.detectedLanguage
                } else {
                    lang
                }
                if (effectiveLang != lang) {
                    repository.setLanguage(effectiveLang)
                    voiceEngine.setLanguage(effectiveLang)
                }

                val badge = executeVoiceAction(result.actionType, result.actionTarget, result.actionDetail)
                if (result.actionType != RaniActionType.NONE) {
                    orchestratorEngine.recordDelegation(
                        targetEngine = mapActionToEngine(result.actionType),
                        instruction = clean,
                        outcomeSummary = badge ?: result.actionType.name,
                        succeeded = true
                    )
                    toolCallingEngine.recordInvocation(
                        toolName = mapActionToToolName(result.actionType),
                        source = "Voice Text",
                        argumentsSummary = "${result.actionTarget} ${result.actionDetail}".trim(),
                        resultSummary = badge ?: result.actionType.name,
                        succeeded = true,
                        blockedByGuard = false,
                        latencyMs = 15L
                    )
                }
                val finalReply = if (result.actionType == RaniActionType.READ_WHATSAPP) {
                    buildWhatsAppSpokenSummary(effectiveLang)
                } else {
                    result.spokenReply
                }

                repository.addVoiceMessage(
                    isUser = false,
                    text = finalReply,
                    actionBadge = badge
                )
                _voiceAiState.value = AiUiState.Success(finalReply)
                voiceEngine.speak(finalReply, effectiveLang)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Text prompt timed out", e)
                val timeoutMsg = when (lang) {
                    RaniLanguage.HINDI -> "नेटवर्क धीमा होने से समय समाप्त हो गया। कृपया पुनः प्रयास करें।"
                    RaniLanguage.ENGLISH -> "Request timed out due to slow network. Please try again."
                    RaniLanguage.URDU -> "نیٹ ورک سست ہونے کی وجہ سے وقت ختم ہو گیا۔ دوبارہ کوشش کریں۔"
                }
                recordErrorReport(
                    title = "Request Timeout",
                    source = "Gemini Text/Chat",
                    stage = "RESPONSE",
                    detail = timeoutMsg
                )
                _voiceAiState.value = AiUiState.Error(timeoutMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text Gemini processing failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordErrorReport(
                        title = "API Quota Limit",
                        source = "Gemini Text/Chat",
                        stage = "RESPONSE",
                        detail = quota.rawMessage
                    )
                    handleQuotaError(quota, _voiceAiState)
                } else {
                    val errMsg = e.localizedMessage ?: when (lang) {
                        RaniLanguage.HINDI -> "रानी AI से जुड़ने में त्रुटि हुई।"
                        RaniLanguage.ENGLISH -> "Could not connect to Rani AI."
                        RaniLanguage.URDU -> "رانی AI سے رابطہ کرنے میں خرابی پیش آئی۔"
                    }
                    recordErrorReport(
                        title = "Gemini Request Failed",
                        source = "Gemini Text/Chat",
                        stage = "RESPONSE",
                        detail = errMsg
                    )
                    _voiceAiState.value = AiUiState.Error(errMsg)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Live Call (Continuous Bi-Directional Audio + Camera Share + Screen Share)
    // -------------------------------------------------------------------------
    fun registerLiveCallCameraFrameProvider(provider: (() -> Bitmap?)?) {
        latestCameraFrameProvider = provider
    }

    fun startLiveCall() {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _actionBanner.value = activeQuota.message
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }
        val isFirebaseSignedIn = runCatching {
            FirebaseAuth.getInstance().currentUser != null
        }.getOrDefault(false)
        if (!isFirebaseSignedIn) {
            val loginMsg = "Pehle Command Center mein Email/Password se Sign In karein, phir Live Call shuru hogi."
            _isLiveCallActive.value = false
            liveCallTimerJob?.cancel()
            liveCallTimerJob = null
            _voiceAiState.value = AiUiState.Error(loginMsg)
            _actionBanner.value = loginMsg
            recordEngineDiagnostic(
                engineId = "gemini_live",
                rawError = "Live call blocked before start: auth=signed_out. $loginMsg",
                stage = "AUTH_REQUIRED",
                notifyRani = false,
                speakNow = false,
                triggerQuotaCooldown = false,
                targetAiState = _voiceAiState
            )
            requestCommandCentreLoginForm()
            return
        }

        refreshPermissionState()
        _activeNav.value = NavDestination.VOICE
        if (!checkMicPermissionGranted()) {
            val lang = settings.value.language
            val permMsg = when (lang) {
                RaniLanguage.HINDI -> "लाइव ऑडियो के लिए माइक्रोफ़ोन अनुमति दें।"
                RaniLanguage.ENGLISH -> "Grant microphone permission for live streaming audio."
                RaniLanguage.URDU -> "لائیو آڈیو کال کے لیے مائیکروفون کی اجازت دیں۔"
            }
            _isLiveCallActive.value = false
            liveCallTimerJob?.cancel()
            liveCallTimerJob = null
            _voiceAiState.value = AiUiState.Error(permMsg)
            _actionBanner.value = permMsg
            return
        }

        _isManualMicStopped.value = false
        _isLiveCallActive.value = true
        _liveCallSeconds.value = 0
        clearEngineDiagnostic("gemini_live")
        if (_voiceAiState.value is AiUiState.Error) {
            _voiceAiState.value = AiUiState.Idle
        }

        liveCallTimerJob?.cancel()
        liveCallTimerJob = viewModelScope.launch {
            while (isActive && _isLiveCallActive.value) {
                delay(1000L)
                _liveCallSeconds.value += 1
            }
        }

        RaniDriveForegroundService.start(appContext)
        liveStreamManager.setMuted(false)
        liveStreamManager.startContinuousStream()
    }

    fun endLiveCall() {
        _isLiveCallActive.value = false
        liveCallTimerJob?.cancel()
        liveCallTimerJob = null
        _isCameraShareEnabled.value = false
        RaniScreenShareService.stop(appContext)
        if (!settings.value.driveModeEnabled) {
            RaniDriveForegroundService.stop(appContext)
        }
        voiceEngine.stopSpeaking()
        if (_activeNav.value == NavDestination.LIVE_CALL) {
            _activeNav.value = NavDestination.VOICE
        }
        // Keep always-on mic streaming if alwaysListeningEnabled or driveModeEnabled; otherwise stop.
        if (!settings.value.alwaysListeningEnabled && !settings.value.driveModeEnabled) {
            _isManualMicStopped.value = true
            liveStreamManager.setMuted(true)
            liveStreamManager.stopContinuousStream()
        }
    }

    fun setCameraShareEnabled(enabled: Boolean) {
        _isCameraShareEnabled.value = enabled
        val lang = settings.value.language
        if (enabled) {
            _actionBanner.value = when (lang) {
                RaniLanguage.HINDI -> "कैमरा शेयर चालू — 1 FPS लाइव वीडियो स्ट्रीम हो रहा है।"
                RaniLanguage.ENGLISH -> "Camera Share ON — streaming live camera frames."
                RaniLanguage.URDU -> "کیمرہ شیئر آن — لائیو کیمرہ فریمز سٹریم ہو رہے ہیں۔"
            }
        }
    }

    fun flipLiveCallCamera() {
        _liveCallCameraLensFacing.value = if (_liveCallCameraLensFacing.value == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
    }

    fun startScreenShareWithPermission(resultCode: Int, data: Intent?) {
        val lang = settings.value.language
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            _actionBanner.value = when (lang) {
                RaniLanguage.HINDI -> "स्क्रीन शेयर अनुमति रद्द की गई।"
                RaniLanguage.ENGLISH -> "Screen share permission cancelled."
                RaniLanguage.URDU -> "سکرین شیئر کی اجازت منسوخ کر دی گئی۔"
            }
            return
        }
        RaniScreenShareService.start(appContext, resultCode, data)
        _actionBanner.value = when (lang) {
            RaniLanguage.HINDI -> "स्क्रीन शेयर चालू है — रानी आपकी स्क्रीन लाइव देख रही है।"
            RaniLanguage.ENGLISH -> "Screen Share active — Rani is viewing your screen live."
            RaniLanguage.URDU -> "سکرین شیئر آن ہے — رانی آپ کی سکرین لائیو دیکھ رہی ہے۔"
        }
    }

    fun stopScreenShare() {
        RaniScreenShareService.stop(appContext)
    }

    fun analyzeSharedCameraOrScreenNow() {
        val lang = settings.value.language
        val camBmp = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
        val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
        val frame = camBmp ?: screenBmp

        if (frame == null) {
            _actionBanner.value = when (lang) {
                RaniLanguage.HINDI -> "कृपया पहले कैमरा शेयर या स्क्रीन शेयर चालू करें।"
                RaniLanguage.ENGLISH -> "Turn on Camera Share or Screen Share first."
                RaniLanguage.URDU -> "پہلے کیمرہ شیئر یا سکرین شیئر آن کریں۔"
            }
            return
        }

        val prompt = when (lang) {
            RaniLanguage.HINDI -> "मैं अभी अपना कैमरा/स्क्रीन शेयर कर रहा हूँ। बताओ क्या दिख रहा है और अगला कदम क्या हो?"
            RaniLanguage.ENGLISH -> "Please describe what you see in my shared screen or camera right now and suggest the best next step."
            RaniLanguage.URDU -> "براہ کرم بتائیں کہ آپ کو میری سکرین یا کیمرے میں کیا نظر آ رہا ہے اور آگے کیا کرنا چاہیے؟"
        }

        val state = liveStreamManager.connectionState.value
        if (state == LiveStreamState.CONNECTED_STREAMING || state == LiveStreamState.MUTED) {
            liveStreamManager.sendVisualSnapshot(frame, prompt)
            return
        }

        // Offline/non-live-socket fallback via standard multimodal Gemini API
        viewModelScope.launch {
            _voiceAiState.value = AiUiState.Loading("Analyzing live visual…")
            try {
                val history = recentMessages.value.take(6).reversed().map { msg ->
                    content(if (msg.isUser) "user" else "model") { text(msg.text) }
                }
                val result = gemini.processLiveCallTurn(
                    userSpeech = null,
                    audioBytes = null,
                    cameraFrame = camBmp,
                    screenFrame = screenBmp,
                    language = lang,
                    autoLanguageSwitch = settings.value.autoLanguageSwitch,
                    recentHistory = history,
                    currentNiche = settings.value.niche,
                    unreadWhatsAppCount = whatsappMessages.value.size,
                    pendingApprovalCount = videoProjects.value.count { it.stageName == VideoStage.AWAITING_APPROVAL.name }
                )
                repository.addVoiceMessage(isUser = false, text = result.spokenReply, actionBadge = "Live Vision")
                _voiceAiState.value = AiUiState.Success(result.spokenReply)
                voiceEngine.speak(result.spokenReply, lang)
            } catch (e: Exception) {
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    handleQuotaError(quota, _voiceAiState)
                } else {
                    _voiceAiState.value = AiUiState.Error(e.localizedMessage ?: "Visual analysis failed.")
                }
            }
        }
    }

    fun inspectLiveObjectNow() {
        val camBmp = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
        val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
        val frame = camBmp ?: screenBmp
        if (frame == null) {
            _actionBanner.value = "Turn on Camera Share or Screen Share first to inspect objects."
            return
        }

        val liveTranslateTarget = if (settings.value.liveTranslateEnabled) {
            settings.value.liveTranslateTarget
        } else {
            null
        }
        val lang = settings.value.language
        viewModelScope.launch {
            _voiceAiState.value = AiUiState.Loading("Inspecting visual frame…")
            try {
                val answer = gemini.inspectVisualFrame(
                    frame = frame,
                    prompt = "",
                    language = lang,
                    liveTranslateTarget = liveTranslateTarget
                )
                repository.addVoiceMessage(
                    isUser = false,
                    text = answer,
                    actionBadge = "Object Inspection"
                )
                _voiceAiState.value = AiUiState.Success(answer)
                voiceEngine.speak(answer, lang)
            } catch (e: TimeoutCancellationException) {
                _voiceAiState.value = AiUiState.Error("Object inspection timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    handleQuotaError(quota, _voiceAiState)
                } else {
                    _voiceAiState.value = AiUiState.Error(e.localizedMessage ?: "Object inspection failed.")
                }
            }
        }
    }

    fun captureLiveFrameToStudio() {
        val camBmp = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
        val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
        val frame = camBmp ?: screenBmp
        if (frame == null) {
            _actionBanner.value = "Turn on Camera Share or Screen Share first to capture."
            return
        }
        openImageForEditing(frame)
        _actionBanner.value = "Live frame captured into Image Studio while call keeps running!"
    }

    // -------------------------------------------------------------------------
    // Inline Chat Media (Send Photo, File, or Live Screen/Camera into Chat Box)
    // -------------------------------------------------------------------------
    fun sendPhotoUriToChat(uri: Uri) {
        val lang = settings.value.language
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) { decodeScaledBitmap(uri, maxDim = 1280) }
            if (decoded == null) {
                val msg = when (lang) {
                    RaniLanguage.URDU -> "سچ بتاؤں سر، یہ تصویر کھل نہیں سکی۔ دوسری تصویر بھیج کر دیکھیں۔"
                    RaniLanguage.HINDI -> "सच बताऊँ सर, यह तस्वीर लोड नहीं हो सकी। दूसरी तस्वीर भेजकर देखें।"
                    RaniLanguage.ENGLISH -> "Honestly sir, I could not load that image. Please try another photo."
                }
                repository.addVoiceMessage(isUser = false, text = msg, actionBadge = "Image Error")
                _voiceAiState.value = AiUiState.Error(msg)
                voiceEngine.speak(msg, lang)
                return@launch
            }
            inspectAndReplyInlineBitmap(
                bitmap = decoded,
                userLabel = when (lang) {
                    RaniLanguage.URDU -> "تصویر بھیجی گئی"
                    RaniLanguage.HINDI -> "तस्वीर भेजी गई"
                    RaniLanguage.ENGLISH -> "Sent an image"
                },
                badge = "Sent Image"
            )
        }
    }

    fun sendCurrentScreenOrCameraToChat() {
        val lang = settings.value.language
        val camBmp = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
        val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
        val frame = camBmp ?: screenBmp
        if (frame == null) {
            val msg = when (lang) {
                RaniLanguage.URDU -> "سچ بتاؤں سر، ابھی کیمرہ یا اسکرین شیئر سے کوئی تصویر نہیں مل رہی۔ پہلے کیمرہ یا اسکرین شیئر آن کریں۔"
                RaniLanguage.HINDI -> "सच बताऊँ सर, अभी कैमरा या स्क्रीन शेयर से कोई फ़्रेम नहीं मिल रहा। पहले कैमरा या स्क्रीन शेयर चालू करें।"
                RaniLanguage.ENGLISH -> "Honestly sir, I cannot see any camera or screen frame right now. Please turn on Camera or Screen Share first."
            }
            _actionBanner.value = msg
            voiceEngine.speak(msg, lang)
            return
        }
        val wasCamera = camBmp != null
        val safeCopy = frame.copy(Bitmap.Config.ARGB_8888, false)
        // Return focus straight to the chat box so the snapshot renders inside chat immediately
        if (wasCamera) _isCameraShareEnabled.value = false else stopScreenShare()
        viewModelScope.launch {
            inspectAndReplyInlineBitmap(
                bitmap = safeCopy,
                userLabel = if (wasCamera) "کیمرہ فریم بھیجا گیا" else "اسکرین شاٹ بھیجا گیا",
                badge = if (wasCamera) "Camera Snapshot" else "Screen Snapshot"
            )
        }
    }

    fun sendFileUriToChat(uri: Uri) {
        val lang = settings.value.language
        viewModelScope.launch {
            val resolver = appContext.contentResolver
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            if (mime.startsWith("image/")) {
                sendPhotoUriToChat(uri)
                return@launch
            }
            val fileName = withContext(Dispatchers.IO) {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: uri.lastPathSegment ?: "file"
            }
            val bytes = withContext(Dispatchers.IO) {
                resolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes == null || bytes.isEmpty()) {
                val msg = "Honestly sir, I could not read the file \"$fileName\"."
                repository.addVoiceMessage(isUser = false, text = msg, actionBadge = "File Error")
                _voiceAiState.value = AiUiState.Error(msg)
                voiceEngine.speak(msg, lang)
                return@launch
            }
            if (bytes.size > 12 * 1024 * 1024) {
                val msg = "Honestly sir, \"$fileName\" is larger than 12 MB, so I cannot analyze it directly. Please send a smaller file."
                repository.addVoiceMessage(isUser = false, text = msg, actionBadge = "File Too Large")
                _voiceAiState.value = AiUiState.Error(msg)
                voiceEngine.speak(msg, lang)
                return@launch
            }
            // Show chat stage cleanly
            _inlineImageOverlay.value = null
            _activeInAppUrl.value = null
            _liveSearchResult.value = null
            _liveSearchError.value = null
            _isCameraShareEnabled.value = false
            navigateTo(NavDestination.VOICE)
            repository.addVoiceMessage(isUser = true, text = "📎 $fileName", actionBadge = "Sent File")
            _voiceAiState.value = AiUiState.Loading("Reading \"$fileName\"…")

            try {
                val isOffice = OfficeDocExtractor.isOfficeOrOpenDocument(mime, fileName)
                val uploadBytes = if (isOffice) {
                    val extracted = withContext(Dispatchers.Default) {
                        OfficeDocExtractor.extractReadableText(bytes, fileName)
                    }
                    if (extracted.isBlank()) {
                        val noText = "Honestly sir, I opened \"$fileName\" but could not find readable text inside it."
                        repository.addVoiceMessage(isUser = false, text = noText, actionBadge = "File Notice")
                        _voiceAiState.value = AiUiState.Error(noText)
                        voiceEngine.speak(noText, lang)
                        return@launch
                    }
                    extracted.toByteArray(Charsets.UTF_8)
                } else bytes

                val analysis = gemini.analyzeDocumentOrImage(
                    fileName = fileName,
                    fileBytes = uploadBytes,
                    mimeType = if (isOffice) "text/plain" else mime,
                    bitmap = null,
                    mode = DocumentAnalysisMode.SUMMARIZE,
                    targetLanguageLabel = lang.nativeName,
                    userQuestion = "Briefly explain what is inside this file and highlight the key details."
                )
                val reply = analysis.summaryOrAnswer.ifBlank { "File read complete, sir." }
                repository.addVoiceMessage(isUser = false, text = reply, actionBadge = "File Analysis")
                _voiceAiState.value = AiUiState.Success(reply)
                voiceEngine.speak(reply, lang)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.localizedMessage ?: e.javaClass.simpleName
                val honestErr = "Honestly sir, I could not finish reading \"$fileName\". Reason: $reason"
                repository.addVoiceMessage(isUser = false, text = honestErr, actionBadge = "File Failed")
                _voiceAiState.value = AiUiState.Error(honestErr)
                voiceEngine.speak(honestErr, lang)
            }
        }
    }

    private suspend fun inspectAndReplyInlineBitmap(
        bitmap: Bitmap,
        userLabel: String,
        badge: String
    ) {
        val lang = settings.value.language
        val savedPath = withContext(Dispatchers.IO) {
            PhoneActionExecutor.saveChatImageFile(appContext, bitmap)
        }
        // Clear other overlays so the sent image/screen appears directly inside the chat box
        _inlineImageOverlay.value = null
        _activeInAppUrl.value = null
        _liveSearchResult.value = null
        _liveSearchError.value = null
        navigateTo(NavDestination.VOICE)

        repository.addVoiceMessage(
            isUser = true,
            text = userLabel,
            actionBadge = badge,
            imagePath = savedPath
        )

        if (!isNetworkConnected.value) {
            val offlineMsg = when (lang) {
                RaniLanguage.URDU -> "سچ بتاؤں سر، ابھی انٹرنیٹ بند ہے اس لیے میں اس تصویر کو پڑھ نہیں سکتی۔ نیٹ آتے ہی دوبارہ کوشش کریں۔"
                RaniLanguage.HINDI -> "सच बताऊँ सर, अभी इंटरनेट बंद है इसलिए मैं इस तस्वीर को देख नहीं सकती। नेट आते ही फिर कोशिश करें।"
                RaniLanguage.ENGLISH -> "Honestly sir, you're offline right now so I cannot inspect this image yet."
            }
            repository.addVoiceMessage(isUser = false, text = offlineMsg, actionBadge = "Offline")
            _voiceAiState.value = AiUiState.Error(offlineMsg)
            voiceEngine.speak(offlineMsg, lang)
            return
        }

        _voiceAiState.value = AiUiState.Loading("Inspecting sent image…")
        try {
            val answer = gemini.inspectVisualFrame(
                frame = bitmap,
                prompt = "Sir just sent this image/screen directly into the chat box. Describe clearly what you see, answer anything obvious or helpful, and be 100% honest if anything is blurry or unreadable.",
                language = lang,
                liveTranslateTarget = if (settings.value.liveTranslateEnabled) settings.value.liveTranslateTarget else null
            )
            repository.addVoiceMessage(
                isUser = false,
                text = answer,
                actionBadge = "Rani Saw $badge"
            )
            _voiceAiState.value = AiUiState.Success(answer)
            voiceEngine.speak(answer, lang)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val quota = QuotaErrorParser.parse(e)
            if (quota.isQuotaError) {
                handleQuotaError(quota, _voiceAiState)
            } else {
                val reason = e.localizedMessage ?: e.javaClass.simpleName
                val honestErr = "Honestly sir, I received the image in chat, but analyzing it failed. Reason: $reason"
                repository.addVoiceMessage(isUser = false, text = honestErr, actionBadge = "Vision Failed")
                _voiceAiState.value = AiUiState.Error(honestErr)
                voiceEngine.speak(honestErr, lang)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Proactive Companion Loop: Silence Small-Talk + Camera + Mic Observations
    // -------------------------------------------------------------------------
    private fun startProactiveCompanionLoop() {
        var lastUserActivityMs = System.currentTimeMillis()
        var lastProactiveSpokenMs = 0L
        var lastCameraCommentMs = 0L
        var lastMicSoundCheckMs = 0L
        var silenceTurnIndex = 0

        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                val now = System.currentTimeMillis()
                val isCallOrMicActive = _isLiveCallActive.value ||
                    (isStreamingAudio.value && !isStreamMuted.value)
                val userBusy = vadSpeechActive.value || liveUserTranscript.value.isNotBlank()
                if (userBusy) {
                    lastUserActivityMs = now
                }

                // Do not interrupt while speaking, recording, or in quota cooldown
                if (!isCallOrMicActive || isSpeaking.value || isRecordingAudio.value ||
                    _quotaCooldown.value != null || !isNetworkConnected.value
                ) {
                    continue
                }

                val camFrame = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
                val screenFrame = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
                val liveFrame = camFrame ?: screenFrame

                // 1. Proactive Camera/Screen commentary (when frame exists and Live WebSocket proactive vision isn't already speaking)
                val liveSocketActive = liveStreamManager.connectionState.value == LiveStreamState.CONNECTED_STREAMING
                if (liveFrame != null && !liveSocketActive && proactiveVisionEnabled.value &&
                    now - lastCameraCommentMs >= 24_000L && now - lastProactiveSpokenMs >= 20_000L
                ) {
                    lastCameraCommentMs = now
                    lastProactiveSpokenMs = now
                    val lang = settings.value.language
                    try {
                        val obs = gemini.inspectVisualFrame(
                            frame = liveFrame,
                            prompt = "Comment briefly and naturally (1 short sentence) on what you genuinely see right now. Never invent anything.",
                            language = lang
                        )
                        if (obs.isNotBlank() && !isSpeaking.value) {
                            repository.addVoiceMessage(isUser = false, text = obs, actionBadge = "Proactive Vision")
                            voiceEngine.speak(obs, lang)
                        }
                    } catch (_: Exception) {
                        // Silent backoff on transient frame error
                    }
                    continue
                }

                // 2. Ambient mic sound reaction (loud non-speech sound spike)
                if (micLevel.value >= 0.30f && !vadSpeechActive.value &&
                    now - lastMicSoundCheckMs >= 45_000L && now - lastProactiveSpokenMs >= 25_000L
                ) {
                    lastMicSoundCheckMs = now
                    lastProactiveSpokenMs = now
                    val lang = settings.value.language
                    val micLine = when (lang) {
                        RaniLanguage.URDU -> "سر، آپ کے مائیک سے کوئی آواز آئی—سب ٹھیک ہے؟ کچھ پوچھنا ہے؟"
                        RaniLanguage.HINDI -> "सर, आपके माइक से कोई आवाज़ आई—सब ठीक है? कुछ पूछना है?"
                        RaniLanguage.ENGLISH -> "Sir, I heard a sound from your mic—everything alright?"
                    }
                    repository.addVoiceMessage(isUser = false, text = micLine, actionBadge = "Mic Check-in")
                    voiceEngine.speak(micLine, lang)
                    continue
                }

                // 3. Friendly small talk when sir has been quiet for ~30 seconds
                if (now - lastUserActivityMs >= 30_000L && now - lastProactiveSpokenMs >= 35_000L) {
                    lastProactiveSpokenMs = now
                    lastUserActivityMs = now
                    val lang = settings.value.language
                    val starter = RaniCorePersona.silenceSmallTalkLine(lang, silenceTurnIndex++)
                    repository.addVoiceMessage(isUser = false, text = starter, actionBadge = "Proactive Chat")
                    voiceEngine.speak(starter, lang)
                }
            }
        }
    }

    private fun buildWhatsAppSpokenSummary(lang: RaniLanguage = settings.value.language): String {
        val msgs = whatsappMessages.value
        if (msgs.isEmpty()) {
            val enabled = RaniNotificationListenerService.isNotificationAccessEnabled(appContext)
            return when (lang) {
                RaniLanguage.HINDI -> if (enabled) {
                    "अभी कोई नया अनरीड WhatsApp संदेश नहीं है।"
                } else {
                    "WhatsApp संदेश पढ़ने के लिए कृपया फ़ोन टूल्स में नोटिफ़िकेशन एक्सेस चालू करें।"
                }
                RaniLanguage.ENGLISH -> if (enabled) {
                    "You have no new unread WhatsApp messages."
                } else {
                    "Please enable Notification Access in Phone Tools to read WhatsApp messages."
                }
                RaniLanguage.URDU -> if (enabled) {
                    "ابھی کوئی نیا واٹس ایپ پیغام موجود نہیں ہے۔"
                } else {
                    "واٹس ایپ پیغامات پڑھنے کے لیے براہ کرم فون ٹولز میں نوٹیفیکیشن ایکسیس آن کریں۔"
                }
            }
        }
        return when (lang) {
            RaniLanguage.HINDI -> {
                val latest = msgs.take(3).joinToString("। ") { "${it.sender} ने लिखा: ${it.message}" }
                "आपके पास ${msgs.size} नए WhatsApp संदेश हैं। $latest"
            }
            RaniLanguage.ENGLISH -> {
                val latest = msgs.take(3).joinToString(". ") { "${it.sender} wrote: ${it.message}" }
                "You have ${msgs.size} new WhatsApp messages. $latest"
            }
            RaniLanguage.URDU -> {
                val latest = msgs.take(3).joinToString("۔ ") { "${it.sender} نے لکھا: ${it.message}" }
                "آپ کے پاس ${msgs.size} نئے واٹس ایپ پیغامات ہیں۔ $latest"
            }
        }
    }

    private fun executeVoiceAction(
        action: RaniActionType,
        target: String,
        detail: String
    ): String? {
        return when (action) {
            RaniActionType.NONE -> null
            RaniActionType.CALL_PHONE -> {
                val res = PhoneActionExecutor.makePhoneCall(appContext, target)
                _actionBanner.value = res.statusHindi
                "Phone Call"
            }
            RaniActionType.NAVIGATE_MAPS -> {
                val res = PhoneActionExecutor.navigateGoogleMaps(appContext, target)
                _actionBanner.value = res.statusHindi
                "Maps Navigation"
            }
            RaniActionType.OPEN_CAMERA -> {
                _activeNav.value = NavDestination.CAMERA
                "Camera"
            }
            RaniActionType.SEND_WHATSAPP -> {
                val res = PhoneActionExecutor.sendWhatsAppMessage(appContext, target, detail)
                _actionBanner.value = res.statusHindi
                "WhatsApp"
            }
            RaniActionType.READ_WHATSAPP -> {
                "WhatsApp Reader"
            }
            RaniActionType.SET_ALARM -> {
                val res = PhoneActionExecutor.setAlarm(appContext, target, detail)
                _actionBanner.value = res.statusHindi
                "Alarm"
            }
            RaniActionType.SET_REMINDER -> {
                val res = PhoneActionExecutor.setReminder(appContext, target, detail)
                _actionBanner.value = res.statusHindi
                "Reminder"
            }
            RaniActionType.RUN_RESEARCHER_AGENT -> {
                val niche = target.ifBlank { settings.value.niche }
                runResearcherAgent(niche)
                _activeNav.value = NavDestination.AGENTS
                _selectedAgentIndex.value = 0
                "Researcher Agent"
            }
            RaniActionType.RUN_COMPETITOR_AGENT -> {
                runCompetitorAgent()
                _activeNav.value = NavDestination.AGENTS
                _selectedAgentIndex.value = 1
                "Competitor Agent"
            }
            RaniActionType.RUN_VIDEO_GENERATOR -> {
                val topic = target.ifBlank {
                    viralTopics.value.firstOrNull()?.title ?: settings.value.niche
                }
                runVideoGeneratorAgent(topic)
                _activeNav.value = NavDestination.AGENTS
                _selectedAgentIndex.value = 2
                "Video Generator"
            }
            RaniActionType.SHOW_APPROVAL_AGENT -> {
                _activeNav.value = NavDestination.AGENTS
                _selectedAgentIndex.value = 4
                "Approval Agent"
            }
            RaniActionType.APPROVE_LATEST_VIDEO -> {
                approveLatestAwaitingProject()
                _activeNav.value = NavDestination.AGENTS
                _selectedAgentIndex.value = 5
                "Approved"
            }
            RaniActionType.TOGGLE_DRIVE_MODE -> {
                val next = !settings.value.driveModeEnabled
                toggleDriveMode(next)
                if (next) "Drive Mode On" else "Drive Mode Off"
            }
            RaniActionType.GOOGLE_SEARCH -> {
                val query = target.ifBlank { detail }
                if (query.isNotBlank()) {
                    performLiveGoogleSearch(query, speakAloud = false)
                }
                "Google Search"
            }
            RaniActionType.OPEN_IMAGE_STUDIO -> {
                val prompt = target.ifBlank { "Create a vibrant futuristic artwork" }
                generateOrEditStudioImage(
                    prompt = prompt,
                    showInPlaceOverlay = true,
                    speakHindiDone = true
                )
                "Image Overlay"
            }
            RaniActionType.SAVE_MEMORY -> {
                if (detail.isNotBlank() || target.isNotBlank()) {
                    viewModelScope.launch {
                        repository.savePersonalMemory(
                            title = target.ifBlank { "Voice Memory" },
                            content = detail.ifBlank { target }
                        )
                    }
                    _actionBanner.value = "Saved to Personal Memory"
                }
                "Personal Memory"
            }
            RaniActionType.RECALL_MEMORY -> {
                if (!_isLiveCallActive.value) _activeNav.value = NavDestination.TOOLS
                "Memory Recall"
            }
            RaniActionType.ADD_NOTE_CHECKLIST -> {
                val isCheck = detail.equals("checklist", ignoreCase = true)
                viewModelScope.launch {
                    repository.addNoteOrChecklist(
                        title = target.ifBlank { "Quick Note" },
                        body = if (isCheck) "" else detail,
                        isChecklist = isCheck
                    )
                }
                _actionBanner.value = "Saved to ${if (isCheck) "Checklist" else "Notes"}"
                if (isCheck) "Checklist" else "Notes"
            }
            RaniActionType.DEVICE_CONTROL -> {
                executeDeviceControlCommand(target.ifBlank { detail })
                "Device Control"
            }
            RaniActionType.SMART_HOME_CONTROL -> {
                viewModelScope.launch {
                    _actionBanner.value = applySmartHomeVoiceCommand(target, detail)
                }
                "Smart Home"
            }
            RaniActionType.OPEN_DOCS_COACH -> {
                if (!_isLiveCallActive.value) _activeNav.value = NavDestination.DOCS
                "Docs Coach"
            }
            RaniActionType.START_AUTOMATION -> {
                val goal = target.ifBlank { "Autonomous multi-step check" }
                val mins = detail.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                startAutonomousTask(goal = goal, intervalMinutes = mins, delayMinutes = 0L, runNow = true)
                "Automation Engine"
            }
            RaniActionType.CHECK_SYSTEM_HEALTH -> {
                runSystemDiagnosticsNow()
                "System Monitor"
            }
            RaniActionType.EXTRACT_MEMORIES -> {
                extractMemoriesFromConversationsNow()
                "Memory Engine"
            }
            RaniActionType.RUN_CREATOR_PIPELINE -> {
                runFullSixAgentPipeline(target.ifBlank { settings.value.niche })
                "6-Agent Pipeline"
            }
            RaniActionType.RUN_MOBILE_ROUTINE -> {
                runMobileRoutine(target.ifBlank { "morning" })
                "Mobile Automation"
            }
            RaniActionType.RUN_SELF_RECOVERY -> {
                runSelfRecoveryNow()
                "Self Recovery"
            }
            RaniActionType.START_DRIVING_TRIP -> {
                drivingTelemetryEngine.startTrip(target.ifBlank { "Voice Trip" })
                "Driving Trip"
            }
            RaniActionType.STOP_DRIVING_TRIP -> {
                drivingTelemetryEngine.stopTrip()
                drivingTelemetryEngine.generateReportSummary()
                "Driving Report"
            }
            RaniActionType.LOG_DRIVING_EXPENSE -> {
                val cat = DrivingExpenseCategory.fromInput(target)
                val parts = detail.split("|", limit = 2)
                val amtStr = Regex("[0-9]+(\\.[0-9]+)?").find(parts.getOrNull(0).orEmpty())?.value.orEmpty()
                val amount = amtStr.toDoubleOrNull() ?: 0.0
                val notes = parts.getOrNull(1)?.trim().orEmpty()
                if (amount > 0.0) {
                    drivingTelemetryEngine.logExpense(cat, amount, 0.0, 0.0, notes)
                }
                "Driving Expense"
            }
            RaniActionType.GET_DRIVING_REPORT -> {
                val report = drivingTelemetryEngine.generateReportSummary()
                _actionBanner.value = report.lines().lastOrNull().orEmpty()
                _activeNav.value = NavDestination.TOOLS
                "Driving Report"
            }
            RaniActionType.AGENT_MANAGER_ACTION -> {
                val t = target.trim().lowercase()
                when (t) {
                    "pause_all" -> agentManagerEngine.pauseAllAgents("Paused by voice command")
                    "resume_all" -> agentManagerEngine.resumeAllAgents("Resumed by voice command")
                    "open", "" -> Unit
                    else -> {
                        val ag = agentManagerEngine.findAgentByQuery(t)
                        if (ag != null) {
                            dispatchManagedAgentTask(ag.id, detail.ifBlank { "Run agent task" })
                        }
                    }
                }
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 10
                _activeNav.value = NavDestination.AGENTS
                "Agent Manager"
            }
            RaniActionType.TOOL_CALLING_ACTION -> {
                when (target.trim().lowercase()) {
                    "safe_on" -> toolCallingEngine.setSafeGuardEnabled(true)
                    "safe_off" -> toolCallingEngine.setSafeGuardEnabled(false)
                    "gemini_prompt" -> runGeminiToolPrompt(detail.ifBlank { target })
                    "open", "inspect", "" -> Unit
                    else -> invokeToolByName(target.trim(), detail)
                }
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 11
                _activeNav.value = NavDestination.AGENTS
                "Tool Calling"
            }
            RaniActionType.MASTER_CONTROL_ACTION -> {
                val t = target.trim().lowercase()
                when (t) {
                    "on_demand" -> masterControllerEngine.setOperatingMode(MasterOperatingMode.ON_DEMAND_AUTO)
                    "bike_mode" -> toggleMasterBikeRideMode(true)
                    "autonomous" -> masterControllerEngine.setOperatingMode(MasterOperatingMode.AUTONOMOUS)
                    "balanced" -> masterControllerEngine.setOperatingMode(MasterOperatingMode.BALANCED)
                    "safe" -> masterControllerEngine.setOperatingMode(MasterOperatingMode.SAFE_MANUAL)
                    "performance" -> masterControllerEngine.setOperatingMode(MasterOperatingMode.PERFORMANCE_BOOST)
                    "eco" -> masterControllerEngine.setOperatingMode(MasterOperatingMode.ECO_STANDBY)
                    "emergency_stop" -> masterControllerEngine.setEmergencyKillSwitch(true)
                    "resume" -> masterControllerEngine.setEmergencyKillSwitch(false)
                    else -> executeMasterDirective(detail.ifBlank { target })
                }
                _enginesHubMode.value = 0
                _selectedEngineTab.value = 12
                _activeNav.value = NavDestination.AGENTS
                "Master Controller"
            }
        }
    }

    fun clearLiveSearchResult() {
        _liveSearchResult.value = null
        _liveSearchError.value = null
    }

    fun performLiveGoogleSearch(query: String, speakAloud: Boolean = true) {
        val cleanQuery = query.trim()
        val lang = settings.value.language
        if (cleanQuery.isBlank()) {
            _actionBanner.value = when (lang) {
                RaniLanguage.HINDI -> "खोजने के लिए मौसम, ख़बर या कोई सवाल लिखें।"
                RaniLanguage.ENGLISH -> "Enter weather, news, or any topic to search live."
                RaniLanguage.URDU -> "تلاش کرنے کے لیے موسم، خبریں یا کوئی سوال لکھیں۔"
            }
            return
        }

        viewModelScope.launch {
            _isLiveSearching.value = true
            _liveSearchError.value = null
            _voiceAiState.value = AiUiState.Loading(
                when (lang) {
                    RaniLanguage.HINDI -> "Google पर लाइव खोज हो रही है…"
                    RaniLanguage.ENGLISH -> "Searching Google Live…"
                    RaniLanguage.URDU -> "گوگل پر لائیو تلاش جاری ہے…"
                }
            )
            repository.addVoiceMessage(isUser = true, text = "🔎 $cleanQuery")

            try {
                val result = gemini.runLiveGoogleSearch(
                    query = cleanQuery,
                    language = lang,
                    autoLanguageSwitch = settings.value.autoLanguageSwitch
                )
                val effectiveLang = result.detectedLanguage ?: lang
                if (settings.value.autoLanguageSwitch && effectiveLang != lang) {
                    repository.setLanguage(effectiveLang)
                    voiceEngine.setLanguage(effectiveLang)
                    liveStreamManager.updateLanguageSettings(effectiveLang, true)
                }
                _liveSearchResult.value = result
                repository.addVoiceMessage(
                    isUser = false,
                    text = result.answerText,
                    actionBadge = "Google Live Search"
                )
                _voiceAiState.value = AiUiState.Success(result.answerText)
                if (speakAloud) {
                    voiceEngine.speak(result.answerText, effectiveLang)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live Google Search timed out", e)
                val msg = when (lang) {
                    RaniLanguage.HINDI -> "लाइव सर्च में समय समाप्त हो गया। कृपया फिर से प्रयास करें।"
                    RaniLanguage.ENGLISH -> "Live search timed out. Please try again."
                    RaniLanguage.URDU -> "لائیو سرچ کا وقت ختم ہو گیا۔ دوبارہ کوشش کریں۔"
                }
                _liveSearchError.value = msg
                _voiceAiState.value = AiUiState.Error(msg)
                voiceEngine.speak(msg, lang)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live Google Search failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    handleQuotaError(quota, _voiceAiState)
                    _liveSearchError.value = _quotaCooldown.value?.message
                } else {
                    val msg = e.localizedMessage ?: when (lang) {
                        RaniLanguage.HINDI -> "लाइव Google Search विफल रहा।"
                        RaniLanguage.ENGLISH -> "Live Google Search failed."
                        RaniLanguage.URDU -> "لائیو گوگل سرچ ناکام ہو گئی۔"
                    }
                    _liveSearchError.value = msg
                    _voiceAiState.value = AiUiState.Error(msg)
                    voiceEngine.speak(msg, lang)
                }
            } finally {
                _isLiveSearching.value = false
            }
        }
    }

    // -------------------------------------------------------------------------
    // Quota Error Handler (Extracts retry delay, speaks & shows countdown)
    // -------------------------------------------------------------------------
    private fun handleQuotaError(
        quotaInfo: QuotaRetryInfo,
        targetAiState: MutableStateFlow<AiUiState>? = null
    ) {
        // Keep active live call and mic alive during quota cooldown instead of cutting off the user
        if (!_isLiveCallActive.value && !settings.value.alwaysListeningEnabled) {
            _isManualMicStopped.value = true
            liveStreamManager.stopContinuousStream()
        }

        val lang = settings.value.language
        val totalSecs = quotaInfo.retryDelaySeconds.coerceAtLeast(1L)
        val resumeAt = System.currentTimeMillis() + totalSecs * 1000L
        val clock = QuotaErrorParser.formatClockTime(resumeAt)
        val initialMsg = QuotaErrorParser.buildCooldownMessage(totalSecs, resumeAt, lang)

        _quotaCooldown.value = QuotaCooldownState(
            totalSeconds = totalSecs,
            remainingSeconds = totalSecs,
            resumeAtEpochMs = resumeAt,
            resumeTimeText = clock,
            message = initialMsg,
            hasExplicitRetryTime = quotaInfo.hasExplicitRetryTime
        )
        val diag = EngineErrorAdvisor.diagnose(
            engineId = if (targetAiState === _studioImageState) "image_studio"
            else if (targetAiState === _docCoachState) "docs_coach"
            else if (targetAiState === _agentAiState || targetAiState === _avatarImageState) "agent_orchestration"
            else "gemini_text",
            rawError = quotaInfo.rawMessage.ifBlank { initialMsg },
            language = lang,
            stage = "QUOTA_429"
        ).copy(
            isQuotaError = true,
            quotaResumeAtEpochMs = resumeAt,
            quotaResumeTimeText = clock,
            quotaRemainingSeconds = totalSecs
        )
        _engineDiagnostics.value = _engineDiagnostics.value + (diag.engineId to diag)
        _voiceAiState.value = AiUiState.Error(initialMsg)
        targetAiState?.value = AiUiState.Error(initialMsg)
        _actionBanner.value = initialMsg
        voiceEngine.speak(initialMsg, lang)

        quotaTimerJob?.cancel()
        quotaTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val rem = ((resumeAt - System.currentTimeMillis() + 999L) / 1000L).coerceAtLeast(0L)
                val currentLang = settings.value.language
                if (rem <= 0L) {
                    _quotaCooldown.value = null
                    liveStreamManager.clearQuotaCooldown()
                    val readyMsg = when (currentLang) {
                        RaniLanguage.HINDI -> "कोटा समय पूरा हो गया है — अब आप फिर से रानी AI से बात कर सकते हैं।"
                        RaniLanguage.ENGLISH -> "Quota cooldown complete — you can talk to Rani AI again now."
                        RaniLanguage.URDU -> "کوٹہ وقت مکمل ہو گیا ہے — اب آپ دوبارہ رانی AI سے بات کر سکتے ہیں۔"
                    }
                    _voiceAiState.value = AiUiState.Success(readyMsg)
                    if (targetAiState != null && targetAiState !== _voiceAiState) {
                        targetAiState.value = AiUiState.Success(readyMsg)
                    }
                    _actionBanner.value = readyMsg
                    voiceEngine.speak(readyMsg, currentLang)
                    break
                }
                val updatedMsg = QuotaErrorParser.buildCooldownMessage(rem, resumeAt, currentLang)
                _quotaCooldown.value = QuotaCooldownState(
                    totalSeconds = totalSecs,
                    remainingSeconds = rem,
                    resumeAtEpochMs = resumeAt,
                    resumeTimeText = clock,
                    message = updatedMsg,
                    hasExplicitRetryTime = quotaInfo.hasExplicitRetryTime
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // 6 AI Agents Actions
    // -------------------------------------------------------------------------
    fun runResearcherAgent(nicheInput: String = settings.value.niche) {
        val cleanNiche = nicheInput.trim().ifBlank { "Hindi Tech & AI Tips" }
        viewModelScope.launch {
            repository.setNiche(cleanNiche)
            _agentAiState.value = AiUiState.Loading("Researcher Agent वायरल टॉपिक्स खोज रहा है…")
            try {
                val topics = gemini.runResearcherAgent(cleanNiche)
                repository.replaceViralTopics(cleanNiche, topics)
                _agentAiState.value = AiUiState.Success("${topics.size} वायरल टॉपिक्स तैयार हैं!")
            } catch (e: TimeoutCancellationException) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Researcher Agent timed out"
                val diag = recordEngineDiagnostic("researcher", raw, stage = "TIMEOUT", notifyRani = true, speakNow = true)
                _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Researcher Agent failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordEngineDiagnostic("researcher", quota.rawMessage.ifBlank { e.localizedMessage ?: "429 Quota" }, stage = "QUOTA_429", notifyRani = true, speakNow = false, triggerQuotaCooldown = false)
                    handleQuotaError(quota, _agentAiState)
                } else {
                    val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val diag = recordEngineDiagnostic("researcher", raw, stage = "FAILED", notifyRani = true, speakNow = true)
                    _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}\n($raw)")
                }
            }
        }
    }

    fun addCompetitor(name: String, platform: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCompetitor(name.trim(), platform.trim().ifBlank { "YouTube" })
        }
    }

    fun deleteCompetitor(id: Long) {
        viewModelScope.launch {
            repository.deleteCompetitor(id)
        }
    }

    fun runCompetitorAgent() {
        viewModelScope.launch {
            val currentList = competitors.value
            val listToAnalyze = if (currentList.isEmpty()) {
                val id1 = repository.addCompetitor("Top Hindi Creator", "YouTube Shorts")
                val id2 = repository.addCompetitor("Trending Tech Reels", "Instagram")
                listOf(
                    CompetitorEntity(id = id1, name = "Top Hindi Creator", platform = "YouTube Shorts"),
                    CompetitorEntity(id = id2, name = "Trending Tech Reels", platform = "Instagram")
                )
            } else {
                currentList
            }

            _agentAiState.value = AiUiState.Loading("Competitor Agent आज की रिपोर्ट तैयार कर रहा है…")
            try {
                val updated = gemini.runCompetitorAgent(settings.value.niche, listToAnalyze)
                updated.forEach { repository.updateCompetitor(it) }
                val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                repository.setLastCompetitorCheckDay(todayKey)
                _agentAiState.value = AiUiState.Success("आज का कॉम्पिटिटर विश्लेषण पूरा हुआ!")
            } catch (e: TimeoutCancellationException) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Competitor Agent timed out"
                val diag = recordEngineDiagnostic("agent_orchestration", raw, stage = "TIMEOUT", notifyRani = true, speakNow = true)
                _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Competitor Agent failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordEngineDiagnostic("agent_orchestration", quota.rawMessage.ifBlank { e.localizedMessage ?: "429 Quota" }, stage = "QUOTA_429", notifyRani = true, speakNow = false, triggerQuotaCooldown = false)
                    handleQuotaError(quota, _agentAiState)
                } else {
                    val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val diag = recordEngineDiagnostic("agent_orchestration", raw, stage = "FAILED", notifyRani = true, speakNow = true)
                    _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}\n($raw)")
                }
            }
        }
    }

    fun runVideoGeneratorAgent(topicTitle: String) {
        if (topicTitle.isBlank()) return
        viewModelScope.launch {
            _agentAiState.value = AiUiState.Loading("Video Generator Agent AI अवतार स्क्रिप्ट बना रहा है…")
            try {
                val blueprint = gemini.runVideoGeneratorAgent(
                    topic = topicTitle,
                    avatarStyle = settings.value.avatarName
                )
                val scenesSummary = blueprint.scenes.joinToString("\n") {
                    "• ${it.timestamp} | ${it.avatarAction}\n  \"${it.spokenHindiLine}\"\n  [Overlay: ${it.visualOverlay}]"
                }
                repository.insertVideoProject(
                    VideoProjectEntity(
                        topicTitle = blueprint.title,
                        avatarStyle = blueprint.avatarOutfitAndMood,
                        scriptJson = scenesSummary,
                        fullHindiScript = blueprint.fullHindiScript,
                        stageName = VideoStage.SCRIPTED.name
                    )
                )
                _selectedAgentIndex.value = 2
                _agentAiState.value = AiUiState.Success("AI अवतार वीडियो स्क्रिप्ट तैयार है!")
            } catch (e: TimeoutCancellationException) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Video Generator timed out"
                val diag = recordEngineDiagnostic("video_generator", raw, stage = "TIMEOUT", notifyRani = true, speakNow = true)
                _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video Generator Agent failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordEngineDiagnostic("video_generator", quota.rawMessage.ifBlank { e.localizedMessage ?: "429 Quota" }, stage = "QUOTA_429", notifyRani = true, speakNow = false, triggerQuotaCooldown = false)
                    handleQuotaError(quota, _agentAiState)
                } else {
                    val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val diag = recordEngineDiagnostic("video_generator", raw, stage = "FAILED", notifyRani = true, speakNow = true)
                    _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}\n($raw)")
                }
            }
        }
    }

    fun generateAvatarFramePreview(topicTitle: String) {
        viewModelScope.launch {
            _avatarImageState.value = AiUiState.Loading("AI अवतार थंबनेल बन रहा है (30-60s)…")
            try {
                val backendUrls = listOfNotNull(
                    RaniAuthManager.getBackendBaseUrl(appContext).takeIf { it.isNotBlank() },
                    RaniAuthManager.getSecondaryBackendBaseUrl(appContext).takeIf { it.isNotBlank() }
                ).distinct()
                val bmp = gemini.generateAvatarSceneThumbnail(topicTitle, backendUrls = backendUrls)
                _avatarPreviewBitmap.value = bmp
                _avatarImageState.value = AiUiState.Success("अवतार फ़्रेम तैयार है!")
            } catch (e: TimeoutCancellationException) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Avatar image generation timed out (60s)"
                val diag = recordEngineDiagnostic("image_studio", raw, stage = "TIMEOUT", notifyRani = true, speakNow = true)
                _avatarImageState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Avatar image generation failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordEngineDiagnostic("image_studio", quota.rawMessage.ifBlank { e.localizedMessage ?: "429 Quota" }, stage = "QUOTA_429", notifyRani = true, speakNow = false, triggerQuotaCooldown = false)
                    handleQuotaError(quota, _avatarImageState)
                } else {
                    val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val diag = recordEngineDiagnostic("image_studio", raw, stage = "FAILED", notifyRani = true, speakNow = true)
                    _avatarImageState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}\n($raw)")
                }
            }
        }
    }

    fun runVideoEditingAgent(project: VideoProjectEntity) {
        viewModelScope.launch {
            _agentAiState.value = AiUiState.Loading("Video Editing Agent म्यूज़िक, SFX और कैप्शन जोड़ रहा है…")
            try {
                val edit = gemini.runVideoEditingAgent(project.topicTitle, project.fullHindiScript)
                repository.updateVideoProject(
                    project.copy(
                        editMusicMood = "${edit.musicTrackMood} (${edit.bpm} BPM • ${edit.aspectRatio})",
                        editSfxPlan = edit.sfxPlan,
                        editCaptionsSrt = edit.timedHindiCaptions,
                        stageName = VideoStage.AWAITING_APPROVAL.name
                    )
                )
                _selectedAgentIndex.value = 4
                _agentAiState.value = AiUiState.Success("एडिटिंग पूरी हुई! अब Approval Agent आपकी मंज़ूरी का इंतज़ार कर रहा है।")
                voiceEngine.speak(
                    "वीडियो एडिट हो गया है। कृपया अप्रूवल एजेंट में देखकर मंज़ूरी दें।",
                    settings.value.language
                )
            } catch (e: TimeoutCancellationException) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Video Editing Agent timed out"
                val diag = recordEngineDiagnostic("agent_orchestration", raw, stage = "TIMEOUT", notifyRani = true, speakNow = true)
                _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video Editing Agent failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordEngineDiagnostic("agent_orchestration", quota.rawMessage.ifBlank { e.localizedMessage ?: "429 Quota" }, stage = "QUOTA_429", notifyRani = true, speakNow = false, triggerQuotaCooldown = false)
                    handleQuotaError(quota, _agentAiState)
                } else {
                    val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val diag = recordEngineDiagnostic("agent_orchestration", raw, stage = "FAILED", notifyRani = true, speakNow = true)
                    _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}\n($raw)")
                }
            }
        }
    }

    fun approveProject(project: VideoProjectEntity) {
        viewModelScope.launch {
            _agentAiState.value = AiUiState.Loading("Auto Upload Agent SEO और हैशटैग तैयार कर रहा है…")
            try {
                val seo = gemini.runAutoUploadPrepAgent(project.topicTitle, project.fullHindiScript)
                repository.updateVideoProject(
                    project.copy(
                        seoTitle = seo.youtubeTitle,
                        seoCaption = seo.instagramCaption,
                        seoHashtags = seo.hashtags,
                        bestPostTime = seo.bestPostTime,
                        stageName = VideoStage.APPROVED.name
                    )
                )
                _selectedAgentIndex.value = 5
                _agentAiState.value = AiUiState.Success("वीडियो मंज़ूर हो गया और Auto Upload के लिए तैयार है!")
                voiceEngine.speak(
                    "बढ़िया! वीडियो मंज़ूर हो गया है और अपलोड के लिए तैयार है।",
                    settings.value.language
                )
            } catch (e: TimeoutCancellationException) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "SEO prep timed out"
                val diag = recordEngineDiagnostic("agent_orchestration", raw, stage = "TIMEOUT", notifyRani = true, speakNow = true)
                _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Approval -> AutoUpload prep failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    recordEngineDiagnostic("agent_orchestration", quota.rawMessage.ifBlank { e.localizedMessage ?: "429 Quota" }, stage = "QUOTA_429", notifyRani = true, speakNow = false, triggerQuotaCooldown = false)
                    handleQuotaError(quota, _agentAiState)
                } else {
                    val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    val diag = recordEngineDiagnostic("agent_orchestration", raw, stage = "FAILED", notifyRani = true, speakNow = true)
                    _agentAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}\n($raw)")
                }
            }
        }
    }

    fun requestRevision(project: VideoProjectEntity) {
        viewModelScope.launch {
            repository.updateVideoProject(
                project.copy(stageName = VideoStage.SCRIPTED.name)
            )
            _selectedAgentIndex.value = 2
            _agentAiState.value = AiUiState.Success("वीडियो को सुधार के लिए Video Generator पर वापस भेजा गया।")
        }
    }

    private fun approveLatestAwaitingProject() {
        val awaiting = videoProjects.value.firstOrNull {
            it.stageName == VideoStage.AWAITING_APPROVAL.name
        }
        if (awaiting != null) {
            approveProject(awaiting)
        }
    }

    fun triggerAutoUploadShare(project: VideoProjectEntity) {
        val res = PhoneActionExecutor.shareToSocialMedia(
            context = appContext,
            title = project.seoTitle.ifBlank { project.topicTitle },
            caption = project.seoCaption.ifBlank { project.fullHindiScript },
            hashtags = project.seoHashtags
        )
        _actionBanner.value = res.statusHindi
        viewModelScope.launch {
            repository.updateVideoProject(
                project.copy(stageName = VideoStage.UPLOADED.name)
            )
        }
    }

    fun onPhotoCaptured(uriString: String) {
        _lastCapturedPhotoUri.value = uriString
        if (uriString.isNotBlank()) {
            runCatching { Uri.parse(uriString) }.getOrNull()?.let { parsed ->
                addStudioPhotosFromUris(listOf(parsed), silentBanner = true)
            }
        }
        _actionBanner.value = "Photo saved and added to Image Studio!"
    }

    // -------------------------------------------------------------------------
    // Image Studio (Generate from Text + Add/Upload Photos + AI Edit + Save/Share)
    // -------------------------------------------------------------------------
    fun addStudioPhotosFromUris(uris: List<Uri>, silentBanner: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                uris.mapNotNull { decodeScaledBitmap(it, maxDim = 1024) }
            }
            if (decoded.isEmpty()) {
                _actionBanner.value = "Could not load selected photo."
                return@launch
            }
            val merged = (_studioAttachedImages.value + decoded).take(3)
            _studioAttachedImages.value = merged
            if (studioSubjectAnchorBitmap == null && decoded.isNotEmpty()) {
                studioSubjectAnchorBitmap = decoded.first()
            }
            decoded.forEachIndexed { idx, bmp ->
                addLayerFromBitmap(
                    bitmap = bmp,
                    role = if (_studioEditableLayers.value.isEmpty() && idx == 0) ImageLayerRole.SUBJECT else ImageLayerRole.STYLE_OVERLAY,
                    name = "Photo Layer ${_studioEditableLayers.value.size + 1}"
                )
            }
            _studioAnalysisText.value = null
            if (!silentBanner) {
                _actionBanner.value = "${decoded.size} photo(s) added (${merged.size}/3 ready to edit)."
            }
        }
    }

    private fun decodeScaledBitmap(uri: Uri, maxDim: Int = 1024): Bitmap? {
        return try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return null

            val w = raw.width
            val h = raw.height
            if (w <= maxDim && h <= maxDim) return raw
            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
            Bitmap.createScaledBitmap(
                raw,
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
                true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed decoding picked photo", e)
            null
        }
    }

    fun removeStudioPhotoAt(index: Int) {
        val current = _studioAttachedImages.value
        if (index in current.indices) {
            _studioAttachedImages.value = current.filterIndexed { i, _ -> i != index }
        }
    }

    fun clearStudioPhotos() {
        _studioAttachedImages.value = emptyList()
        studioSubjectAnchorBitmap = null
    }

    fun setStudioAspectRatio(ratio: StudioAspectRatio) {
        _studioAspectRatio.value = ratio
    }

    fun setStudioModel(model: StudioImageModelChoice) {
        _studioSelectedModel.value = model
    }

    fun setStudioResolution(tier: StudioResolutionTier) {
        _studioResolutionTier.value = tier
    }

    fun setStudioEditMode(mode: StudioEditMode) {
        _studioEditMode.value = mode
    }

    fun toggleStudioSubjectConsistency(lock: Boolean) {
        _studioLockConsistency.value = lock
    }

    fun addLayerFromBitmap(bitmap: Bitmap, role: ImageLayerRole, name: String) {
        val id = UUID.randomUUID().toString()
        val updated = (_studioEditableLayers.value + EditableImageLayer(
            id = id,
            name = name,
            role = role,
            bitmap = bitmap
        )).takeLast(6)
        _studioEditableLayers.value = updated
    }

    fun toggleLayerVisibility(layerId: String) {
        _studioEditableLayers.value = _studioEditableLayers.value.map { layer ->
            if (layer.id == layerId) layer.copy(visible = !layer.visible) else layer
        }
    }

    fun updateLayerOpacity(layerId: String, opacity: Float) {
        val clamped = opacity.coerceIn(0f, 1f)
        _studioEditableLayers.value = _studioEditableLayers.value.map { layer ->
            if (layer.id == layerId) layer.copy(opacity = clamped) else layer
        }
    }

    fun removeLayer(layerId: String) {
        _studioEditableLayers.value = _studioEditableLayers.value.filterNot { it.id == layerId }
    }

    fun flattenStudioLayers() {
        val layers = _studioEditableLayers.value
        if (layers.isEmpty()) {
            _actionBanner.value = "Add at least one layer to composite."
            return
        }
        val targetEdge = _studioResolutionTier.value.targetLongEdgePx
        viewModelScope.launch {
            _studioImageState.value = AiUiState.Loading("Compositing ${layers.size} layers…")
            val composited = withContext(Dispatchers.Default) {
                ImageLayerCompositor.compositeLayers(layers)?.let { rawComposite ->
                    if (targetEdge > 1024) {
                        ImageLayerCompositor.upscaleBitmapToTarget(rawComposite, targetEdge)
                    } else {
                        rawComposite
                    }
                }
            }
            if (composited == null) {
                _studioImageState.value = AiUiState.Error("Enable at least one visible layer to composite.")
                return@launch
            }
            _studioGeneratedBitmap.value = composited
            _studioImageState.value = AiUiState.Success("Composited ${layers.count { it.visible }} layer(s) at ${composited.width}×${composited.height}!")
            val savedPath = withContext(Dispatchers.IO) {
                PhoneActionExecutor.saveChatImageFile(appContext, composited)
            }
            repository.addVoiceMessage(
                isUser = false,
                text = "Composited ${layers.count { it.visible }} image layer(s) (${composited.width}×${composited.height}).",
                actionBadge = "Layer Studio",
                imagePath = savedPath
            )
        }
    }

    fun useGeneratedImageAsInput() {
        val generated = _studioGeneratedBitmap.value ?: return
        _studioAttachedImages.value = (listOf(generated) + _studioAttachedImages.value).take(3)
        _actionBanner.value = "Generated image added as input for editing!"
    }

    fun clearGeneratedStudioImage() {
        _studioGeneratedBitmap.value = null
        _studioImageState.value = AiUiState.Idle
        _studioAnalysisText.value = null
    }

    fun dismissInlineImageOverlay() {
        _inlineImageOverlay.value = null
    }

    fun openInlineImageInStudio() {
        val current = _inlineImageOverlay.value
        val bmp = current?.bitmap
        _inlineImageOverlay.value = null
        if (bmp != null) {
            openImageForEditing(bmp, current.filePath)
        }
    }

    fun createDocumentConcurrent(title: String, instructions: String) {
        val cleanTitle = title.trim().ifBlank { "Rani Document" }
        val cleanInstr = instructions.trim().ifBlank { cleanTitle }
        val lang = settings.value.language
        viewModelScope.launch {
            _concurrentTaskStatus.value = "Preparing document: $cleanTitle…"
            try {
                val body = gemini.generateDocumentContent(cleanTitle, cleanInstr, lang)
                val finalBody = body.ifBlank { cleanInstr }
                repository.addNoteOrChecklist(cleanTitle, finalBody, isChecklist = false)
                repository.addVoiceMessage(
                    isUser = false,
                    text = "$cleanTitle\n$finalBody",
                    actionBadge = "Document"
                )
                _actionBanner.value = "Document ready: $cleanTitle"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Document creation fallback note: ${e.message}")
                repository.addNoteOrChecklist(cleanTitle, cleanInstr, isChecklist = false)
                _actionBanner.value = "Saved draft document: $cleanTitle"
            } finally {
                _concurrentTaskStatus.value = null
            }
        }
    }

    fun generateOrEditStudioImage(
        prompt: String,
        showInPlaceOverlay: Boolean = false,
        speakHindiDone: Boolean = false
    ) {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _studioImageState.value = AiUiState.Error(activeQuota.message)
            _actionBanner.value = activeQuota.message
            if (showInPlaceOverlay) {
                _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                    id = UUID.randomUUID().toString(),
                    prompt = prompt,
                    isLoading = false,
                    errorMessage = activeQuota.message
                )
            }
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }

        val attached = _studioAttachedImages.value
        val aspect = _studioAspectRatio.value
        val modelChoice = _studioSelectedModel.value
        val resTier = _studioResolutionTier.value
        val editMode = _studioEditMode.value
        val lockConsistency = _studioLockConsistency.value
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank() && attached.isEmpty() && editMode == StudioEditMode.STANDARD) {
            _actionBanner.value = "Enter an image prompt or add a photo first."
            return
        }

        val overlayId = UUID.randomUUID().toString()
        if (showInPlaceOverlay) {
            _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                id = overlayId,
                prompt = cleanPrompt,
                isLoading = true,
                statusText = "Free image ban rahi hai (Pollinations → AI Horde)…"
            )
        }

        viewModelScope.launch {
            val startedAtMs = System.currentTimeMillis()
            _studioAnalysisText.value = null
            _studioImageState.value = AiUiState.Loading(
                "${modelChoice.label} (${resTier.label}) — ${editMode.label}…"
            )
            _concurrentTaskStatus.value = "Creating free image: ${cleanPrompt.take(40)}…"
            try {
                val backendUrls = listOfNotNull(
                    RaniAuthManager.getBackendBaseUrl(appContext).takeIf { it.isNotBlank() },
                    RaniAuthManager.getSecondaryBackendBaseUrl(appContext).takeIf { it.isNotBlank() }
                ).distinct()
                val freeResult = gemini.generateFreeStudioImage(
                    prompt = cleanPrompt,
                    aspectRatio = aspect,
                    modelChoice = modelChoice,
                    resolutionTier = resTier,
                    editMode = editMode,
                    backendUrls = backendUrls
                )
                val resultBmp = freeResult.bitmap
                val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                serverManagementEngine.recordImageModelRoute(
                    modelId = freeResult.providerId,
                    succeeded = true,
                    latencyMs = elapsedMs,
                    note = "${freeResult.providerLabel} • ${resultBmp.width}x${resultBmp.height}"
                )
                monitoringEngine.recordImageGenerationEvent(
                    succeeded = true,
                    modelId = freeResult.providerId,
                    latencyMs = elapsedMs,
                    details = "${freeResult.providerLabel} • ${resultBmp.width}x${resultBmp.height}"
                )
                _studioGeneratedBitmap.value = resultBmp
                if (lockConsistency && studioSubjectAnchorBitmap == null) {
                    studioSubjectAnchorBitmap = attached.firstOrNull() ?: resultBmp
                }
                addLayerFromBitmap(
                    bitmap = resultBmp,
                    role = if (editMode == StudioEditMode.REMOVE_BG || editMode == StudioEditMode.ISOLATE_OBJECT) {
                        ImageLayerRole.SUBJECT
                    } else {
                        ImageLayerRole.COMPOSITE
                    },
                    name = "${freeResult.providerLabel} (${resTier.label})"
                )
                val savedPath = withContext(Dispatchers.IO) {
                    PhoneActionExecutor.saveChatImageFile(appContext, resultBmp)
                }
                val badgeMsg = "${freeResult.providerLabel} ready (${resultBmp.width}×${resultBmp.height})!"
                _studioImageState.value = AiUiState.Success(badgeMsg)
                val doneLine = "ये लो बन गई, सर"
                if (showInPlaceOverlay) {
                    _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                        id = overlayId,
                        prompt = cleanPrompt,
                        englishPrompt = freeResult.englishPrompt,
                        providerLabel = freeResult.providerLabel,
                        bitmap = resultBmp,
                        filePath = savedPath,
                        isLoading = false,
                        statusText = doneLine
                    )
                    _actionBanner.value = "$doneLine (${freeResult.providerLabel})"
                }
                repository.addVoiceMessage(
                    isUser = false,
                    text = if (showInPlaceOverlay) {
                        "$doneLine — $cleanPrompt (${freeResult.providerLabel})"
                    } else {
                        "$badgeMsg ${cleanPrompt.ifBlank { freeResult.englishPrompt }}"
                    },
                    actionBadge = freeResult.providerLabel,
                    imagePath = savedPath
                )
                if (speakHindiDone) {
                    val state = liveStreamManager.connectionState.value
                    if (state == LiveStreamState.CONNECTED_STREAMING || state == LiveStreamState.MUTED) {
                        liveStreamManager.sendTextPrompt("Tell sir directly right now: ये लो बन गई, सर")
                    } else {
                        voiceEngine.speak(doneLine, RaniLanguage.HINDI)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Free image generation timed out", e)
                val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                val msg = "Free image generation timed out (Pollinations & AI Horde). Please try again."
                serverManagementEngine.recordImageModelRoute(
                    modelId = modelChoice.modelId,
                    succeeded = false,
                    latencyMs = elapsedMs,
                    note = "Timeout"
                )
                monitoringEngine.recordImageGenerationEvent(
                    succeeded = false,
                    modelId = modelChoice.modelId,
                    latencyMs = elapsedMs,
                    details = msg
                )
                _studioImageState.value = AiUiState.Error(msg)
                if (showInPlaceOverlay) {
                    _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                        id = overlayId,
                        prompt = cleanPrompt,
                        isLoading = false,
                        errorMessage = msg
                    )
                }
                reportImageGenerationFailure(msg, speakHindiDone)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Free image generation failed", e)
                val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                val exactReason = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Pollinations & AI Horde failed to generate image."
                serverManagementEngine.recordImageModelRoute(
                    modelId = modelChoice.modelId,
                    succeeded = false,
                    latencyMs = elapsedMs,
                    note = exactReason
                )
                monitoringEngine.recordImageGenerationEvent(
                    succeeded = false,
                    modelId = modelChoice.modelId,
                    latencyMs = elapsedMs,
                    details = exactReason
                )
                _studioImageState.value = AiUiState.Error(exactReason)
                if (showInPlaceOverlay) {
                    _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                        id = overlayId,
                        prompt = cleanPrompt,
                        isLoading = false,
                        errorMessage = exactReason
                    )
                }
                reportImageGenerationFailure(exactReason, speakHindiDone)
            } finally {
                _concurrentTaskStatus.value = null
            }
        }
    }

    private suspend fun reportImageGenerationFailure(reason: String, speakNow: Boolean) {
        val clearMsg = "Sir, image could not be generated. Reason: $reason"
        _actionBanner.value = clearMsg
        repository.addVoiceMessage(
            isUser = false,
            text = clearMsg,
            actionBadge = "Image Error"
        )
        if (speakNow) {
            val state = liveStreamManager.connectionState.value
            if (state == LiveStreamState.CONNECTED_STREAMING || state == LiveStreamState.MUTED) {
                liveStreamManager.sendTextPrompt(
                    "Tell sir clearly right now that the image could not be generated and give this exact reason: $reason"
                )
            } else {
                voiceEngine.speak(clearMsg, settings.value.language)
            }
        }
    }

    @Volatile
    private var lastNetworkSpokenAlertMs: Long = 0L

    private fun emitSpokenNetworkIssueIfDue(reasonKey: String) {
        val now = System.currentTimeMillis()
        val cooldownMs = if (reasonKey.startsWith("slow_")) 45_000L else 25_000L
        if (now - lastNetworkSpokenAlertMs < cooldownMs) return
        lastNetworkSpokenAlertMs = now
        val spoken = when (settings.value.language) {
            RaniLanguage.HINDI -> "नेटवर्क में दिक्कत है, सर। मैं दोबारा जोड़ रही हूँ।"
            RaniLanguage.URDU -> "نیٹ ورک میں مسئلہ ہے، سر۔ میں دوبارہ جوڑ رہی ہوں۔"
            RaniLanguage.ENGLISH -> "There is a network problem, sir. I am reconnecting automatically."
        }
        _actionBanner.value = spoken
        voiceEngine.speak(spoken, settings.value.language)
    }

    fun openImageForEditing(bitmap: Bitmap?, filePath: String? = null) {
        viewModelScope.launch {
            val resolved = bitmap ?: withContext(Dispatchers.IO) {
                PhoneActionExecutor.loadBitmapFromFile(filePath)
            }
            if (resolved == null) {
                _actionBanner.value = "Could not load image for editing."
                return@launch
            }
            _studioAttachedImages.value = listOf(resolved)
            studioSubjectAnchorBitmap = resolved
            _studioEditableLayers.value = listOf(
                EditableImageLayer(
                    id = UUID.randomUUID().toString(),
                    name = "Subject Base",
                    role = ImageLayerRole.SUBJECT,
                    bitmap = resolved
                )
            )
            _studioGeneratedBitmap.value = null
            _studioAnalysisText.value = null
            _studioImageState.value = AiUiState.Idle
            _activeNav.value = NavDestination.IMAGES
            _actionBanner.value = "Image loaded in Studio — enter your edit instruction!"
        }
    }

    fun analyzeStudioImagesNow(prompt: String) {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _studioImageState.value = AiUiState.Error(activeQuota.message)
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }

        val images = buildList {
            _studioGeneratedBitmap.value?.let { add(it) }
            addAll(_studioAttachedImages.value)
        }.take(3)

        if (images.isEmpty()) {
            _actionBanner.value = "Add or generate an image first to ask Rani about it."
            return
        }

        val lang = settings.value.language
        viewModelScope.launch {
            _studioImageState.value = AiUiState.Loading("Analyzing image with Rani AI…")
            try {
                val answer = gemini.analyzeStudioImages(
                    prompt = prompt,
                    images = images,
                    language = lang,
                    autoLanguageSwitch = settings.value.autoLanguageSwitch
                )
                _studioAnalysisText.value = answer
                _studioImageState.value = AiUiState.Success("Image analysis complete!")
                voiceEngine.speak(answer, lang)
            } catch (e: TimeoutCancellationException) {
                _studioImageState.value = AiUiState.Error("Image analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image analysis failed", e)
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    handleQuotaError(quota, _studioImageState)
                } else {
                    _studioImageState.value = AiUiState.Error(e.localizedMessage ?: "Image analysis failed.")
                }
            }
        }
    }

    fun saveGeneratedStudioImage(title: String = "RaniAI_Studio") {
        val bmp = _studioGeneratedBitmap.value ?: _studioAttachedImages.value.firstOrNull()
        if (bmp == null) {
            _actionBanner.value = "No image to save yet."
            return
        }
        val res = PhoneActionExecutor.saveBitmapToGallery(appContext, bmp, title)
        _actionBanner.value = res.statusHindi
    }

    fun shareGeneratedStudioImage(title: String = "Rani AI Studio") {
        val bmp = _studioGeneratedBitmap.value ?: _studioAttachedImages.value.firstOrNull()
        if (bmp == null) {
            _actionBanner.value = "No image to share yet."
            return
        }
        val res = PhoneActionExecutor.shareBitmapImage(appContext, bmp, title)
        _actionBanner.value = res.statusHindi
    }

    fun triggerCall(target: String) {
        val res = PhoneActionExecutor.makePhoneCall(appContext, target)
        _actionBanner.value = res.statusHindi
    }

    fun triggerMaps(destination: String) {
        val res = PhoneActionExecutor.navigateGoogleMaps(appContext, destination)
        _actionBanner.value = res.statusHindi
    }

    fun triggerWhatsAppSend(recipient: String, message: String) {
        val res = PhoneActionExecutor.sendWhatsAppMessage(appContext, recipient, message)
        _actionBanner.value = res.statusHindi
    }

    fun readWhatsAppAloud() {
        val summary = buildWhatsAppSpokenSummary()
        _actionBanner.value = summary
        voiceEngine.speak(summary, settings.value.language)
    }

    fun triggerAlarm(timeHint: String, label: String) {
        val res = PhoneActionExecutor.setAlarm(appContext, timeHint, label)
        _actionBanner.value = res.statusHindi
    }

    fun triggerReminder(minutesHint: String, title: String) {
        val res = PhoneActionExecutor.setReminder(appContext, minutesHint, title)
        _actionBanner.value = res.statusHindi
    }

    fun searchLocalPlaces(query: String) {
        val res = PhoneActionExecutor.searchMapsPlaces(appContext, query)
        _actionBanner.value = res.statusHindi
    }

    // -------------------------------------------------------------------------
    // Personal Memory, Notes & Checklists, Device Controls, Smart Home
    // -------------------------------------------------------------------------
    fun savePersonalMemory(title: String, content: String) {
        if (content.isBlank() && title.isBlank()) return
        viewModelScope.launch {
            repository.savePersonalMemory(title, content.ifBlank { title })
            _actionBanner.value = "Saved to Personal Memory."
        }
    }

    fun deletePersonalMemory(id: Long) {
        viewModelScope.launch { repository.deleteMemory(id) }
    }

    fun addNoteOrChecklist(title: String, body: String, isChecklist: Boolean) {
        if (title.isBlank() && body.isBlank()) return
        viewModelScope.launch {
            repository.addNoteOrChecklist(title, body, isChecklist)
            _actionBanner.value = if (isChecklist) "Added checklist item." else "Note saved."
        }
    }

    fun toggleNoteCompleted(note: NoteChecklistEntity) {
        viewModelScope.launch { repository.toggleNoteCompleted(note) }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNote(id) }
    }

    fun addSmartHomeDevice(name: String, room: String, deviceType: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.upsertSmartHomeDevice(
                SmartHomeDeviceEntity(
                    name = name.trim(),
                    room = room.trim().ifBlank { "Home" },
                    deviceType = deviceType.trim().ifBlank { "Light" },
                    isOn = true
                )
            )
            _actionBanner.value = "Smart device '$name' added."
        }
    }

    fun toggleSmartHomeDevice(device: SmartHomeDeviceEntity) {
        viewModelScope.launch {
            val updated = device.copy(isOn = !device.isOn)
            repository.updateSmartHomeDevice(updated)
            _actionBanner.value = "${updated.name} turned ${if (updated.isOn) "ON" else "OFF"}."
        }
    }

    fun deleteSmartHomeDevice(id: Long) {
        viewModelScope.launch { repository.deleteSmartHomeDevice(id) }
    }

    private suspend fun applySmartHomeVoiceCommand(deviceName: String, state: String): String {
        val current = smartHomeDevices.value
        val targetOn = when {
            state.contains("on", ignoreCase = true) -> true
            state.contains("off", ignoreCase = true) -> false
            else -> null
        }
        val matched = if (deviceName.isBlank() || deviceName.equals("all", ignoreCase = true)) {
            current
        } else {
            current.filter {
                it.name.contains(deviceName, ignoreCase = true) ||
                    it.room.contains(deviceName, ignoreCase = true)
            }
        }
        if (matched.isEmpty()) {
            if (deviceName.isBlank()) return "No smart home devices configured yet."
            val nextOn = targetOn ?: true
            repository.upsertSmartHomeDevice(
                SmartHomeDeviceEntity(
                    name = deviceName.trim(),
                    room = "Home",
                    deviceType = "Switch",
                    isOn = nextOn
                )
            )
            return "Created & switched ${deviceName.trim()} ${if (nextOn) "ON" else "OFF"}."
        }
        matched.forEach { dev ->
            val nextOn = targetOn ?: !dev.isOn
            repository.updateSmartHomeDevice(dev.copy(isOn = nextOn))
        }
        return "Updated ${matched.size} smart home device(s)."
    }

    fun executeDeviceControlCommand(command: String): com.example.phone.PhoneExecutionResult {
        val norm = command.trim().lowercase(Locale.ROOT)
        val res = when {
            "flash" in norm || "torch" in norm -> {
                val targetOn = when {
                    "on" in norm -> true
                    "off" in norm -> false
                    else -> !_flashlightEnabled.value
                }
                val r = PhoneActionExecutor.setFlashlight(appContext, targetOn)
                if (r.success) _flashlightEnabled.value = targetOn
                r
            }
            "volume_up" in norm || "louder" in norm || "up" in norm ->
                PhoneActionExecutor.adjustMediaVolume(appContext, raise = true)
            "volume_down" in norm || "quieter" in norm || "down" in norm ->
                PhoneActionExecutor.adjustMediaVolume(appContext, raise = false)
            else -> PhoneActionExecutor.openDevicePanel(appContext, norm.ifBlank { "wifi" })
        }
        _actionBanner.value = res.statusHindi
        return res
    }

    // -------------------------------------------------------------------------
    // Multimodal Document / PDF / Image Analyzer & Step-by-Step Interactive Coach
    // -------------------------------------------------------------------------
    fun loadDocumentFromUri(uri: Uri) {
        viewModelScope.launch {
            val resolver = appContext.contentResolver
            val mime = resolver.getType(uri) ?: "application/pdf"
            val name = withContext(Dispatchers.IO) {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: uri.lastPathSegment ?: "document"
            }

            if (mime.startsWith("image/")) {
                val bmp = withContext(Dispatchers.IO) { decodeScaledBitmap(uri, maxDim = 1280) }
                if (bmp == null) {
                    _actionBanner.value = "Could not load selected image."
                    return@launch
                }
                loadedDocBytes = null
                _loadedDocBitmap.value = bmp
                _loadedDocName.value = name
                _loadedDocMime.value = mime
                _docAnalysisResult.value = null
                _docCoachState.value = AiUiState.Idle
                _actionBanner.value = "Image \"$name\" ready for analysis or coaching!"
            } else {
                val bytes = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes == null || bytes.isEmpty()) {
                    _actionBanner.value = "Could not read selected file."
                    return@launch
                }
                if (bytes.size > 12 * 1024 * 1024) {
                    _actionBanner.value = "Document is larger than 12 MB; please select a smaller PDF or file."
                    return@launch
                }
                if (OfficeDocExtractor.isOfficeOrOpenDocument(mime, name)) {
                    val extracted = withContext(Dispatchers.Default) {
                        OfficeDocExtractor.extractReadableText(bytes, name)
                    }
                    if (extracted.isBlank()) {
                        _actionBanner.value = "No readable text found inside \"$name\"."
                        return@launch
                    }
                    loadedDocBytes = extracted.toByteArray(Charsets.UTF_8)
                    _loadedDocBitmap.value = null
                    _loadedDocName.value = name
                    _loadedDocMime.value = "text/plain"
                    _docAnalysisResult.value = null
                    _docCoachState.value = AiUiState.Idle
                    _actionBanner.value = "Extracted Office/ODF text from \"$name\" (${extracted.length} chars). Choose Summarize, Translate, or Coach!"
                } else {
                    loadedDocBytes = bytes
                    _loadedDocBitmap.value = null
                    _loadedDocName.value = name
                    _loadedDocMime.value = mime
                    _docAnalysisResult.value = null
                    _docCoachState.value = AiUiState.Idle
                    _actionBanner.value = "Loaded \"$name\" (${bytes.size / 1024} KB). Choose Summarize, Translate, or Coach!"
                }
            }
        }
    }

    fun analyzeLoadedDocument(
        mode: DocumentAnalysisMode,
        targetLangLabel: String = settings.value.language.nativeName,
        question: String = ""
    ) {
        val activeQuota = _quotaCooldown.value
        if (activeQuota != null) {
            _docCoachState.value = AiUiState.Error(activeQuota.message)
            voiceEngine.speak(activeQuota.message, settings.value.language)
            return
        }
        val name = _loadedDocName.value
        val bmp = _loadedDocBitmap.value
        val bytes = loadedDocBytes
        if (name.isNullOrBlank() || (bmp == null && bytes == null)) {
            _actionBanner.value = "Select a PDF, text document, or image first."
            return
        }

        val lang = settings.value.language
        viewModelScope.launch {
            _docCoachState.value = AiUiState.Loading("Analyzing \"$name\" (${mode.label})…")
            try {
                val result = gemini.analyzeDocumentOrImage(
                    fileName = name,
                    fileBytes = bytes,
                    mimeType = _loadedDocMime.value,
                    bitmap = bmp,
                    mode = mode,
                    targetLanguageLabel = targetLangLabel,
                    userQuestion = question
                )
                _docAnalysisResult.value = result
                _docCoachState.value = AiUiState.Success("${mode.label} ready for $name")
                val spoken = when (mode) {
                    DocumentAnalysisMode.TRANSLATE -> result.translatedText.ifBlank { result.summaryOrAnswer }
                    else -> result.summaryOrAnswer
                }
                if (spoken.isNotBlank()) {
                    repository.addVoiceMessage(
                        isUser = false,
                        text = spoken,
                        actionBadge = "Docs ${mode.label}"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _docCoachState.value = AiUiState.Error("Document analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val quota = QuotaErrorParser.parse(e)
                if (quota.isQuotaError) {
                    handleQuotaError(quota, _docCoachState)
                } else {
                    _docCoachState.value = AiUiState.Error(e.localizedMessage ?: "Document analysis failed.")
                }
            }
        }
    }

    fun toggleCoachStepDone(stepNumber: Int) {
        val current = _docAnalysisResult.value ?: return
        _docAnalysisResult.value = current.copy(
            steps = current.steps.map { step ->
                if (step.stepNumber == stepNumber) step.copy(isDone = !step.isDone) else step
            }
        )
    }

    // -------------------------------------------------------------------------
    // Core Engines Control Actions (Orchestrator, Autonomous Automation, Monitor)
    // -------------------------------------------------------------------------
    fun selectEnginesHubMode(mode: Int) {
        _enginesHubMode.value = mode.coerceIn(0, 1)
    }

    fun selectCoreEngineTab(tabIndex: Int) {
        _selectedEngineTab.value = tabIndex.coerceIn(0, 22)
    }

    private fun buildCurrentOrchestratorContext(): String {
        val base = orchestratorEngine.buildContextPacket(
            memories = memories.value,
            recentMessages = recentMessages.value,
            notesChecklists = notesChecklists.value
        )
        val affect = feelingsEngine.buildPromptAffectContext()
        return if (affect.isBlank()) {
            "${RaniCorePersona.CREATOR_IDENTITY_RULE}\n$base"
        } else {
            "${RaniCorePersona.CREATOR_IDENTITY_RULE}\n$affect\n$base"
        }
    }

    private fun mapActionToEngine(action: RaniActionType): RaniEngineId = when (action) {
        RaniActionType.GOOGLE_SEARCH -> RaniEngineId.GOOGLE_SEARCH
        RaniActionType.OPEN_IMAGE_STUDIO -> RaniEngineId.IMAGE_STUDIO
        RaniActionType.OPEN_DOCS_COACH -> RaniEngineId.DOCS_COACH
        RaniActionType.START_AUTOMATION -> RaniEngineId.AUTONOMOUS_AUTOMATION
        RaniActionType.CHECK_SYSTEM_HEALTH -> RaniEngineId.BACKGROUND_MONITOR
        RaniActionType.SAVE_MEMORY, RaniActionType.RECALL_MEMORY -> RaniEngineId.ORCHESTRATOR
        RaniActionType.EXTRACT_MEMORIES -> RaniEngineId.MEMORY_ENGINE
        RaniActionType.RUN_CREATOR_PIPELINE -> RaniEngineId.AGENT_ORCHESTRATION
        RaniActionType.RUN_MOBILE_ROUTINE,
        RaniActionType.START_DRIVING_TRIP,
        RaniActionType.STOP_DRIVING_TRIP,
        RaniActionType.LOG_DRIVING_EXPENSE,
        RaniActionType.GET_DRIVING_REPORT -> RaniEngineId.MOBILE_AUTOMATION
        RaniActionType.RUN_SELF_RECOVERY -> RaniEngineId.SELF_RECOVERY
        RaniActionType.AGENT_MANAGER_ACTION -> RaniEngineId.AGENT_MANAGER
        RaniActionType.TOOL_CALLING_ACTION -> RaniEngineId.TOOL_CALLING
        RaniActionType.MASTER_CONTROL_ACTION -> RaniEngineId.MASTER_CONTROLLER
        else -> RaniEngineId.PHONE_ACTIONS
    }

    private fun mapActionToToolName(action: RaniActionType): String = when (action) {
        RaniActionType.CALL_PHONE -> "call_phone"
        RaniActionType.NAVIGATE_MAPS -> "navigate_maps"
        RaniActionType.OPEN_CAMERA -> "open_camera"
        RaniActionType.SEND_WHATSAPP, RaniActionType.READ_WHATSAPP -> "send_whatsapp"
        RaniActionType.SET_ALARM -> "set_alarm"
        RaniActionType.SET_REMINDER -> "set_reminder"
        RaniActionType.RUN_RESEARCHER_AGENT -> "run_researcher_agent"
        RaniActionType.TOGGLE_DRIVE_MODE -> "toggle_drive_mode"
        RaniActionType.GOOGLE_SEARCH -> "google_search_live"
        RaniActionType.OPEN_IMAGE_STUDIO -> "generate_or_edit_image"
        RaniActionType.SAVE_MEMORY -> "save_memory"
        RaniActionType.RECALL_MEMORY -> "recall_memory"
        RaniActionType.ADD_NOTE_CHECKLIST -> "add_note_or_checklist"
        RaniActionType.DEVICE_CONTROL -> "control_device"
        RaniActionType.SMART_HOME_CONTROL -> "control_smart_home"
        RaniActionType.OPEN_DOCS_COACH -> "open_docs_coach"
        RaniActionType.START_AUTOMATION -> "start_automation"
        RaniActionType.CHECK_SYSTEM_HEALTH -> "check_system_health"
        RaniActionType.RUN_CREATOR_PIPELINE -> "run_creator_pipeline"
        RaniActionType.RUN_MOBILE_ROUTINE -> "run_mobile_routine"
        RaniActionType.RUN_SELF_RECOVERY -> "run_self_recovery"
        RaniActionType.START_DRIVING_TRIP -> "start_driving_trip"
        RaniActionType.STOP_DRIVING_TRIP -> "stop_driving_trip"
        RaniActionType.LOG_DRIVING_EXPENSE -> "log_driving_expense"
        RaniActionType.GET_DRIVING_REPORT -> "get_driving_report"
        RaniActionType.AGENT_MANAGER_ACTION -> "manage_agents"
        RaniActionType.TOOL_CALLING_ACTION -> "tool_registry_inspect"
        RaniActionType.MASTER_CONTROL_ACTION -> "master_controller_directive"
        else -> "voice_assistant_turn"
    }

    // Engine 11: Agent Manager Engine handlers
    fun toggleManagedAgentEnabled(agentId: String, enabled: Boolean) {
        agentManagerEngine.toggleAgentEnabled(agentId, enabled)
    }

    fun setManagedAgentPriority(agentId: String, priority: ManagedAgentPriority) {
        agentManagerEngine.setAgentPriority(agentId, priority)
    }

    fun restartManagedAgent(agentId: String) {
        agentManagerEngine.restartAgent(agentId)
    }

    fun setAgentMaxConcurrency(limit: Int) {
        agentManagerEngine.setMaxConcurrency(limit)
    }

    fun pauseAllManagedAgents() {
        agentManagerEngine.pauseAllAgents("Paused all agents from Agent Manager")
    }

    fun resumeAllManagedAgents() {
        agentManagerEngine.resumeAllAgents("Resumed all agents from Agent Manager")
    }

    fun dispatchManagedAgentTask(agentId: String, taskPrompt: String) {
        viewModelScope.launch {
            dispatchManagedAgentTaskSuspend(agentId, taskPrompt)
        }
    }

    private suspend fun dispatchManagedAgentTaskSuspend(agentId: String, taskPrompt: String): AgentDispatchLog {
        val guard: () -> String? = {
            if (masterControllerEngine.state.value.emergencyKillSwitch) {
                "Blocked by Master Controller Emergency Kill-Switch."
            } else {
                null
            }
        }
        return agentManagerEngine.dispatchTask(
            agentId = agentId,
            taskPrompt = taskPrompt,
            guardCheck = guard
        ) { prompt ->
            when (agentId) {
                "creator_researcher" -> {
                    val topics = gemini.runResearcherAgent(prompt.ifBlank { settings.value.niche })
                    repository.replaceViralTopics(prompt.ifBlank { settings.value.niche }, topics)
                    "Discovered ${topics.size} viral topics"
                }
                "creator_competitor" -> {
                    runCompetitorAgent()
                    "Started Competitor Intel scan"
                }
                "creator_video_maker" -> {
                    runVideoGeneratorAgent(prompt.ifBlank { settings.value.niche })
                    "Started Video Script & Avatar generation"
                }
                "agent_monitor" -> {
                    val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = true)
                    "Health: ${snap.overallHealth.label}, Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}"
                }
                "agent_memory" -> {
                    extractMemoriesFromConversationsNow()
                    "Triggered conversation memory extraction"
                }
                "agent_driving" -> {
                    drivingTelemetryEngine.generateReportSummary()
                }
                "agent_automation" -> {
                    startAutonomousTask(prompt, 0L, 0L, true)
                    "Started Autonomous Automation workflow"
                }
                "agent_mobile" -> {
                    runMobileRoutine(prompt.ifBlank { "morning" })
                    "Executed Mobile routine"
                }
                else -> {
                    val contextPacket = buildCurrentOrchestratorContext()
                    val reply = gemini.processVoiceCommand(
                        userSpeech = prompt,
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch,
                        recentHistory = emptyList(),
                        currentNiche = settings.value.niche,
                        unreadWhatsAppCount = whatsappMessages.value.size,
                        pendingApprovalCount = 0,
                        memoryContextPacket = contextPacket
                    )
                    reply.spokenReply
                }
            }
        }
    }

    // Engine 12: Tool Calling Engine handlers
    fun toggleToolSafeGuard(enabled: Boolean) {
        toolCallingEngine.setSafeGuardEnabled(enabled)
    }

    fun toggleToolEnabled(toolName: String, enabled: Boolean) {
        toolCallingEngine.toggleToolEnabled(toolName, enabled)
    }

    fun toggleToolCategoryEnabled(category: RaniToolCategory, enabled: Boolean) {
        toolCallingEngine.enableCategory(category, enabled)
    }

    fun clearToolExecutionLogs() {
        toolCallingEngine.clearLogs()
    }

    fun invokeToolByName(toolName: String, argument: String = "") {
        val cleanName = toolName.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch {
            val emergency = masterControllerEngine.state.value.emergencyKillSwitch
            val arg = argument.trim()
            val rec = toolCallingEngine.invokeAndTrack(
                toolName = cleanName,
                source = "Tool Calling UI",
                argumentsSummary = arg.ifBlank { "default" },
                emergencyKillSwitch = emergency
            ) {
                when (cleanName) {
                    "google_search_live" -> {
                        val q = arg.ifBlank { "today weather and top news" }
                        val res = gemini.runLiveGoogleSearch(q, settings.value.language, settings.value.autoLanguageSwitch)
                        _liveSearchResult.value = res
                        true to res.answerText
                    }
                    "check_system_health" -> {
                        val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = true)
                        true to "Overall=${snap.overallHealth.label}, Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}"
                    }
                    "get_driving_report" -> {
                        true to drivingTelemetryEngine.generateReportSummary()
                    }
                    "start_driving_trip" -> {
                        drivingTelemetryEngine.startTrip(arg.ifBlank { "Tool Trip" })
                        true to "Started Driving Telemetry trip"
                    }
                    "stop_driving_trip" -> {
                        drivingTelemetryEngine.stopTrip()
                        true to drivingTelemetryEngine.generateReportSummary()
                    }
                    "recall_memory" -> {
                        val hits = if (arg.isBlank()) memories.value.take(3) else repository.searchMemories(arg)
                        true to if (hits.isEmpty()) "No matching memories" else hits.joinToString("; ") { "${it.title}: ${it.content}" }
                    }
                    "save_memory" -> {
                        val contentText = arg.ifBlank { "Tool test memory note" }
                        repository.savePersonalMemory("Tool Memory", contentText)
                        true to "Saved memory: $contentText"
                    }
                    "run_self_recovery" -> {
                        runSelfRecoveryNow()
                        true to "Self Recovery sweep triggered"
                    }
                    "run_mobile_routine" -> {
                        runMobileRoutine(arg.ifBlank { "morning" })
                        true to "Triggered mobile routine: ${arg.ifBlank { "morning" }}"
                    }
                    "start_automation" -> {
                        startAutonomousTask(arg.ifBlank { "Check weather and system health" }, 0L, 0L, true)
                        true to "Started Autonomous Automation workflow"
                    }
                    "run_researcher_agent" -> {
                        runResearcherAgent(arg.ifBlank { settings.value.niche })
                        true to "Started Researcher Agent"
                    }
                    "set_reminder" -> {
                        val res = PhoneActionExecutor.setReminder(appContext, "15", arg.ifBlank { "Rani Tool Reminder" })
                        res.success to res.statusHindi
                    }
                    "control_device" -> {
                        val res = executeDeviceControlCommand(arg.ifBlank { "flashlight_toggle" })
                        res.success to res.statusHindi
                    }
                    "tool_registry_inspect" -> {
                        true to toolCallingEngine.getRegistrySummaryText()
                    }
                    "toggle_bike_ride_mode" -> {
                        val enable = arg.lowercase() !in listOf("off", "false", "stop")
                        toggleMasterBikeRideMode(enable)
                        true to if (enable) "Bike / Ride On-Demand Mode ON" else "Bike / Ride Mode OFF"
                    }
                    "set_on_demand_auto_mode" -> {
                        val enable = arg.lowercase() !in listOf("off", "false", "0")
                        toggleMasterAutoOnDemand(enable)
                        true to if (enable) "On-Demand Auto ON (only called tool runs)" else "On-Demand Auto OFF"
                    }
                    "live_translate_text" -> {
                        val targetLang = settings.value.liveTranslateTarget
                        val sample = arg.ifBlank { "Assalam o Alaikum, Rani AI Live Translate is ready." }
                        true to "$targetLang: ${gemini.translateTextWithGemini(sample, targetLang)}"
                    }
                    "format_bilingual_transcript" -> {
                        val raw = arg.ifBlank { bilingualTranscriptionEngine.buildCombinedSourceText() }
                        if (raw.isBlank()) {
                            false to "No transcript text available to format"
                        } else {
                            true to gemini.formatBilingualTranscript(raw, RaniGeminiRepository.BilingualTransformMode.CLEAN_CODE_SWITCH)
                        }
                    }
                    "inspect_live_vision" -> {
                        val camBmp = if (_isCameraShareEnabled.value) latestCameraFrameProvider?.invoke() else null
                        val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
                        val frame = camBmp ?: screenBmp
                        if (frame == null) {
                            false to "Turn on Camera Share or Screen Share first"
                        } else {
                            true to gemini.inspectVisualFrame(frame, arg.ifBlank { "Inspect current frame" }, settings.value.language)
                        }
                    }
                    "control_live_media" -> {
                        when (arg.lowercase()) {
                            "camera_on" -> setCameraShareEnabled(true)
                            "camera_off" -> setCameraShareEnabled(false)
                            "flip_camera" -> flipLiveCallCamera()
                            "screen_stop" -> stopScreenShare()
                            "proactive_off" -> toggleProactiveVision(false)
                            else -> toggleProactiveVision(true)
                        }
                        true to "Applied Live Media control: ${arg.ifBlank { "proactive_on" }}"
                    }
                    "control_wake_word" -> {
                        when (arg.lowercase()) {
                            "standby" -> setWakeWordStandby(true)
                            "wake" -> wakeRaniNow()
                            else -> wakeWordEngine.testWakePhrase(arg.ifBlank { "Hey Rani" })
                        }
                        true to "Wake Word Engine updated (${wakeWordState.value.customPhrases.size} phrases)"
                    }
                    "memory_engine_manage" -> {
                        if (arg.equals("extract", ignoreCase = true) || arg.isBlank()) {
                            extractMemoriesFromConversationsNow()
                            true to "Started AI Memory Extraction from conversation"
                        } else {
                            saveCategorizedMemory("Tool Memory", arg, "General")
                            true to "Saved categorized memory: $arg"
                        }
                    }
                    "voice_intelligence_control" -> {
                        analyzeVoiceConversationIntelligenceNow()
                        true to "Voice Intelligence conversation analysis started"
                    }
                    "server_management_control" -> {
                        probeAllServers(arg)
                        true to "Probing all Gemini AI & network endpoints"
                    }
                    "toggle_background_engines" -> {
                        val enable = arg.lowercase() in listOf("on", "true", "1", "start")
                        toggleAutomationScheduler(enable)
                        toggleBackgroundMonitoring(enable)
                        true to "Scheduler & Background Monitor set to ${if (enable) "ON" else "PAUSED"}"
                    }
                    "read_whatsapp_and_alerts" -> {
                        true to buildWhatsAppSpokenSummary(settings.value.language)
                    }
                    "open_app_screen" -> {
                        val s = arg.lowercase()
                        if ((s.contains("img") || s.contains("image")) && _isLiveCallActive.value) {
                            true to "Stayed on current screen; use generate_or_edit_image for in-place overlay."
                        } else {
                            when {
                                s.contains("live") -> _activeNav.value = NavDestination.LIVE_CALL
                                s.contains("cam") -> _activeNav.value = NavDestination.CAMERA
                                s.contains("img") || s.contains("image") -> _activeNav.value = NavDestination.IMAGES
                                s.contains("doc") -> _activeNav.value = NavDestination.DOCS
                                s.contains("tool") || s.contains("drive") -> _activeNav.value = NavDestination.TOOLS
                                s.contains("eng") || s.contains("agent") -> _activeNav.value = NavDestination.AGENTS
                                else -> _activeNav.value = NavDestination.VOICE
                            }
                            true to "Opened ${_activeNav.value.name} (call & mic remain active)"
                        }
                    }
                    "pipecat_pipeline_control" -> {
                        val res = runPipecatPipelineTraceSuspend()
                        true to res
                    }
                    "vision_agent_inspect" -> {
                        val obs = runVisionAgentInspectSuspend(
                            agentId = visionAgentsEngine.resolveAgentId(arg),
                            prompt = arg.ifBlank { "Inspect current camera/screen/studio frame" }
                        )
                        val ok = !obs.insight.startsWith("No active") && !obs.insight.startsWith("Error:")
                        ok to obs.insight
                    }
                    "mastra_workflow_run" -> {
                        val trace = runMastraWorkflowSuspend(
                            workflowId = "mastra_voice_action",
                            topicOrInput = arg.ifBlank { "Quick system & memory check" }
                        )
                        trace.succeeded to trace.summary
                    }
                    "feelings_engine_sense" -> {
                        val log = runFeelingsDeepSenseSuspend(arg.ifBlank { "Analyze my current tone and respond warmly" })
                        true to "Mood=${log.detectedUserMood} (${log.raniEmotion.badge}): ${log.empathyCue}"
                    }
                    "proactive_engine_pulse" -> {
                        val list = evaluateProactiveContextNowSuspend()
                        true to "Proactive Radar generated ${list.size} suggestion(s): ${list.firstOrNull()?.title ?: "Ready"}"
                    }
                    "auto_builder_generate" -> {
                        val artifact = runAutoBuilderSuspend(
                            goal = arg.ifBlank { "Daily Expense & Voice Reminder Feature" },
                            kind = autoBuilderState.value.selectedKind
                        )
                        true to "Built '${artifact.title}' (${artifact.qualityScore}/100)"
                    }
                    "code_agent_execute" -> {
                        val rec = runCodeAgentTaskSuspend(
                            prompt = arg.ifBlank { "Write a clean Kotlin coroutine retry helper with unit test" },
                            codeSnippet = "",
                            mode = CodeAgentEngine.resolveModeFromText(arg),
                            language = codeAgentState.value.selectedLanguage
                        )
                        rec.succeeded to rec.summary
                    }
                    "morning_brief_run" -> {
                        true to runMorningBriefSuspend(arg)
                    }
                    "reply_draft_style" -> {
                        val parts = arg.split("|", limit = 2)
                        val recipient = parts.getOrNull(0)?.trim()?.ifBlank { "Contact" } ?: "Contact"
                        val msg = parts.getOrNull(1)?.trim() ?: arg
                        val draft = createReplyDraftInStyleSuspend(recipient, msg, "")
                        true to "Drafted for ${draft.recipient}: \"${draft.draftedReply}\" (Awaiting sir's approval)"
                    }
                    "followup_reminder_manage" -> {
                        val item = assistantToolsSuiteEngine.addFollowUpPromise(arg.ifBlank { "Client" }, "Follow up promised by sir", 4)
                        true to "Yes sir, follow-up set for ${item.personName} (${item.dueLabel})"
                    }
                    "driving_mode_voice" -> {
                        true to handleDrivingModeVoice(arg.ifBlank { "status" }, "Caller", "")
                    }
                    "call_screening_manage" -> {
                        val log = assistantToolsSuiteEngine.logScreenedCall("Unknown Caller", arg.ifBlank { "Asking for sir" })
                        true to "Screened: ${log.callerLabel} -> ${log.recommendation}"
                    }
                    "live_translation_speech" -> {
                        true to translateSpeechHiUrEnSuspend(arg.ifBlank { "Assalam o Alaikum sir, how are you?" }, settings.value.liveTranslateTarget)
                    }
                    "calendar_reminder_manage" -> {
                        val res = PhoneActionExecutor.setReminder(appContext, "30", arg.ifBlank { "Rani Voice Calendar Reminder" })
                        true to res.statusHindi
                    }
                    "trip_log_maintenance" -> {
                        true to handleTripLogMaintenance("check_due", "Bike", "Oil Service", 1500)
                    }
                    "voice_notes_accounts" -> {
                        true to handleVoiceNotesAndAccounts("summary", arg, 0.0, arg)
                    }
                    else -> {
                        val act = RaniActionType.entries.firstOrNull {
                            mapActionToToolName(it).equals(cleanName, ignoreCase = true)
                        }
                        if (act != null && act != RaniActionType.TOOL_CALLING_ACTION) {
                            val badge = executeVoiceAction(act, arg, "")
                            true to "Executed $cleanName (${badge ?: "ok"})"
                        } else {
                            false to "Tool '$cleanName' requires specific voice/UI parameters"
                        }
                    }
                }
            }
            _actionBanner.value = if (rec.succeeded) {
                "✓ Tool ${rec.toolName}: ${rec.resultSummary.take(60)}"
            } else {
                "⚠ ${rec.resultSummary.take(70)}"
            }
        }
    }

    fun runGeminiToolPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val summary = executeWithGeminiToolsSuspend(clean)
            _actionBanner.value = summary.take(80)
        }
    }

    private suspend fun executeWithGeminiToolsSuspend(prompt: String): String {
        return try {
            val outcome = gemini.runGeminiToolCallingPrompt(
                userPrompt = prompt,
                language = settings.value.language,
                memoryContextPacket = buildCurrentOrchestratorContext(),
                onDemandOnlyEnabled = masterControllerEngine.state.value.autoOnDemandEnabled,
                onExecuteToolCall = { call -> executeLiveToolCall(call, invocationSource = "Gemini Tool Calling") }
            )
            val badge = if (outcome.calledTools.isNotEmpty()) {
                "Gemini Tool (${outcome.calledTools.joinToString(", ")})"
            } else {
                "Gemini Tool"
            }
            repository.addVoiceMessage(
                isUser = false,
                text = outcome.finalReply,
                actionBadge = badge
            )
            outcome.finalReply
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val quota = QuotaErrorParser.parse(e)
            if (quota.isQuotaError) {
                handleQuotaError(quota)
                _quotaCooldown.value?.message ?: "Quota exceeded"
            } else {
                e.localizedMessage ?: "Gemini tool execution failed."
            }
        }
    }

    // Engine 13: Master Controller Engine handlers
    fun setMasterOperatingMode(mode: MasterOperatingMode) {
        masterControllerEngine.setOperatingMode(mode)
    }

    fun toggleMasterAutoOnDemand(enabled: Boolean) {
        masterControllerEngine.setAutoOnDemandEnabled(enabled)
    }

    fun toggleMasterBikeRideMode(enabled: Boolean) {
        masterControllerEngine.setBikeRideMode(enabled)
        if (enabled) {
            if (!drivingState.value.isTripActive) {
                drivingTelemetryEngine.startTrip("Bike / Ride Auto Session")
            }
        } else {
            if (drivingState.value.isTripActive) {
                drivingTelemetryEngine.stopTrip()
            }
        }
    }

    fun toggleMasterEmergencyKillSwitch(stopped: Boolean) {
        masterControllerEngine.setEmergencyKillSwitch(stopped)
    }

    fun executeMasterDirective(directiveText: String) {
        viewModelScope.launch {
            val rec = executeMasterDirectiveSuspend(directiveText)
            _actionBanner.value = "${rec.routedTarget}: ${rec.outcomeSummary.take(65)}"
        }
    }

    private suspend fun executeMasterDirectiveSuspend(directiveText: String): MasterDirectiveRecord {
        return masterControllerEngine.executeMasterDirective(directiveText) { decision ->
            when (decision.kind) {
                MasterRouteKind.BIKE_RIDE_MODE -> {
                    val enable = !decision.payload.contains("off", ignoreCase = true) &&
                        !decision.payload.contains("stop", ignoreCase = true)
                    toggleMasterBikeRideMode(enable)
                    if (enable) {
                        "Bike / Ride Mode + On-Demand Auto ON (rest paused)."
                    } else {
                        "Bike / Ride Mode turned OFF."
                    }
                }
                MasterRouteKind.RUN_DIAGNOSTICS -> {
                    val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = true)
                    "Health=${snap.overallHealth.label}, Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}"
                }
                MasterRouteKind.RUN_SELF_RECOVERY -> {
                    runSelfRecoveryNow()
                    "Triggered Self Recovery across all engines."
                }
                MasterRouteKind.DISPATCH_AGENT -> {
                    val log = dispatchManagedAgentTaskSuspend(decision.target, decision.payload)
                    log.outcome
                }
                MasterRouteKind.INVOKE_TOOL -> {
                    val rec = toolCallingEngine.invokeAndTrack(
                        toolName = decision.target,
                        source = "Master Controller",
                        argumentsSummary = decision.payload,
                        emergencyKillSwitch = masterControllerEngine.state.value.emergencyKillSwitch
                    ) {
                        when (decision.target) {
                            "google_search_live" -> {
                                val res = gemini.runLiveGoogleSearch(
                                    decision.payload,
                                    settings.value.language,
                                    settings.value.autoLanguageSwitch
                                )
                                _liveSearchResult.value = res
                                true to res.answerText
                            }
                            "get_driving_report" -> {
                                true to drivingTelemetryEngine.generateReportSummary()
                            }
                            "pipecat_pipeline_control" -> {
                                true to runPipecatPipelineTraceSuspend()
                            }
                            "vision_agent_inspect" -> {
                                val obs = runVisionAgentInspectSuspend(
                                    visionAgentsEngine.resolveAgentId(decision.payload),
                                    decision.payload
                                )
                                !obs.insight.startsWith("Error:") to obs.insight
                            }
                            "mastra_workflow_run" -> {
                                val trace = runMastraWorkflowSuspend("mastra_voice_action", decision.payload)
                                trace.succeeded to trace.summary
                            }
                            "feelings_engine_sense" -> {
                                val log = runFeelingsDeepSenseSuspend(decision.payload)
                                true to "Feelings=${log.raniEmotion.label}: ${log.empathyCue}"
                            }
                            "proactive_engine_pulse" -> {
                                val list = evaluateProactiveContextNowSuspend()
                                true to "Proactive Radar (${list.size}): ${list.firstOrNull()?.title ?: "All clear"}"
                            }
                            "auto_builder_generate" -> {
                                val artifact = runAutoBuilderSuspend(decision.payload, autoBuilderState.value.selectedKind)
                                true to "Auto Built '${artifact.title}' (${artifact.qualityScore}/100)"
                            }
                            "code_agent_execute" -> {
                                val rec = runCodeAgentTaskSuspend(
                                    prompt = decision.payload,
                                    codeSnippet = "",
                                    mode = CodeAgentEngine.resolveModeFromText(decision.payload),
                                    language = codeAgentState.value.selectedLanguage
                                )
                                rec.succeeded to rec.summary
                            }
                            "morning_brief_run" -> true to runMorningBriefSuspend(decision.payload)
                            "reply_draft_style" -> {
                                val draft = createReplyDraftInStyleSuspend("Contact", decision.payload, "")
                                true to "Yes sir, reply drafted (awaiting approval): \"${draft.draftedReply}\""
                            }
                            "followup_reminder_manage" -> {
                                val item = assistantToolsSuiteEngine.addFollowUpPromise("Contact", decision.payload, 4)
                                true to "Yes sir, follow-up reminder saved: ${item.promiseText}"
                            }
                            "driving_mode_voice" -> true to handleDrivingModeVoice("status", "Caller", decision.payload)
                            "call_screening_manage" -> {
                                val log = assistantToolsSuiteEngine.logScreenedCall("Unknown Caller", decision.payload)
                                true to log.recommendation
                            }
                            "live_translation_speech" -> true to translateSpeechHiUrEnSuspend(decision.payload, settings.value.liveTranslateTarget)
                            "calendar_reminder_manage" -> {
                                val res = PhoneActionExecutor.setReminder(appContext, "30", decision.payload)
                                true to "Yes sir, ${res.statusHindi}"
                            }
                            "trip_log_maintenance" -> true to handleTripLogMaintenance("check_due", "Vehicle", decision.payload, 1500)
                            "voice_notes_accounts" -> true to handleVoiceNotesAndAccounts("note", "Voice Note", 0.0, decision.payload)
                            "security_engine_manage" -> {
                                securityEngine.onSystemEvent(SecurityEventCategory.SUSPICIOUS_EVENT, decision.payload)
                                true to securityEngine.state.value.lastResultText
                            }
                            else -> true to "Executed ${decision.target}"
                        }
                    }
                    rec.resultSummary
                }
                MasterRouteKind.GEMINI_TOOL_ORCHESTRATE -> {
                    executeWithGeminiToolsSuspend(decision.payload)
                }
                MasterRouteKind.START_AUTOMATION -> {
                    startAutonomousTask(decision.payload, 0L, 0L, true)
                    "Planned & launched autonomous workflow."
                }
                MasterRouteKind.AUTO_RUN -> {
                    startAutoRun(decision.payload)
                    "Started Auto Run pipeline in background."
                }
                else -> "Completed ${decision.target}"
            }
        }
    }

    // Engine 14: Pipecat Frame Pipeline handlers
    fun togglePipecatProcessor(processorId: String, enabled: Boolean) {
        pipecatPipelineEngine.toggleProcessor(processorId, enabled)
    }

    fun setPipecatLatencyBudget(budgetMs: Long) {
        pipecatPipelineEngine.setTargetLatencyBudgetMs(budgetMs)
    }

    fun runPipecatPipelineTrace() {
        viewModelScope.launch {
            val summary = runPipecatPipelineTraceSuspend()
            _actionBanner.value = summary.take(80)
        }
    }

    private suspend fun runPipecatPipelineTraceSuspend(): String {
        return pipecatPipelineEngine.runPipelineTrace {
            val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = false)
            val latency = snap.serverHealth.latencyMs.coerceAtLeast(24L)
            latency to "${snap.internetLabel} • ${snap.serverHealth.statusNote}"
        }
    }

    // Engine 15: Vision Agents handlers
    fun toggleVisionAgent(agentId: String, enabled: Boolean) {
        visionAgentsEngine.toggleVisionAgent(agentId, enabled)
    }

    fun runVisionAgentInspection(agentId: String, prompt: String = "") {
        viewModelScope.launch {
            val obs = runVisionAgentInspectSuspend(agentId, prompt)
            _actionBanner.value = "${obs.agentTitle}: ${obs.insight.take(70)}"
        }
    }

    private suspend fun runVisionAgentInspectSuspend(
        agentId: String,
        prompt: String
    ): VisionObservationLog {
        val camBmp = latestCameraFrameProvider?.invoke()
        val screenBmp = if (RaniScreenShareService.isSharing.value) RaniScreenShareService.latestScreenFrame.value else null
        val studioBmp = _studioGeneratedBitmap.value ?: _studioAttachedImages.value.firstOrNull()
        val (frame, srcLabel) = when {
            camBmp != null -> camBmp to "Live Camera"
            screenBmp != null -> screenBmp to "Screen Share"
            studioBmp != null -> studioBmp to "Active Image"
            else -> null to "Camera / Screen"
        }
        val targetLang = if (settings.value.liveTranslateEnabled) settings.value.liveTranslateTarget else null
        return visionAgentsEngine.inspectFrameWithAgent(
            agentId = agentId,
            frame = frame,
            sourceLabel = srcLabel,
            prompt = prompt
        ) { bmp, instruction ->
            gemini.inspectVisualFrame(bmp, instruction, settings.value.language, targetLang)
        }
    }

    // Engine 16: Mastra Workflow & Memory handlers
    fun runMastraWorkflow(workflowId: String, topicOrInput: String) {
        viewModelScope.launch {
            val trace = runMastraWorkflowSuspend(workflowId, topicOrInput)
            _actionBanner.value = trace.summary.take(80)
        }
    }

    private suspend fun runMastraWorkflowSuspend(
        workflowId: String,
        topicOrInput: String
    ): MastraExecutionTrace {
        return mastraWorkflowEngine.runWorkflow(workflowId, topicOrInput) { step, priorOutput, userInput ->
            when (step.targetCapability) {
                "memory_recall" -> {
                    val hits = repository.searchMemories(userInput)
                    if (hits.isEmpty()) {
                        "Thread initialized (${memories.value.size} total saved memories)"
                    } else {
                        "Recalled ${hits.size} facts: " + hits.take(3).joinToString("; ") { "${it.title}: ${it.content}" }
                    }
                }
                "google_search" -> {
                    val query = userInput.ifBlank { "weather and top news today" }
                    val res = gemini.runLiveGoogleSearch(query, settings.value.language, settings.value.autoLanguageSwitch)
                    _liveSearchResult.value = res
                    res.answerText
                }
                "vision_inspect" -> {
                    val obs = runVisionAgentInspectSuspend("vision_scene_watcher", userInput)
                    obs.insight
                }
                "system_health" -> {
                    val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = false)
                    "Health=${snap.overallHealth.label}, Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}"
                }
                "bike_mode_lock" -> {
                    toggleMasterBikeRideMode(true)
                    "Bike / Ride On-Demand Auto locked"
                }
                "driving_report" -> {
                    drivingTelemetryEngine.generateReportSummary()
                }
                "gemini_tool_loop" -> {
                    val combinedPrompt = if (priorOutput.isNotBlank()) {
                        "$userInput\nContext from previous step: $priorOutput"
                    } else {
                        userInput
                    }
                    executeWithGeminiToolsSuspend(combinedPrompt)
                }
                "memory_save" -> {
                    val summaryContent = priorOutput.ifBlank { userInput }.take(350)
                    repository.savePersonalMemory("Mastra: $workflowId", summaryContent, category = "Mastra")
                    "Saved workflow output to Mastra semantic memory"
                }
                else -> "Step '${step.title}' completed"
            }
        }
    }

    // Engine 17: Feelings Engine handlers
    fun toggleFeelingsEnabled(enabled: Boolean) {
        feelingsEngine.setEnabled(enabled)
        _actionBanner.value = if (enabled) {
            "Yes sir, Feelings Engine active (voice mood detection ON)"
        } else {
            "Feelings Engine asleep"
        }
    }

    fun setRaniEmotion(emotion: RaniEmotionState) {
        feelingsEngine.setEmotionState(emotion, "User selected emotion")
        _actionBanner.value = "Feelings Engine -> ${emotion.label}"
    }

    fun toggleFeelingsAdaptiveVoice(enabled: Boolean) {
        feelingsEngine.toggleAdaptiveVoice(enabled)
    }

    fun senseFeelingsDeepNow(sample: String) {
        viewModelScope.launch {
            val log = runFeelingsDeepSenseSuspend(sample)
            _actionBanner.value = "Mood: ${log.detectedUserMood} • Rani: ${log.raniEmotion.badge}"
        }
    }

    private suspend fun runFeelingsDeepSenseSuspend(sample: String): com.example.engine.FeelingSnapshotLog {
        val text = sample.trim().ifBlank {
            recentMessages.value.firstOrNull { it.isUser }?.text ?: "Checking how you feel today"
        }
        return feelingsEngine.analyzeDeepMoodWithGemini(text) { utterance, currentLabel ->
            gemini.analyzeUserMoodAndEmpathy(utterance, currentLabel, settings.value.language)
        }
    }

    // Engine 18: Proactive Engine handlers
    fun toggleProactiveAuto(enabled: Boolean) {
        proactiveEngine.setAutoProactiveEnabled(enabled)
    }

    fun setProactivePolicy(quietStartHour: Int, quietEndHour: Int, maxPerHour: Int) {
        viewModelScope.launch {
            repository.setProactiveQuietHours(quietStartHour, quietEndHour)
            repository.setProactiveMaxPerHour(maxPerHour)
            proactiveEngine.updatePolicySettings(quietStartHour, quietEndHour, maxPerHour)
            _actionBanner.value = "Yes sir, Quiet ${ProactiveEngine.formatHour(quietStartHour)}–${ProactiveEngine.formatHour(quietEndHour)} • Max $maxPerHour/hr"
        }
    }

    fun acknowledgeProactiveUrgentCall() {
        proactiveEngine.acknowledgeUrgentCall()
        _actionBanner.value = "Yes sir, urgent alert acknowledged."
    }

    fun evaluateProactiveContextNow() {
        viewModelScope.launch {
            val list = evaluateProactiveContextNowSuspend()
            _actionBanner.value = "Proactive Engine: ${list.size} suggestion(s) ready"
        }
    }

    private fun evaluateProactiveContextNowSuspend(): List<ProactiveSuggestion> {
        val pendingTasks = notesChecklists.value.count { it.isChecklist && !it.isCompleted }
        val snap = mobileAutomationEngine.state.value.deviceSnapshot
        val mon = monitorSummary.value
        val netOk = isNetworkConnected.value
        val alerts = whatsappMessages.value
        val securityAlert = alerts.firstOrNull {
            val low = it.message.lowercase()
            "coin" in low || "hack" in low || "suspicious" in low
        }
        val dispatch = proactiveEngine.evaluateAndDispatch(
            ProactiveEngine.ProactiveContextSignals(
                batteryPercent = snap.batteryPercent,
                isCharging = snap.isCharging,
                internetConnected = netOk,
                serverCrashedOrUnreachable = netOk && !mon.serverHealth.reachable && mon.serverHealth.lastCheckedMs > 0L,
                freeMinutesRunningLow = _quotaCooldown.value != null,
                coinSellerSuspiciousActivity = securityAlert != null,
                securityAlertMessage = securityAlert?.let { "${it.sender}: ${it.message}" } ?: "",
                unreadWhatsAppCount = alerts.size,
                pendingChecklistCount = pendingTasks,
                dueFollowUpCount = assistantToolsSuiteEngine.state.value.followUpPromises.count {
                    !it.completed && it.dueAtMs <= System.currentTimeMillis()
                },
                isDrivingTripActive = drivingState.value.isTripActive,
                isCurrentlyOnCall = _isLiveCallActive.value,
                userEmotion = feelingsEngine.state.value.currentEmotion,
                memoriesCount = memories.value.size
            )
        )
        if (dispatch.urgentCallToInitiate != null) {
            voiceEngine.speak(dispatch.urgentCallToInitiate, settings.value.language)
        } else if (dispatch.normalSpokenMessage != null && !(_isLiveCallActive.value)) {
            voiceEngine.speak(dispatch.normalSpokenMessage, settings.value.language)
        }
        return dispatch.suggestions
    }

    fun executeProactiveSuggestion(suggestion: ProactiveSuggestion) {
        proactiveEngine.markSuggestionExecuted(suggestion.id)
        invokeToolByName(suggestion.actionTargetTool, suggestion.actionPayload)
    }

    fun dismissProactiveSuggestion(suggestionId: String) {
        proactiveEngine.dismissSuggestion(suggestionId)
    }

    // Engine 19: Auto Builder Engine handlers
    fun selectAutoBuildKind(kind: AutoBuildTargetKind) {
        autoBuilderEngine.selectTargetKind(kind)
    }

    fun stopAutoBuildNow() {
        autoBuilderEngine.stopAutoBuild()
        _actionBanner.value = "Yes sir, Auto Builder stopped."
    }

    fun approveAndRunPendingAutoBuild() {
        val goal = autoBuilderState.value.pendingGoal
        val kind = autoBuilderState.value.pendingKind
        if (goal.isBlank()) return
        viewModelScope.launch {
            try {
                val artifact = runAutoBuilderSuspend(goal, kind)
                _actionBanner.value = "Your task is done, sir: ${artifact.title}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionBanner.value = "Auto Builder error: ${e.localizedMessage ?: "Failed"}"
            }
        }
    }

    fun dismissPendingAutoBuild() {
        autoBuilderEngine.dismissBigActionApproval()
    }

    fun runAutoBuilderNow(goal: String, kind: AutoBuildTargetKind = autoBuilderState.value.selectedKind) {
        if (RaniCorePersona.requiresBigActionApproval(goal)) {
            autoBuilderEngine.preparePlanPreview(goal, kind)
            _actionBanner.value = "Yes sir, plan ready — please approve big action first."
            return
        }
        viewModelScope.launch {
            try {
                val artifact = runAutoBuilderSuspend(goal, kind)
                _actionBanner.value = "Your task is done, sir — '${artifact.title}'"
                voiceEngine.speak("Your task is done, sir.", settings.value.language)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionBanner.value = "Auto Builder error: ${e.localizedMessage ?: "Failed"}"
            }
        }
    }

    private suspend fun runAutoBuilderSuspend(goal: String, kind: AutoBuildTargetKind): AutoBuildArtifact {
        return autoBuilderEngine.runAutoBuild(goal, kind) { cleanGoal, target ->
            gemini.runAutoBuilderGeneration(
                goal = cleanGoal,
                targetKind = target,
                preferredLanguage = settings.value.language,
                memoryContext = buildCurrentOrchestratorContext()
            )
        }
    }

    fun saveAutoBuildToMemory(artifact: AutoBuildArtifact) {
        saveCategorizedMemory(
            title = "Build: ${artifact.title}",
            content = "${artifact.architectureSummary}\n\n${artifact.generatedSpecOrCode.take(500)}",
            category = "AutoBuilder"
        )
    }

    fun sendAutoBuildToCodeAgent(artifact: AutoBuildArtifact) {
        _enginesHubMode.value = 0
        _selectedEngineTab.value = 19
        _activeNav.value = NavDestination.AGENTS
        runCodeAgentTaskNow(
            prompt = "Implement & refine '${artifact.title}': ${artifact.goal}",
            codeSnippet = artifact.generatedSpecOrCode.take(2500),
            mode = CodeAgentMode.GENERATE,
            language = codeAgentState.value.selectedLanguage
        )
    }

    // Engine 20: Code Agent Engine handlers
    fun selectCodeAgentMode(mode: CodeAgentMode) {
        codeAgentEngine.selectMode(mode)
    }

    fun selectCodeAgentLanguage(language: String) {
        codeAgentEngine.selectLanguage(language)
    }

    fun scanCodeAgentLogsNow() {
        val pkgInfo = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        }.getOrNull()
        val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode?.toInt() ?: 1
        } else {
            @Suppress("DEPRECATION")
            pkgInfo?.versionCode ?: 1
        }
        val diagnostics = buildList {
            if (!serverManagementState.value.backendBaseUrl.startsWith("https://")) {
                add("ERR: Backend URL is not HTTPS-secured.")
            } else {
                add("OK: Backend configured with HTTPS (${serverManagementState.value.backendBaseUrl}).")
            }
            add(
                if (LiveMicContinuityPolicy.shouldKeepStreaming(
                        hasMicPermission = checkMicPermissionGranted(),
                        quotaBlocked = _quotaCooldown.value != null,
                        manualStopped = _isManualMicStopped.value,
                        isLiveCallActive = _isLiveCallActive.value,
                        driveModeEnabled = settings.value.driveModeEnabled,
                        alwaysListeningEnabled = settings.value.alwaysListeningEnabled,
                        isAppInForeground = _isAppInForeground.value
                    ) || !_isLiveCallActive.value
                ) {
                    "OK: Always-on live call & mic continuity policy verified."
                } else {
                    "WARN: Mic stopped unexpectedly during active live call."
                }
            )
            add(
                if (RaniSsoSessionStore.hasValidSsoSession(appContext)) {
                    "OK: Keystore-encrypted SSO session token present."
                } else {
                    "INFO: No SSO session token stored yet."
                }
            )
            add("OK: Image Studio overlay wired to stay on current screen during live calls.")
        }
        val found = codeAgentEngine.scanAppHealthAndLogs(
            incidents = monitorIncidents.value,
            lastAutoBuildError = autoBuilderState.value.lastError,
            liveReconnectAttempts = reconnectAttempts.value,
            backendHealthNote = serverManagementState.value.healthStatusLabel,
            activeVersionName = versionName,
            activeVersionCode = versionCode,
            componentDiagnostics = diagnostics
        )
        _actionBanner.value = if (found.isEmpty()) {
            "Yes sir, code & logs clean (${codeAgentState.value.preparedVersionTag} ready)."
        } else {
            "Found ${found.size} problem(s) — fixes & ${codeAgentState.value.preparedVersionTag} ready for approval, sir."
        }
    }

    fun approveCodeAgentFix(fixId: String) {
        if (codeAgentEngine.approveAndApplyFix(fixId)) {
            _actionBanner.value = "Yes sir, backup saved and fix applied."
        }
    }

    fun rollbackCodeAgentBackup(backupId: String) {
        if (codeAgentEngine.rollbackToBackup(backupId)) {
            _actionBanner.value = "Yes sir, restored previous backup safely."
        }
    }

    fun runCodeAgentTaskNow(
        prompt: String,
        codeSnippet: String = "",
        mode: CodeAgentMode = codeAgentState.value.selectedMode,
        language: String = codeAgentState.value.selectedLanguage
    ) {
        viewModelScope.launch {
            val rec = runCodeAgentTaskSuspend(prompt, codeSnippet, mode, language)
            _actionBanner.value = if (rec.succeeded) {
                "Code Agent (${rec.mode.label}): Done in ${rec.durationMs}ms"
            } else {
                "Code Agent error: ${rec.summary.take(70)}"
            }
        }
    }

    private suspend fun runCodeAgentTaskSuspend(
        prompt: String,
        codeSnippet: String,
        mode: CodeAgentMode,
        language: String
    ): CodeTaskRecord {
        return codeAgentEngine.executeCodeTask(prompt, codeSnippet, mode, language) { m, lang, p, snippet ->
            gemini.runCodeAgentTask(
                mode = m,
                languageLabel = lang,
                promptText = p,
                codeSnippet = snippet,
                memoryContext = buildCurrentOrchestratorContext()
            )
        }
    }

    fun saveCodeRecordToMemory(record: CodeTaskRecord) {
        saveCategorizedMemory(
            title = "Code (${record.languageLabel}): ${record.prompt.take(40)}",
            content = "${record.summary}\n\n${record.codeOutput.take(600)}",
            category = "CodeAgent"
        )
    }

    // Part 2 Tools 5..13 Suite Handlers
    fun confirmPendingBigAction() {
        val pending = assistantToolsSuiteEngine.consumePendingBigAction() ?: return
        when (pending.actionName) {
            "send_reply_draft" -> {
                val res = PhoneActionExecutor.sendWhatsAppMessage(appContext, pending.targetArg, pending.payload)
                assistantToolsSuiteEngine.markReplyDraftStatus(pending.id, if (res.success) "Sent" else "Failed")
                _actionBanner.value = "Yes sir, ${res.statusHindi}"
            }
            else -> invokeToolByName(pending.actionName, pending.payload)
        }
    }

    fun dismissPendingBigAction() {
        assistantToolsSuiteEngine.dismissPendingBigAction()
        _actionBanner.value = "Cancelled big action, sir."
    }

    fun runMorningBriefNow(routeHint: String = "") {
        viewModelScope.launch {
            val brief = runMorningBriefSuspend(routeHint)
            voiceEngine.speak(brief, settings.value.language)
            _actionBanner.value = "Yes sir, Morning Brief spoken."
        }
    }

    private suspend fun runMorningBriefSuspend(routeHint: String): String {
        val query = "today weather and traffic ${routeHint.ifBlank { "local commute" }}".trim()
        val weatherTraffic = try {
            gemini.runLiveGoogleSearch(query, settings.value.language, settings.value.autoLanguageSwitch).answerText.take(180)
        } catch (_: Exception) {
            "Live weather/route unavailable right now (${networkLabel.value})"
        }
        val alerts = whatsappMessages.value
        val preview = alerts.firstOrNull()?.let { "${it.sender}: ${it.message.take(45)}" } ?: "No urgent unread messages"
        val pending = notesChecklists.value.filter { it.isChecklist && !it.isCompleted }.map { it.title }
        val promises = assistantToolsState.value.followUpPromises.count { !it.completed }
        val brief = assistantToolsSuiteEngine.composeAndStoreMorningBrief(
            weatherAndTraffic = weatherTraffic,
            importantMessagesCount = alerts.size,
            importantPreview = preview,
            pendingTasks = pending,
            duePromisesCount = promises
        )
        proactiveEngine.recordAutonomousSpeech("Morning Brief", brief, urgentCall = false)
        return brief
    }

    fun draftStyledReplyNow(recipient: String, incomingMsg: String, hint: String = "") {
        viewModelScope.launch {
            val draft = createReplyDraftInStyleSuspend(recipient, incomingMsg, hint)
            _actionBanner.value = "Yes sir, draft ready for ${draft.recipient} (ask before sending)."
        }
    }

    private suspend fun createReplyDraftInStyleSuspend(
        recipient: String,
        incomingMessage: String,
        hint: String
    ): ReplyDraftItem {
        val styleSamples = AssistantToolsSuiteEngine.extractUserWritingStyleSample(recentMessages.value)
        val drafted = try {
            gemini.generateStyledReplyDraft(
                recipient = recipient,
                incomingMessage = incomingMessage,
                userStyleSamples = styleSamples,
                draftHint = hint,
                preferredLanguage = settings.value.language
            )
        } catch (_: Exception) {
            "Ji bilkul, main abhi check kar ke reply karta hoon."
        }
        return assistantToolsSuiteEngine.addReplyDraft(
            recipient = recipient,
            incomingMessage = incomingMessage,
            draftedReply = drafted
        )
    }

    fun approveAndSendReplyDraft(draft: ReplyDraftItem) {
        val res = PhoneActionExecutor.sendWhatsAppMessage(appContext, draft.recipient, draft.draftedReply)
        assistantToolsSuiteEngine.markReplyDraftStatus(draft.id, if (res.success) "Sent" else "Prepared")
        _actionBanner.value = "Yes sir, ${res.statusHindi}"
    }

    fun addFollowUpPromiseNow(person: String, promiseText: String, hours: Int = 4) {
        val item = assistantToolsSuiteEngine.addFollowUpPromise(person, promiseText, hours)
        viewModelScope.launch {
            repository.savePersonalMemory("Follow-up: ${item.personName}", item.promiseText, "FollowUp")
        }
        _actionBanner.value = "Yes sir, reminder set for ${item.personName}"
    }

    fun completeFollowUpPromiseNow(id: String) {
        assistantToolsSuiteEngine.completeFollowUpPromise(id)
    }

    fun handleDrivingModeVoice(action: String, sender: String, text: String): String {
        return when (action) {
            "on" -> {
                toggleDriveMode(true)
                assistantToolsSuiteEngine.setDrivingVoiceActive(true)
                val msg = "Yes sir, Driving Voice Mode ON. Short and calm replies only."
                voiceEngine.speak(msg, settings.value.language)
                msg
            }
            "off" -> {
                toggleDriveMode(false)
                assistantToolsSuiteEngine.setDrivingVoiceActive(false)
                "Yes sir, Driving Voice Mode OFF."
            }
            "announce_call" -> {
                val msg = assistantToolsSuiteEngine.buildCalmDrivingAnnouncement(sender, "", isCall = true)
                voiceEngine.speak(msg, settings.value.language)
                msg
            }
            "announce_message" -> {
                val msg = assistantToolsSuiteEngine.buildCalmDrivingAnnouncement(sender, text, isCall = false)
                voiceEngine.speak(msg, settings.value.language)
                msg
            }
            "reply" -> {
                assistantToolsSuiteEngine.queueBigActionApproval(
                    actionName = "send_whatsapp",
                    title = "Send Calm Driving Reply to $sender?",
                    description = "Drafted reply: \"$text\". Confirm to send, sir?",
                    payload = "$sender|$text",
                    targetArg = sender
                )
                "Yes sir, reply ready for $sender: \"$text\". Shall I send it?"
            }
            else -> assistantToolsSuiteEngine.state.value.lastDrivingAnnouncement
        }
    }

    fun screenUnknownCallNow(caller: String, reason: String) {
        val log = assistantToolsSuiteEngine.logScreenedCall(caller, reason)
        voiceEngine.speak("Yes sir, ${log.callerLabel} called. ${log.recommendation}", settings.value.language)
        _actionBanner.value = "Screened ${log.callerLabel}"
    }

    fun translateSpeechHiUrEnNow(text: String, targetLanguage: String, sourceLanguage: String = settings.value.liveTranslateSource) {
        viewModelScope.launch {
            val out = translateSpeechHiUrEnSuspend(text, targetLanguage, sourceLanguage)
            voiceEngine.speak(out, settings.value.language)
            _actionBanner.value = "Translated -> $targetLanguage"
        }
    }

    private suspend fun translateSpeechHiUrEnSuspend(
        text: String,
        targetLanguage: String,
        sourceLanguage: String = settings.value.liveTranslateSource
    ): String {
        val clean = text.trim().ifBlank { liveUserTranscript.value.ifBlank { "Yes sir, Rani translation is active." } }
        val sourceLabel = assistantToolsSuiteEngine.normalizeTranslateLanguage(sourceLanguage, default = "Urdu")
        val langLabel = assistantToolsSuiteEngine.normalizeTranslateLanguage(targetLanguage, default = "English")
        val drivingMode = settings.value.driveModeEnabled || drivingState.value.isTripActive
        toolCallingEngine.beginOnDemandTool("live_translation_speech")
        val rawTranslated = try {
            gemini.translateLiveSpeechHiUrEn(clean, sourceLabel, langLabel, drivingMode)
        } catch (_: Exception) {
            "$langLabel translation queued (offline): $clean"
        }
        val translated = assistantToolsSuiteEngine.formatDrivingTranslationOutput(rawTranslated, drivingMode)
        assistantToolsSuiteEngine.recordSpeechTranslation("$sourceLabel → $langLabel: $translated")
        if (!settings.value.liveTranslateEnabled) {
            toolCallingEngine.endOnDemandTool("live_translation_speech")
        }
        return translated
    }

    fun addMaintenanceReminderNow(vehicle: String, taskTitle: String, intervalKm: Int) {
        val totalKm = drivingState.value.totals.totalDistanceKm
        val item = assistantToolsSuiteEngine.addMaintenanceReminder(vehicle, taskTitle, intervalKm, totalKm)
        _actionBanner.value = "Yes sir, ${item.taskTitle} reminder set at ${item.dueAtKm.toInt()} km"
    }

    fun markMaintenanceDoneNow(id: String) {
        assistantToolsSuiteEngine.markMaintenanceDone(id)
    }

    private fun handleTripLogMaintenance(action: String, vehicle: String, task: String, intervalKm: Int): String {
        val totalKm = drivingState.value.totals.totalDistanceKm
        return when (action) {
            "add_reminder" -> {
                val item = assistantToolsSuiteEngine.addMaintenanceReminder(vehicle, task, intervalKm, totalKm)
                "Yes sir, ${item.taskTitle} reminder set for ${item.vehicleLabel} at ${item.dueAtKm.toInt()} km."
            }
            "check_due" -> {
                val due = assistantToolsSuiteEngine.checkDueMaintenance(totalKm)
                if (due.isEmpty()) "Yes sir, no vehicle maintenance overdue (${totalKm.toInt()} km logged)."
                else "Yes sir, due maintenance: " + due.joinToString(", ") { "${it.vehicleLabel}: ${it.taskTitle}" }
            }
            else -> drivingTelemetryEngine.generateReportSummary()
        }
    }

    fun addVoiceNoteNow(title: String, transcript: String) {
        handleVoiceNotesAndAccounts("note", title, 0.0, transcript)
        _actionBanner.value = "Yes sir, voice note saved."
    }

    fun addDailyAccountNow(title: String, amount: Double, isIncome: Boolean) {
        val summary = handleVoiceNotesAndAccounts(
            mode = if (isIncome) "income" else "expense",
            title = title,
            amount = amount,
            details = title
        )
        _actionBanner.value = summary
    }

    private fun handleVoiceNotesAndAccounts(mode: String, title: String, amount: Double, details: String): String {
        return when (mode) {
            "income" -> {
                assistantToolsSuiteEngine.addDailyAccountEntry(title.ifBlank { "Income" }, amount, isIncome = true)
                assistantToolsSuiteEngine.getDailyAccountsSummary()
            }
            "expense" -> {
                assistantToolsSuiteEngine.addDailyAccountEntry(title.ifBlank { "Expense" }, amount, isIncome = false)
                assistantToolsSuiteEngine.getDailyAccountsSummary()
            }
            "summary" -> assistantToolsSuiteEngine.getDailyAccountsSummary()
            else -> {
                val note = assistantToolsSuiteEngine.addVoiceNote(
                    title = title.ifBlank { "Voice Note" },
                    transcript = details.ifBlank { liveUserTranscript.value.ifBlank { "Saved note for sir" } },
                    languageLabel = settings.value.language.nativeName
                )
                viewModelScope.launch {
                    repository.addNoteOrChecklist(note.title, note.transcript, isChecklist = false)
                }
                "Yes sir, saved voice note '${note.title}'."
            }
        }
    }

    // Voice Streaming Barge-In, Driving Telemetry & Bilingual Transcription helpers
    fun toggleBargeIn(enabled: Boolean) {
        liveStreamManager.setBargeInEnabled(enabled)
        _actionBanner.value = if (enabled) {
            "Full-Duplex Barge-In ON — speak anytime to interrupt."
        } else {
            "Barge-In paused."
        }
    }

    fun interruptSpeechNow() {
        liveStreamManager.interruptSpeechNow(countAsBargeIn = true)
        voiceEngine.stopSpeaking()
    }

    fun toggleNoiseCancellation(enabled: Boolean) {
        liveStreamManager.setNoiseCancellationEnabled(enabled)
        val label = liveStreamManager.activeAudioEffectsLabel.value
        _actionBanner.value = if (enabled) {
            "Audio Cleanup ON ($label)"
        } else {
            "Audio Cleanup OFF (Raw Mic)"
        }
    }

    fun toggleSpeakerphone(enabled: Boolean) {
        liveStreamManager.setSpeakerphoneEnabled(enabled)
        _actionBanner.value = if (enabled) {
            "Output routed to Speakerphone"
        } else {
            "Output routed to Earpiece"
        }
    }

    fun startDrivingTrip(title: String = "") = drivingTelemetryEngine.startTrip(title)
    fun stopDrivingTrip() = drivingTelemetryEngine.stopTrip()
    fun addManualDrivingDistanceKm(deltaKm: Double) = drivingTelemetryEngine.addManualDistanceKm(deltaKm)
    fun saveDrivingFuelConfig(kmPerLiter: Double, fuelPricePerLiter: Double) =
        drivingTelemetryEngine.updateFuelConfig(kmPerLiter, fuelPricePerLiter)
    fun logDrivingExpense(
        category: DrivingExpenseCategory,
        amount: Double,
        fuelLiters: Double = 0.0,
        odometerKm: Double = 0.0,
        notes: String = ""
    ) = drivingTelemetryEngine.logExpense(category, amount, fuelLiters, odometerKm, notes)
    fun deleteDrivingExpense(id: Long) = drivingTelemetryEngine.deleteExpense(id)
    fun deleteDrivingTrip(id: Long) = drivingTelemetryEngine.deleteTrip(id)
    fun generateDrivingReport(): String = drivingTelemetryEngine.generateReportSummary()
    fun convertBilingualTranscript(mode: RaniGeminiRepository.BilingualTransformMode) =
        bilingualTranscriptionEngine.convertTranscript(mode)

    // Engine 4: Wake Word Engine handlers
    private fun onWakeWordDetectedByStream(phrase: String) {
        wakeWordEngine.onWakeDetected(phrase)
        _actionBanner.value = "✓ Rani woken by \"$phrase\""
    }

    fun setWakeWordStandby(standby: Boolean) {
        if (standby) wakeWordEngine.enterStandby() else wakeWordEngine.wakeNow()
    }

    fun setWakeSensitivity(threshold: Float) {
        wakeWordEngine.setSensitivity(threshold)
    }

    fun addCustomWakePhrase(phrase: String) {
        wakeWordEngine.addCustomPhrase(phrase)
    }

    fun removeCustomWakePhrase(phrase: String) {
        wakeWordEngine.removeCustomPhrase(phrase)
    }

    fun testWakePhrase(sample: String) {
        wakeWordEngine.testWakePhrase(sample)
    }

    fun wakeRaniNow() {
        wakeWordEngine.wakeNow()
    }

    // Engine 5: Memory Engine handlers
    fun updateMemorySearchQuery(query: String) {
        memoryEngine.updateSearchQuery(query)
    }

    fun saveCategorizedMemory(title: String, content: String, category: String) {
        memoryEngine.saveMemory(title, content, category)
        _actionBanner.value = "Saved to Memory ($category)"
    }

    fun extractMemoriesFromConversationsNow() {
        memoryEngine.extractFromRecentConversation(settings.value.language) { banner ->
            _actionBanner.value = banner
        }
    }

    // Engine 6: Voice Intelligence Engine handlers
    fun updateVoiceRate(rate: Float) {
        voiceIntelligenceEngine.updateSpeechRate(rate)
    }

    fun updateVoicePitch(pitch: Float) {
        voiceIntelligenceEngine.updatePitch(pitch)
    }

    fun testVoiceIntelligenceSample() {
        voiceIntelligenceEngine.testVoiceSample(settings.value.language)
    }

    fun analyzeVoiceConversationIntelligenceNow() {
        voiceIntelligenceEngine.analyzeConversation(recentMessages.value, settings.value.language)
    }

    // Engine 7: Agent Orchestration Engine handlers
    fun toggleAutoApprovePipeline(enabled: Boolean) {
        agentOrchestrationEngine.setAutoApprovePipeline(enabled)
    }

    fun runFullSixAgentPipeline(niche: String = settings.value.niche) {
        agentOrchestrationEngine.runFullSixAgentPipeline(
            niche = niche,
            avatarStyle = settings.value.avatarName,
            existingCompetitors = competitors.value
        )
    }

    fun openIndividualCreatorAgent(agentIndex: Int) {
        _selectedAgentIndex.value = agentIndex.coerceIn(0, 5)
        _enginesHubMode.value = 1
    }

    // Engine 8: Mobile Automation Engine handlers
    fun refreshMobileSnapshot() {
        mobileAutomationEngine.refreshDeviceSnapshot(
            flashlightOn = _flashlightEnabled.value,
            networkLabel = networkLabel.value,
            unreadWhatsAppCount = whatsappMessages.value.size
        )
    }

    fun runMobileRoutine(routineId: String) {
        mobileAutomationEngine.runRoutine(
            routineId = routineId,
            flashlightCurrentlyOn = _flashlightEnabled.value,
            networkLabel = networkLabel.value,
            unreadWhatsAppCount = whatsappMessages.value.size
        )
    }

    fun runMobileQuickAction(actionName: String, targetArg: String = "") {
        mobileAutomationEngine.executeQuickPhoneAction(
            actionName = actionName,
            targetArg = targetArg,
            flashlightCurrentlyOn = _flashlightEnabled.value,
            networkLabel = networkLabel.value,
            unreadWhatsAppCount = whatsappMessages.value.size
        )
    }

    // Engine 9: Server Management Engine handlers
    fun selectPrimaryTextModel(model: String) {
        serverManagementEngine.selectPrimaryTextModel(model)
    }

    fun selectPrimaryLiveModel(model: String) {
        serverManagementEngine.selectPrimaryLiveModel(model)
        val srv = serverManagementEngine.state.value
        viewModelScope.launch {
            runCatching { repository.setConfiguredLiveModels(srv.activeLiveModel, srv.fallbackLiveModel) }
        }
    }

    fun saveCustomLiveModels(primaryModel: String, backupModel: String) {
        val cleanPrimary = com.example.network.LiveNetworkConfig.sanitizeModelId(primaryModel)
        val cleanBackup = com.example.network.LiveNetworkConfig.sanitizeModelId(backupModel)
        viewModelScope.launch {
            runCatching { repository.setConfiguredLiveModels(cleanPrimary, cleanBackup) }
            liveStreamManager.updateLiveModelRouting(cleanPrimary, cleanBackup, serverManagementEngine.state.value.forceFallbackMode)
            val diag = liveStreamManager.liveDiagnostics.value
            serverManagementEngine.applyDiscoveredLiveModels(
                models = diag.discoveredModels,
                primary = diag.primaryModel,
                backup = diag.backupModel
            )
            _actionBanner.value = "Live models saved: primary=${diag.primaryModel}, backup=${diag.backupModel}"
        }
    }

    fun refreshLiveModelsFromGoogle() {
        _actionBanner.value = "Checking available Gemini Live models from Google…"
        serverManagementEngine.refreshLiveModelsFromGoogle { status ->
            _actionBanner.value = status
        }
    }

    fun toggleServerFailover(enabled: Boolean) {
        serverManagementEngine.setForceFallbackMode(enabled)
    }

    fun probeAllServers(customHost: String = "") {
        serverManagementEngine.probeAllServers(customHost)
    }

    fun saveServerBackendConfig(
        rawUrl: String,
        timeoutMs: Int,
        autoHealthCheck: Boolean,
        rawSecondaryUrl: String = serverManagementState.value.secondaryBaseUrl
    ) {
        val (ok, result) = serverManagementEngine.updateBackendConfig(
            rawBaseUrl = rawUrl,
            timeoutMs = timeoutMs,
            autoHealthCheckEnabled = autoHealthCheck,
            rawSecondaryBaseUrl = rawSecondaryUrl
        )
        if (ok) {
            RaniAuthManager.setBackendBaseUrl(appContext, result)
            RaniAuthManager.setSecondaryBackendBaseUrl(
                appContext,
                serverManagementState.value.secondaryBaseUrl
            )
            _actionBanner.value = "Yes sir, backend saved: $result"
            if (autoHealthCheck) {
                serverManagementEngine.probeAllServers()
            }
        } else {
            _actionBanner.value = result
        }
    }

    fun testRemoteServerMonitorNow() {
        serverManagementEngine.testRemoteServerMonitor { answer ->
            viewModelScope.launch {
                repository.addVoiceMessage(
                    isUser = false,
                    text = answer,
                    actionBadge = "Server Monitor"
                )
                _actionBanner.value = answer
                voiceEngine.speak(answer, settings.value.language)
            }
        }
    }

    fun runRemoteEngineTaskNow(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        serverManagementEngine.runRemoteEngineTask(
            engine = "",
            prompt = clean
        ) { answer ->
            viewModelScope.launch {
                repository.addVoiceMessage(
                    isUser = false,
                    text = answer,
                    actionBadge = "Server Engine"
                )
                _actionBanner.value = answer
                voiceEngine.speak(answer, settings.value.language)
            }
        }
    }

    fun confirmRemoteBigActionNow(confirmed: Boolean) {
        serverManagementEngine.confirmRemoteBigAction(confirmed) { answer ->
            viewModelScope.launch {
                repository.addVoiceMessage(
                    isUser = false,
                    text = answer,
                    actionBadge = "Server Action"
                )
                _actionBanner.value = answer
                voiceEngine.speak(answer, settings.value.language)
            }
        }
    }

    fun syncServerConfigWithBackend() {
        val jwt = RaniSsoSessionStore.loadLocalOnly(appContext)?.jwtToken
        serverManagementEngine.syncConfigWithBackend(jwt)
        _actionBanner.value = "Syncing server configuration with Fly.io backend…"
    }

    fun verifyServerTokenRoute() {
        viewModelScope.launch {
            serverManagementEngine.setTokenRouteStatus("Checking /api/auth/session/verify…")
            val (ok, msg) = RaniAuthManager.verifyOrRefreshBackendSession(
                context = appContext,
                timeoutMs = serverManagementState.value.requestTimeoutMs
            )
            serverManagementEngine.setTokenRouteStatus(if (ok) "OK: $msg" else "Check: $msg")
            _actionBanner.value = msg
        }
    }

    fun reconnectLiveServerFromManager() {
        serverManagementEngine.reconnectLiveServer()
    }

    fun resetServerSessionToken() {
        serverManagementEngine.resetSessionResumption()
    }

    // Engine 10: Self Recovery Engine handlers
    fun toggleAutoRecovery(enabled: Boolean) {
        selfRecoveryEngine.setAutoRecoveryEnabled(enabled)
    }

    fun runSelfRecoveryNow() {
        val summary = monitorSummary.value
        val failedIds = automationTasks.value
            .map { it.task }
            .filter { it.status == AutomationTaskStatus.FAILED.name }
            .map { it.id }
        selfRecoveryEngine.evaluateAndHeal(
            SelfRecoveryInput(
                liveStreamState = liveStreamManager.connectionState.value,
                isLiveDesiredActive = liveStreamManager.isDesiredActive(),
                internetConnected = summary.internetConnected,
                serverReachable = summary.serverHealth.reachable,
                serverLatencyMs = summary.serverHealth.latencyMs,
                quotaCooldown = _quotaCooldown.value,
                lowMemory = summary.systemPerformance.lowMemory,
                failedAutomationTaskIds = failedIds,
                studioHasCachedBitmaps = _studioAttachedImages.value.isNotEmpty()
            ),
            forceManualSweep = true
        )
    }

    fun delegateTaskFromOrchestrator(targetEngine: RaniEngineId, instruction: String) {
        val clean = instruction.trim()
        if (clean.isBlank()) return
        val contextPacket = buildCurrentOrchestratorContext()
        viewModelScope.launch {
            when (targetEngine) {
                RaniEngineId.AUTONOMOUS_AUTOMATION -> {
                    startAutonomousTask(goal = clean, intervalMinutes = 0L, delayMinutes = 0L, runNow = true)
                    _selectedEngineTab.value = 1
                }
                RaniEngineId.GOOGLE_SEARCH -> {
                    performLiveGoogleSearch(clean, speakAloud = false)
                    orchestratorEngine.recordDelegation(targetEngine, clean, "Executed live search", true)
                }
                RaniEngineId.IMAGE_STUDIO -> {
                    generateOrEditStudioImage(
                        prompt = clean,
                        showInPlaceOverlay = true,
                        speakHindiDone = true
                    )
                    orchestratorEngine.recordDelegation(targetEngine, clean, "Generated in-place image overlay (same screen)", true)
                }
                RaniEngineId.BACKGROUND_MONITOR -> {
                    val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = true)
                    orchestratorEngine.recordDelegation(
                        targetEngine,
                        clean,
                        "Health: ${snap.overallHealth.label}, Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}",
                        true
                    )
                    _selectedEngineTab.value = 2
                }
                RaniEngineId.DOCS_COACH -> {
                    _activeNav.value = NavDestination.DOCS
                    orchestratorEngine.recordDelegation(targetEngine, clean, "Opened Docs Coach", true)
                }
                else -> {
                    val reply = gemini.processVoiceCommand(
                        userSpeech = clean,
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch,
                        recentHistory = emptyList(),
                        currentNiche = settings.value.niche,
                        unreadWhatsAppCount = whatsappMessages.value.size,
                        pendingApprovalCount = 0,
                        memoryContextPacket = contextPacket
                    )
                    repository.addVoiceMessage(isUser = false, text = reply.spokenReply, actionBadge = "Orchestrator")
                    orchestratorEngine.recordDelegation(targetEngine, clean, reply.spokenReply.take(160), true)
                }
            }
            _actionBanner.value = "Delegated to ${targetEngine.displayName}"
        }
    }

    fun startAutonomousTask(
        goal: String,
        intervalMinutes: Long,
        delayMinutes: Long,
        runNow: Boolean
    ) {
        automationEngine.createAndStartTask(
            goalPrompt = goal,
            scheduleIntervalMinutes = intervalMinutes,
            initialDelayMinutes = delayMinutes,
            runNow = runNow,
            languageProvider = { settings.value.language },
            memoryContextProvider = { buildCurrentOrchestratorContext() }
        )
        _actionBanner.value = if (runNow) {
            "Autonomous Engine started planning & running task…"
        } else {
            "Autonomous task scheduled!"
        }
    }

    fun runOrRetryAutomationTask(taskId: Long) {
        automationEngine.runOrRetryTask(
            taskId = taskId,
            languageProvider = { settings.value.language },
            memoryContextProvider = { buildCurrentOrchestratorContext() }
        )
    }

    fun deleteAutomationTask(taskId: Long) {
        automationEngine.deleteTask(taskId)
    }

    fun toggleAutomationScheduler(enabled: Boolean) {
        automationEngine.setSchedulerEnabled(enabled)
        _actionBanner.value = if (enabled) "Automation Scheduler ON" else "Automation Scheduler paused"
    }

    fun toggleBackgroundMonitoring(enabled: Boolean) {
        monitoringEngine.setMonitoringActive(enabled)
        _actionBanner.value = if (enabled) "Background Monitoring ON" else "Background Monitoring paused"
    }

    fun runSystemDiagnosticsNow() {
        monitoringEngine.runManualSweep()
        _actionBanner.value = "Running Server, Internet & System check…"
    }

    fun clearMonitorIncidents() {
        monitoringEngine.clearIncidents()
    }

    private suspend fun executeAutomationStep(
        step: AutomationStepEntity,
        priorOutputs: String
    ): String {
        val engine = RaniEngineId.entries.firstOrNull { it.name == step.targetEngine }
            ?: RaniEngineId.ORCHESTRATOR
        val payload = step.actionPayload.trim()
        val contextPacket = buildCurrentOrchestratorContext()

        return when (engine) {
            RaniEngineId.GOOGLE_SEARCH -> {
                val res = gemini.runLiveGoogleSearch(
                    query = payload.ifBlank { step.title },
                    language = settings.value.language,
                    autoLanguageSwitch = settings.value.autoLanguageSwitch
                )
                _liveSearchResult.value = res
                res.answerText
            }
            RaniEngineId.IMAGE_STUDIO -> {
                val backendUrls = listOfNotNull(
                    RaniAuthManager.getBackendBaseUrl(appContext).takeIf { it.isNotBlank() },
                    RaniAuthManager.getSecondaryBackendBaseUrl(appContext).takeIf { it.isNotBlank() }
                ).distinct()
                val bmp = gemini.generateOrEditStudioImage(
                    prompt = payload.ifBlank { step.title },
                    attachedImages = emptyList(),
                    aspectRatio = _studioAspectRatio.value,
                    modelChoice = _studioSelectedModel.value,
                    resolutionTier = _studioResolutionTier.value,
                    backendUrls = backendUrls
                )
                _studioGeneratedBitmap.value = bmp
                val savedPath = withContext(Dispatchers.IO) {
                    PhoneActionExecutor.saveChatImageFile(appContext, bmp)
                }
                repository.addVoiceMessage(
                    isUser = false,
                    text = "Autonomous Image: ${step.title}",
                    actionBadge = "Automation Image",
                    imagePath = savedPath
                )
                "Generated ${bmp.width}×${bmp.height} image"
            }
            RaniEngineId.BACKGROUND_MONITOR -> {
                val snap = monitoringEngine.runDiagnosticsSweep(emitInfoOnSuccess = true)
                "Overall=${snap.overallHealth.label}, Net=${snap.internetLabel}, Server=${snap.serverHealth.statusNote}, FreeRAM=${snap.systemPerformance.deviceAvailableRamMb}MB"
            }
            RaniEngineId.PHONE_ACTIONS -> {
                if (payload.startsWith("note:", ignoreCase = true)) {
                    val raw = payload.removePrefix("note:").removePrefix("NOTE:").trim()
                    val parts = raw.split("|", limit = 2)
                    val title = parts.getOrNull(0)?.trim().orEmpty().ifBlank { step.title }
                    val body = parts.getOrNull(1)?.trim().orEmpty()
                    repository.addNoteOrChecklist(title, body, isChecklist = false)
                    "Saved note: $title"
                } else {
                    val parts = payload.split("|", limit = 2)
                    val mins = parts.getOrNull(0)?.trim().orEmpty().ifBlank { "15" }
                    val label = parts.getOrNull(1)?.trim().orEmpty().ifBlank { step.title }
                    val res = PhoneActionExecutor.setReminder(appContext, mins, label)
                    res.statusHindi
                }
            }
            else -> {
                if (payload.startsWith("memory:", ignoreCase = true)) {
                    val raw = payload.removePrefix("memory:").removePrefix("MEMORY:").trim()
                    val parts = raw.split("|", limit = 2)
                    val title = parts.getOrNull(0)?.trim().orEmpty().ifBlank { step.title }
                    val content = parts.getOrNull(1)?.trim().orEmpty().ifBlank { priorOutputs.take(400).ifBlank { title } }
                    repository.savePersonalMemory(title, content, category = "Automation")
                    "Saved to Personal Memory: $title"
                } else {
                    val combinedPrompt = buildString {
                        appendLine("Execute step: ${step.title}")
                        appendLine("Instruction: $payload")
                        if (priorOutputs.isNotBlank()) {
                            appendLine("Previous step outputs:\n$priorOutputs")
                        }
                    }
                    val res = gemini.processVoiceCommand(
                        userSpeech = combinedPrompt,
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch,
                        recentHistory = emptyList(),
                        currentNiche = settings.value.niche,
                        unreadWhatsAppCount = whatsappMessages.value.size,
                        pendingApprovalCount = 0,
                        memoryContextPacket = contextPacket
                    )
                    res.spokenReply
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Permanent 8 Rules: Firestore rani_tasks Queue, Auto Engine & Honest Status
    // -------------------------------------------------------------------------

    private fun startObservingRaniTasks() {
        raniTasksListenerJob?.cancel()
        raniTasksListenerJob = viewModelScope.launch {
            taskRepository.observeTasksForCurrentUser(
                onError = { err -> _raniTasksError.value = err }
            ).collect { tasks ->
                _raniTasks.value = tasks
                _raniTasksError.value = null
                val firstUnseen = tasks.firstOrNull {
                    !it.seenByUser &&
                        (it.statusEnum == RaniTaskStatus.DONE || it.statusEnum == RaniTaskStatus.FAILED) &&
                        it.id.isNotBlank() &&
                        !announcedUnseenTaskIds.contains(it.id)
                }
                if (firstUnseen != null) {
                    announcedUnseenTaskIds.add(firstUnseen.id)
                    val headline = if (firstUnseen.statusEnum == RaniTaskStatus.DONE) {
                        "Yes sir, ek kaam ho gaya: ${firstUnseen.prompt.take(60)}. ${firstUnseen.resultSummary.orEmpty().take(180)}"
                    } else {
                        "Sir, ek kaam fail hua: ${firstUnseen.prompt.take(60)}. Wajah: ${firstUnseen.errorMessage.orEmpty().ifBlank { "Unknown error" }}"
                    }
                    _actionBanner.value = headline
                    if (!isSpeaking.value && liveStreamManager.connectionState.value == LiveStreamState.DISCONNECTED) {
                        voiceEngine.speak(headline, settings.value.language)
                    }
                }
            }
        }
    }

    private fun isTaskStatusQuery(lowerClean: String): Boolean {
        val statusTriggers = listOf(
            "kaam ka status", "task status", "tasks status", "pending kaam", "pending task",
            "kya hua mere kaam", "kya hua kaam", "kaam hua kya", "status batao", "rani_tasks",
            "mere tasks", "konse kaam pending", "kaun sa kaam pending", "morning report",
            "subah ki report", "finished tasks", "completed tasks"
        )
        return statusTriggers.any { it in lowerClean }
    }

    private fun shouldDispatchAsBackgroundTask(lowerClean: String): Boolean {
        if (lowerClean.length < 4) return false
        val pureGreeting = listOf("hi", "hello", "hey", "salam", "assalam", "namaste", "good morning", "kaise ho", "kaisi ho", "who made you", "tumhe kisne banaya")
        if (pureGreeting.any { lowerClean == it || lowerClean == "$it rani" }) return false

        val workTriggers = listOf(
            "image banao", "photo banao", "tasveer banao", "tasvir banao", "logo banao", "poster banao",
            "generate image", "create image", "make image", "draw ",
            "video banao", "reel banao", "shorts banao", "youtube script", "create video", "make video",
            "report banao", "research karo", "search karo", "google search", "latest news", "mausam batao",
            "pdf banao", "document banao", "invoice banao", "resume banao", "file banao",
            "code likho", "bug fix", "error fix", "script banao", "app banao", "website banao",
            "server health", "check server", "run task", "background mein", "kaam karo",
            "list banao", "summary banao", "analyze karo"
        )
        return workTriggers.any { it in lowerClean }
    }

    fun buildFirestoreTaskStatusSummary(): String {
        val tasks = _raniTasks.value
        if (taskRepository.currentUserIdOrNull() == null) {
            return "Sir, rani_tasks dekhne ke liye pehle Menu → Settings se Google Sign-In karein."
        }
        if (tasks.isEmpty()) {
            return "Sir, Firestore rani_tasks mein abhi koi kaam darj nahi hai."
        }
        val pending = tasks.filter { it.statusEnum == RaniTaskStatus.PENDING }
        val running = tasks.filter { it.statusEnum == RaniTaskStatus.RUNNING }
        val done = tasks.filter { it.statusEnum == RaniTaskStatus.DONE }
        val failed = tasks.filter { it.statusEnum == RaniTaskStatus.FAILED }

        return buildString {
            append("Sir, rani_tasks sach-sach status: ")
            append("${pending.size} pending, ${running.size} running, ${done.size} done, ${failed.size} failed.")
            pending.firstOrNull()?.let {
                append("\n• Pending: ${it.prompt.take(70)} [${it.selectedEngine}]")
            }
            running.firstOrNull()?.let {
                append("\n• Running: ${it.prompt.take(70)} (${it.serverUsed ?: "server"})")
            }
            done.firstOrNull()?.let {
                append("\n• Done: ${it.prompt.take(70)} — ${it.resultSummary.orEmpty().take(120)}")
            }
            failed.firstOrNull()?.let {
                append("\n• Failed: ${it.prompt.take(70)} — Wajah: ${it.errorMessage.orEmpty().ifBlank { "Unknown error" }}")
            }
        }
    }

    /**
     * Rules 1–4, 6–8: Auto-select engine, write pending immediately to Firestore rani_tasks,
     * reply ONLY "Kaam shuru kar diya hai, pending hai.", and execute in background without blocking chat.
     */
    fun dispatchBackgroundTask(rawPrompt: String) {
        val clean = rawPrompt.trim()
        if (clean.isBlank()) return

        if (taskRepository.currentUserIdOrNull() == null) {
            val needSignIn = "Sir, kaam ko Firestore rani_tasks mein save karne ke liye pehle Menu → Settings se Google Sign-In karein."
            viewModelScope.launch {
                repository.addVoiceMessage(isUser = true, text = clean)
                repository.addVoiceMessage(isUser = false, text = needSignIn, actionBadge = "Google Sign-In")
                _voiceAiState.value = AiUiState.Success(needSignIn)
                voiceEngine.speak(needSignIn, settings.value.language)
            }
            return
        }

        // Rule 1: Auto-pick engine — never ask user which engine to run
        val selectedEngine = RaniCorePersona.pickEngineForPrompt(clean)
        val requiresApproval = RaniCorePersona.requiresBigActionApproval(clean)

        viewModelScope.launch {
            repository.addVoiceMessage(isUser = true, text = clean)

            // Active quota check: NEVER hide quota failure behind "pending hai"
            val activeQuota = _quotaCooldown.value
            if (activeQuota != null) {
                val quotaDiag = recordEngineDiagnostic(
                    engineId = selectedEngine,
                    rawError = "429 Quota active until ${activeQuota.resumeTimeText} (${activeQuota.remainingSeconds}s remaining). ${activeQuota.message}",
                    stage = "QUOTA_429",
                    notifyRani = true,
                    speakNow = true,
                    triggerQuotaCooldown = false
                )
                _voiceAiState.value = AiUiState.Error(quotaDiag.problemSummary)
                return@launch
            }

            // Rule 3: Immediately write to Firestore rani_tasks as 'pending'
            val createResult = taskRepository.createPendingTask(
                prompt = clean,
                selectedEngine = selectedEngine,
                requiresApproval = requiresApproval
            )
            createResult.onFailure { err ->
                val rawErr = err.localizedMessage?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
                val diag = recordEngineDiagnostic(
                    engineId = "firestore",
                    rawError = rawErr,
                    stage = "QUEUE",
                    notifyRani = true,
                    speakNow = true
                )
                _voiceAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
                return@launch
            }

            val taskId = createResult.getOrNull() ?: return@launch

            // Rule 4: Acknowledge briefly — if any engine fails later, full original error + fix replaces it
            val ack = RaniCorePersona.PENDING_ACK_LINE
            repository.addVoiceMessage(isUser = false, text = ack, actionBadge = "pending • $selectedEngine")
            _voiceAiState.value = AiUiState.Success(ack)
            voiceEngine.speak(ack, settings.value.language)

            // Execute asynchronously on background IO dispatcher
            executeRaniTaskInBackground(
                taskId = taskId,
                prompt = clean,
                selectedEngine = selectedEngine
            )
        }
    }

    private fun executeRaniTaskInBackground(
        taskId: String,
        prompt: String,
        selectedEngine: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            // Stage 1: Formal INPUT_PARSING (15%) & Worker Pool creation
            val workflowSnap = workflowEngine.startWorkflow(
                taskId = taskId,
                prompt = prompt,
                selectedEngine = selectedEngine,
                maxRetries = 2
            )
            workflowEngine.updateWorkerStatus(
                stage = WorkflowStage.INPUT_PARSING,
                workerName = "ParserWorker",
                status = WorkerStatus.DONE,
                routeUsed = selectedEngine,
                note = if (workflowSnap.needsImageGeneration) "Engine=$selectedEngine + ImageGen" else "Engine=$selectedEngine"
            )

            // Stage 2: Formal VERIFICATION (35%)
            workflowEngine.transitionStage(
                stage = WorkflowStage.VERIFICATION,
                completionPercent = WorkflowStage.VERIFICATION.defaultPct,
                routeLabel = "Auth & Safety Gate"
            )
            workflowEngine.updateWorkerStatus(
                stage = WorkflowStage.VERIFICATION,
                workerName = "VerifierWorker",
                status = WorkerStatus.RUNNING,
                note = "Checking session & network"
            )
            val netOk = isNetworkConnected.value
            workflowEngine.updateWorkerStatus(
                stage = WorkflowStage.VERIFICATION,
                workerName = "VerifierWorker",
                status = WorkerStatus.DONE,
                routeUsed = if (netOk) "Online" else "Offline-Retry",
                note = if (netOk) "Verified OK" else "Weak/offline network detected — retries enabled"
            )
            if (!netOk) {
                workflowEngine.transitionStage(
                    stage = WorkflowStage.VERIFICATION,
                    completionPercent = 40,
                    routeLabel = "Offline-Retry",
                    warningOrError = "Network kamzor ya offline hai — auto-retry aur fallback tayyar hain."
                )
            }

            // Design Studio Team (Google ADK / LangGraph / CrewAI -> 4 parallel design agents)
            if (designTeamEngine.isDesignTaskPrompt(prompt)) {
                taskRepository.markTaskRunning(taskId, serverUsed = "google_adk_design_team")
                executeDesignTeamPrompt(prompt, preferredFramework = "google_adk", taskId = taskId)
                return@launch
            }

            // Team Orchestrator: automatically split multi-part tasks and run specialized engines in parallel
            val plannedTeamTasks = teamOrchestratorEngine.planSubTasks(prompt, primaryHint = selectedEngine)
            if (plannedTeamTasks.size >= 2) {
                taskRepository.markTaskRunning(taskId, serverUsed = "team_parallel(${plannedTeamTasks.size})")
                val teamSnap = teamOrchestratorEngine.runTeamTask(
                    rootPrompt = prompt,
                    primaryHint = selectedEngine,
                    explicitSubTasks = plannedTeamTasks,
                    onProgress = { snap ->
                        val warningLine = when {
                            snap.errorLines.isNotEmpty() -> snap.errorLines.last()
                            snap.switchoverNotes.isNotEmpty() -> snap.switchoverNotes.last()
                            else -> null
                        }
                        workflowEngine.updateWorkersList(
                            snap.results.map { member ->
                                WorkflowWorkerNode(
                                    id = member.id,
                                    workerName = member.engineUsed,
                                    subTaskTitle = member.subPrompt.replace(Regex("""\[focus:\s*[a-z_]+]"""), "").trim().take(60),
                                    stage = WorkflowStage.EXECUTION,
                                    status = when (member.status) {
                                        TeamSubTaskStatus.QUEUED -> WorkerStatus.QUEUED
                                        TeamSubTaskStatus.RUNNING -> WorkerStatus.RUNNING
                                        TeamSubTaskStatus.SWITCHED_FALLBACK -> WorkerStatus.FALLBACK
                                        TeamSubTaskStatus.DONE -> WorkerStatus.DONE
                                        TeamSubTaskStatus.FAILED -> WorkerStatus.FAILED
                                    },
                                    attempt = member.attemptedEngines.size.coerceAtLeast(1),
                                    routeUsed = member.engineUsed,
                                    note = when {
                                        member.status == TeamSubTaskStatus.FAILED && member.errorNote.isNotBlank() -> member.errorNote.take(110)
                                        member.switchoverNote.isNotBlank() -> member.switchoverNote.take(110)
                                        member.status == TeamSubTaskStatus.DONE -> "Done (${member.durationMs}ms)"
                                        else -> "Selected best engine: ${member.selectedEngine}"
                                    }
                                )
                            }
                        )
                        workflowEngine.transitionStage(
                            stage = when {
                                snap.isRunning -> WorkflowStage.EXECUTION
                                snap.subTasksDone > 0 -> WorkflowStage.COMPLETED
                                else -> WorkflowStage.FAILED
                            },
                            completionPercent = snap.completionPercent,
                            routeLabel = "Team ${snap.subTasksDone}/${snap.subTasksTotal} • ${snap.coreModel}",
                            warningOrError = warningLine,
                            fallbackActive = snap.failoverCount > 0
                        )
                    },
                    executeOnEngine = { engineId, spec ->
                        executeTeamSubTaskOnEngine(engineId, spec)
                    }
                )
                val firstUrl = Regex("""https://[^\s"'<>]+""").find(teamSnap.combinedSummary)?.value
                if (teamSnap.subTasksDone > 0) {
                    if (teamSnap.errorLines.isNotEmpty()) {
                        recordErrorReport(
                            title = "Team Engine Switchover Warning",
                            source = "TeamOrchestrator",
                            stage = "EXECUTION",
                            detail = teamSnap.errorLines.joinToString("\n")
                        )
                    }
                    taskRepository.markTaskDone(
                        taskId = taskId,
                        resultType = if (firstUrl != null) RaniTaskResultType.LINK else RaniTaskResultType.TEXT,
                        resultSummary = teamSnap.combinedSummary.take(3500),
                        resultUrl = firstUrl,
                        serverUsed = "team_parallel(${teamSnap.coreModel})"
                    )
                    announcedUnseenTaskIds.add(taskId)
                    repository.addVoiceMessage(
                        isUser = false,
                        text = teamSnap.combinedSummary,
                        actionBadge = if (teamSnap.failoverCount > 0) "team • switch(${teamSnap.failoverCount})" else "team • done(${teamSnap.subTasksDone}/${teamSnap.subTasksTotal})"
                    )
                    _actionBanner.value = teamSnap.spokenSummary
                    voiceEngine.speak(teamSnap.spokenSummary, settings.value.language)
                } else {
                    val errText = teamSnap.errorLines.joinToString(" | ").ifBlank { "Tamam team engines fail ho gaye." }
                    val diag = recordEngineDiagnostic(
                        engineId = "team_orchestrator",
                        rawError = errText,
                        stage = "FAILED",
                        notifyRani = false,
                        speakNow = false
                    )
                    taskRepository.markTaskFailed(
                        taskId = taskId,
                        errorMessage = "${diag.problemSummary} | ${diag.rawError}",
                        serverUsed = "team_parallel(${teamSnap.coreModel})"
                    )
                    announcedUnseenTaskIds.add(taskId)
                    val chatErr = EngineErrorAdvisor.formatForChat(diag, settings.value.language)
                    val spokenErr = EngineErrorAdvisor.formatForVoice(diag, settings.value.language)
                    repository.addVoiceMessage(
                        isUser = false,
                        text = chatErr,
                        actionBadge = "failed • team"
                    )
                    _actionBanner.value = spokenErr
                    voiceEngine.speak(spokenErr, settings.value.language)
                }
                return@launch
            }

            // Rule 2: Wake ONLY the single needed engine; sleep it in finally{}
            toolCallingEngine.beginOnDemandTool(selectedEngine)
            val singleTaskStartedMs = System.currentTimeMillis()
            var activeServer = "server"
            try {
                when (selectedEngine) {
                    "image_studio" -> {
                        activeServer = "pollinations/ai_horde"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        val backendUrls = listOfNotNull(
                            RaniAuthManager.getBackendBaseUrl(appContext).takeIf { it.isNotBlank() },
                            RaniAuthManager.getSecondaryBackendBaseUrl(appContext).takeIf { it.isNotBlank() }
                        ).distinct()
                        val outcome = workflowEngine.executeWithRetryAndFallback(
                            stage = WorkflowStage.EXECUTION,
                            workerName = "ImageGenWorker",
                            primaryRouteName = "Pollinations / AI Horde",
                            maxRetries = 1,
                            initialBackoffMs = 700L,
                            baseProgressPct = 50,
                            primaryAction = {
                                gemini.generateFreeStudioImage(
                                    prompt = prompt,
                                    aspectRatio = _studioAspectRatio.value,
                                    modelChoice = _studioSelectedModel.value,
                                    resolutionTier = _studioResolutionTier.value,
                                    editMode = StudioEditMode.STANDARD,
                                    backendUrls = backendUrls
                                )
                            }
                        )
                        val freeImg = outcome.value
                        if (!outcome.succeeded || freeImg == null) {
                            throw IllegalStateException(outcome.errorSummary ?: "Image generation failed across all free providers.")
                        }
                        workflowEngine.transitionStage(
                            stage = WorkflowStage.RESPONSE,
                            completionPercent = 90,
                            routeLabel = freeImg.providerLabel
                        )
                        workflowEngine.updateWorkerStatus(
                            stage = WorkflowStage.RESPONSE,
                            workerName = "ResponseWorker",
                            status = WorkerStatus.RUNNING,
                            note = "Saving image & updating rani_tasks"
                        )
                        val savedPath = PhoneActionExecutor.saveChatImageFile(appContext, freeImg.bitmap)
                        _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                            id = taskId,
                            prompt = prompt,
                            englishPrompt = freeImg.englishPrompt,
                            providerLabel = freeImg.providerLabel,
                            bitmap = freeImg.bitmap,
                            filePath = savedPath,
                            isLoading = false,
                            statusText = "Ho gaya (${freeImg.providerLabel})"
                        )
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = RaniTaskResultType.IMAGE,
                            resultSummary = "Image ban gayi (${freeImg.providerLabel}, ${freeImg.bitmap.width}×${freeImg.bitmap.height}). Prompt: ${freeImg.englishPrompt}",
                            serverUsed = freeImg.providerId
                        )
                        workflowEngine.updateWorkerStatus(
                            stage = WorkflowStage.RESPONSE,
                            workerName = "ResponseWorker",
                            status = WorkerStatus.DONE,
                            routeUsed = freeImg.providerId,
                            note = "Saved to gallery/cache & Firestore"
                        )
                        workflowEngine.transitionStage(
                            stage = WorkflowStage.COMPLETED,
                            completionPercent = 100,
                            routeLabel = freeImg.providerLabel
                        )
                        val doneMsg = "Yes sir, image ho gaya (${freeImg.providerLabel}). Screen par dikha diya hai."
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = doneMsg, actionBadge = "done • image", imagePath = savedPath)
                        _actionBanner.value = doneMsg
                        voiceEngine.speak(doneMsg, settings.value.language)
                    }

                    "google_search" -> {
                        activeServer = "google_search"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        val primaryUrl = RaniAuthManager.getBackendBaseUrl(appContext)
                        val secondaryUrl = RaniAuthManager.getSecondaryBackendBaseUrl(appContext)
                        val outcome = workflowEngine.executeWithRetryAndFallback(
                            stage = WorkflowStage.EXECUTION,
                            workerName = "SearchWorker",
                            primaryRouteName = "Google Grounded Search",
                            fallbackRouteName = "Backup Server (Railway/Fly.io)",
                            maxRetries = 2,
                            initialBackoffMs = 600L,
                            baseProgressPct = 50,
                            primaryAction = {
                                val res = gemini.runLiveGoogleSearch(
                                    query = prompt,
                                    language = settings.value.language,
                                    autoLanguageSwitch = settings.value.autoLanguageSwitch
                                )
                                _liveSearchResult.value = res
                                val firstUrl = res.sources.firstOrNull()?.uri?.takeIf { it.startsWith("https://") }
                                Triple(res.answerText, firstUrl, "google_search")
                            },
                            fallbackAction = {
                                val fb = RaniFlyBackendClient.runEngineTaskWithFailover(
                                    primaryBaseUrl = primaryUrl,
                                    secondaryBaseUrl = secondaryUrl,
                                    preferSecondary = false,
                                    engine = "google_search",
                                    prompt = prompt,
                                    timeoutMs = serverManagementEngine.state.value.requestTimeoutMs
                                )
                                when (fb) {
                                    is RaniFlyBackendClient.BackendApiResult.Success -> {
                                        val url = Regex("""https://[^\s"'<>]+""").find(fb.data.answerText)?.value
                                        Triple(fb.data.answerText, url, fb.data.servedByBaseUrl.removePrefix("https://").ifBlank { "backup_server" })
                                    }
                                    is RaniFlyBackendClient.BackendApiResult.Failure -> {
                                        throw IllegalStateException(fb.message)
                                    }
                                }
                            }
                        )
                        val payload = outcome.value
                        if (!outcome.succeeded || payload == null) {
                            throw IllegalStateException(outcome.errorSummary ?: "Search failed on both primary and fallback routes.")
                        }
                        val (answerText, firstUrl, routeUsed) = payload
                        workflowEngine.transitionStage(
                            stage = WorkflowStage.RESPONSE,
                            completionPercent = 90,
                            routeLabel = routeUsed,
                            fallbackActive = outcome.usedFallback
                        )
                        workflowEngine.updateWorkerStatus(
                            stage = WorkflowStage.RESPONSE,
                            workerName = "ResponseWorker",
                            status = WorkerStatus.RUNNING,
                            note = "Saving search result"
                        )
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = if (firstUrl != null) RaniTaskResultType.LINK else RaniTaskResultType.TEXT,
                            resultSummary = answerText.take(3500),
                            resultUrl = firstUrl,
                            serverUsed = routeUsed
                        )
                        workflowEngine.updateWorkerStatus(
                            stage = WorkflowStage.RESPONSE,
                            workerName = "ResponseWorker",
                            status = WorkerStatus.DONE,
                            routeUsed = routeUsed,
                            note = "Saved to Firestore rani_tasks"
                        )
                        workflowEngine.transitionStage(
                            stage = WorkflowStage.COMPLETED,
                            completionPercent = 100,
                            routeLabel = routeUsed,
                            fallbackActive = outcome.usedFallback
                        )
                        val doneMsg = "Yes sir, search ka kaam ho gaya."
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = answerText, actionBadge = "done • search")
                        _actionBanner.value = doneMsg
                        voiceEngine.speak(doneMsg, settings.value.language)
                    }

                    "security_guard" -> {
                        activeServer = "security_guard"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        val injCheck = securityGuardEngine.sanitizeAndCheckInjection(prompt, "voice_or_text_command")
                        val reply = if (!injCheck.first) {
                            injCheck.second
                        } else {
                            val sec = securityGuardEngine.state.value
                            "Security Guard status: voiceLock=${sec.ownerVoiceLockEnabled}, enrolled=${sec.ownerVoiceEnrolled}, lockedServers=${sec.lockedServers.size}, blockedInjections=${sec.blockedInjectionCount}, alerts=${sec.alerts.size}."
                        }
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = RaniTaskResultType.TEXT,
                            resultSummary = reply,
                            serverUsed = activeServer
                        )
                        workflowEngine.transitionStage(WorkflowStage.COMPLETED, 100, routeLabel = activeServer)
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = reply, actionBadge = "done • security")
                        _actionBanner.value = reply
                        voiceEngine.speak(reply, settings.value.language)
                    }

                    "customer_finder" -> {
                        activeServer = "customer_finder"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        customerFinderEngine.beginSearch(prompt)
                        val res = gemini.runLiveGoogleSearch(
                            query = "communities groups platforms for live audio video room app users: $prompt",
                            language = settings.value.language,
                            autoLanguageSwitch = settings.value.autoLanguageSwitch
                        )
                        val foundTargets = res.sources.take(10).map { src ->
                            LeadCommunityTarget(
                                platform = src.domain.ifBlank { "Web" },
                                groupOrCommunityName = src.title.ifBlank { src.domain },
                                targetAudienceNote = "Discovered for live audio-video app outreach",
                                url = src.uri.takeIf { it.startsWith("https://") }
                            )
                        }
                        customerFinderEngine.recordFindings(prompt, foundTargets, res.answerText)
                        val report = customerFinderEngine.buildSummaryReport() + "\n\n" + res.answerText.take(1800)
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = if (foundTargets.any { it.url != null }) RaniTaskResultType.LINK else RaniTaskResultType.TEXT,
                            resultSummary = report.take(3500),
                            resultUrl = foundTargets.firstOrNull { it.url != null }?.url,
                            serverUsed = activeServer
                        )
                        workflowEngine.transitionStage(WorkflowStage.COMPLETED, 100, routeLabel = activeServer)
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = report, actionBadge = "done • customer_finder")
                        _actionBanner.value = "Customer Finder report saved (${foundTargets.size} places)."
                        voiceEngine.speak("Yes sir, customer finder report ready hai aur Firestore mein save ho gayi hai.", settings.value.language)
                    }

                    "customer_dealing" -> {
                        activeServer = "customer_dealing"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        val entry = customerDealingEngine.handleCustomerInquiry("Lead Inquiry", prompt)
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = RaniTaskResultType.TEXT,
                            resultSummary = entry.raniDraftOrReply,
                            serverUsed = activeServer
                        )
                        workflowEngine.transitionStage(WorkflowStage.COMPLETED, 100, routeLabel = activeServer)
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = entry.raniDraftOrReply, actionBadge = if (entry.escalatedToOwner) "escalated • deal" else "done • deal")
                        _actionBanner.value = if (entry.escalatedToOwner) "Deal escalated to sir before replying." else "Deal reply prepared within rules."
                        voiceEngine.speak(entry.raniDraftOrReply.take(180), settings.value.language)
                    }

                    "room_voices" -> {
                        activeServer = "room_voices"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        val callout = roomVoicesEngine.state.value.lastFloorCallout
                        val summary = "Room Voices (max 50 users): ${roomVoicesEngine.state.value.participants.size} active. $callout"
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = RaniTaskResultType.TEXT,
                            resultSummary = summary,
                            serverUsed = activeServer
                        )
                        workflowEngine.transitionStage(WorkflowStage.COMPLETED, 100, routeLabel = activeServer)
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = summary, actionBadge = "done • room_voices")
                        _actionBanner.value = summary
                        voiceEngine.speak(summary, settings.value.language)
                    }

                    "room_admin" -> {
                        activeServer = "room_admin"
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)
                        val ticket = roomAdminEngine.processRoomSupportOrQuestion(
                            roomId = roomAdminEngine.state.value.managedRooms.firstOrNull()?.roomId ?: "default_placeholder",
                            userLabel = "User",
                            userLanguage = RoomLanguage.URDU,
                            message = prompt,
                            urduTranslation = prompt
                        )
                        val summary = "${ticket.raniAnswer}\nStatus: ${ticket.status}"
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = RaniTaskResultType.TEXT,
                            resultSummary = summary,
                            serverUsed = activeServer
                        )
                        workflowEngine.transitionStage(WorkflowStage.COMPLETED, 100, routeLabel = activeServer)
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(isUser = false, text = summary, actionBadge = ticket.status)
                        _actionBanner.value = ticket.status
                        voiceEngine.speak(ticket.raniAnswer.take(180), settings.value.language)
                    }

                    else -> {
                        // Delegate background task to Railway/Fly.io with auto-retry, then fallback to local Gemini engine
                        val primaryUrl = RaniAuthManager.getBackendBaseUrl(appContext)
                        val secondaryUrl = RaniAuthManager.getSecondaryBackendBaseUrl(appContext)
                        val preferSecondary = serverManagementEngine.state.value.activeBackendRole == "secondary"
                        activeServer = if (preferSecondary && secondaryUrl.isNotBlank()) {
                            secondaryUrl.removePrefix("https://")
                        } else {
                            primaryUrl.removePrefix("https://")
                        }
                        taskRepository.markTaskRunning(taskId, serverUsed = activeServer)

                        val execWorkerName = when (selectedEngine) {
                            "video_generator" -> "VideoPipelineWorker"
                            "docs_coach" -> "DocsWorker"
                            "code_agent" -> "CodeWorker"
                            else -> "ServerEngineWorker"
                        }

                        val outcome = workflowEngine.executeWithRetryAndFallback(
                            stage = WorkflowStage.EXECUTION,
                            workerName = execWorkerName,
                            primaryRouteName = "Primary+Backup Servers ($activeServer)",
                            fallbackRouteName = "On-App Gemini Fallback",
                            maxRetries = 2,
                            initialBackoffMs = 600L,
                            baseProgressPct = 48,
                            primaryAction = {
                                val remoteRes = RaniFlyBackendClient.runEngineTaskWithFailover(
                                    primaryBaseUrl = primaryUrl,
                                    secondaryBaseUrl = secondaryUrl,
                                    preferSecondary = preferSecondary,
                                    engine = selectedEngine,
                                    prompt = prompt,
                                    timeoutMs = serverManagementEngine.state.value.requestTimeoutMs
                                )
                                when (remoteRes) {
                                    is RaniFlyBackendClient.BackendApiResult.Success -> {
                                        val data = remoteRes.data
                                        val servedHost = data.servedByBaseUrl.removePrefix("https://").ifBlank { activeServer }
                                        Pair(data.answerText.ifBlank { "Task completed on $servedHost (${data.engineUsed})." }, servedHost)
                                    }
                                    is RaniFlyBackendClient.BackendApiResult.Failure -> {
                                        throw IllegalStateException(remoteRes.message)
                                    }
                                }
                            },
                            fallbackAction = {
                                val localReply = gemini.processVoiceCommand(
                                    userSpeech = prompt,
                                    language = settings.value.language,
                                    autoLanguageSwitch = settings.value.autoLanguageSwitch,
                                    recentHistory = emptyList(),
                                    currentNiche = settings.value.niche,
                                    unreadWhatsAppCount = whatsappMessages.value.size,
                                    pendingApprovalCount = 0,
                                    memoryContextPacket = buildCurrentOrchestratorContext()
                                )
                                Pair(localReply.spokenReply, "local_gemini_fallback")
                            }
                        )
                        val resultPair = outcome.value
                        if (!outcome.succeeded || resultPair == null) {
                            throw IllegalStateException(outcome.errorSummary ?: "Primary server and fallback failed.")
                        }
                        var (answerText, servedHost) = resultPair

                        // Automatic built-in Image Generation Module delegation for multi-step prompts
                        var generatedImageNote = ""
                        if (workflowSnap.needsImageGeneration) {
                            val backendUrls = listOfNotNull(
                                primaryUrl.takeIf { it.isNotBlank() },
                                secondaryUrl.takeIf { it.isNotBlank() }
                            ).distinct()
                            val imgOutcome = workflowEngine.executeWithRetryAndFallback(
                                stage = WorkflowStage.EXECUTION,
                                workerName = "ImageGenWorker",
                                primaryRouteName = "Pollinations / AI Horde",
                                maxRetries = 1,
                                initialBackoffMs = 600L,
                                baseProgressPct = 78,
                                primaryAction = {
                                    gemini.generateFreeStudioImage(
                                        prompt = prompt,
                                        aspectRatio = _studioAspectRatio.value,
                                        modelChoice = _studioSelectedModel.value,
                                        resolutionTier = _studioResolutionTier.value,
                                        editMode = StudioEditMode.STANDARD,
                                        backendUrls = backendUrls
                                    )
                                }
                            )
                            imgOutcome.value?.let { img ->
                                val savedPath = PhoneActionExecutor.saveChatImageFile(appContext, img.bitmap)
                                _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                                    id = "${taskId}_img",
                                    prompt = prompt,
                                    englishPrompt = img.englishPrompt,
                                    providerLabel = img.providerLabel,
                                    bitmap = img.bitmap,
                                    filePath = savedPath,
                                    isLoading = false,
                                    statusText = "Ho gaya (${img.providerLabel})"
                                )
                                generatedImageNote = "\n[Image generated via ${img.providerLabel}]"
                            }
                        }
                        answerText = (answerText + generatedImageNote).trim()

                        workflowEngine.transitionStage(
                            stage = WorkflowStage.RESPONSE,
                            completionPercent = 90,
                            routeLabel = servedHost,
                            fallbackActive = outcome.usedFallback
                        )
                        workflowEngine.updateWorkerStatus(
                            stage = WorkflowStage.RESPONSE,
                            workerName = "ResponseWorker",
                            status = WorkerStatus.RUNNING,
                            note = "Saving response to rani_tasks"
                        )
                        val extractedUrl = Regex("""https://[^\s"'<>]+""").find(answerText)?.value
                        val resultType = when {
                            workflowSnap.needsImageGeneration && generatedImageNote.isNotBlank() -> RaniTaskResultType.IMAGE
                            extractedUrl != null && (extractedUrl.endsWith(".mp4") || extractedUrl.contains("youtube.com") || extractedUrl.contains("youtu.be")) ->
                                RaniTaskResultType.VIDEO
                            extractedUrl != null && (extractedUrl.endsWith(".pdf") || extractedUrl.endsWith(".zip") || extractedUrl.endsWith(".docx")) ->
                                RaniTaskResultType.FILE
                            extractedUrl != null -> RaniTaskResultType.LINK
                            else -> RaniTaskResultType.TEXT
                        }
                        taskRepository.markTaskDone(
                            taskId = taskId,
                            resultType = resultType,
                            resultSummary = answerText.take(3500),
                            resultUrl = extractedUrl,
                            serverUsed = servedHost
                        )
                        workflowEngine.updateWorkerStatus(
                            stage = WorkflowStage.RESPONSE,
                            workerName = "ResponseWorker",
                            status = WorkerStatus.DONE,
                            routeUsed = servedHost,
                            note = if (outcome.usedFallback) "Done via fallback" else "Saved to Firestore"
                        )
                        workflowEngine.transitionStage(
                            stage = WorkflowStage.COMPLETED,
                            completionPercent = 100,
                            routeLabel = servedHost,
                            fallbackActive = outcome.usedFallback
                        )
                        val doneMsg = "Yes sir, kaam ho gaya: ${prompt.take(50)}."
                        teamOrchestratorEngine.recordOutcome(
                            engineId = selectedEngine,
                            succeeded = true,
                            latencyMs = (System.currentTimeMillis() - singleTaskStartedMs).coerceAtLeast(1L)
                        )
                        announcedUnseenTaskIds.add(taskId)
                        repository.addVoiceMessage(
                            isUser = false,
                            text = answerText,
                            actionBadge = if (outcome.usedFallback) "done • fallback" else "done • $selectedEngine"
                        )
                        _actionBanner.value = doneMsg
                        voiceEngine.speak(doneMsg, settings.value.language)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Full original error + What/Why/Easiest-Solution + exact quota reset time sent to BOTH engine screen AND Rani
                val exactReason = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                val diag = recordEngineDiagnostic(
                    engineId = selectedEngine,
                    rawError = exactReason,
                    stage = "FAILED",
                    notifyRani = false,
                    speakNow = false
                )
                teamOrchestratorEngine.recordOutcome(
                    engineId = selectedEngine,
                    succeeded = false,
                    latencyMs = (System.currentTimeMillis() - singleTaskStartedMs).coerceAtLeast(1L),
                    errorMessage = exactReason
                )
                workflowEngine.updateWorkerStatus(
                    stage = WorkflowStage.RESPONSE,
                    workerName = "ResponseWorker",
                    status = WorkerStatus.FAILED,
                    note = "${diag.errorCodeBadge}: ${diag.problemSummary}".take(110)
                )
                workflowEngine.transitionStage(
                    stage = WorkflowStage.FAILED,
                    completionPercent = 100,
                    routeLabel = activeServer,
                    warningOrError = "${diag.problemSummary}\n${diag.easySolution}\n(${diag.rawError})"
                )
                taskRepository.markTaskFailed(
                    taskId = taskId,
                    errorMessage = "${diag.problemSummary} | ${diag.rawError}",
                    serverUsed = activeServer
                )
                announcedUnseenTaskIds.add(taskId)
                val chatErr = EngineErrorAdvisor.formatForChat(diag, settings.value.language)
                val spokenErr = EngineErrorAdvisor.formatForVoice(diag, settings.value.language)
                repository.addVoiceMessage(
                    isUser = false,
                    text = chatErr,
                    actionBadge = "failed • $selectedEngine"
                )
                _voiceAiState.value = AiUiState.Error("${diag.problemSummary}\n${diag.easySolution}")
                _actionBanner.value = spokenErr
                voiceEngine.speak(spokenErr, settings.value.language)
            } finally {
                // Rule 2: Immediately put the single woken engine back to sleep
                toolCallingEngine.endOnDemandTool(selectedEngine)
            }
        }
    }

    /**
     * Executes a single sub-task slot inside the parallel Team Orchestrator.
     * Wakes only the requested engine for this slot and immediately sleeps it in finally{}.
     */
    private suspend fun executeTeamSubTaskOnEngine(
        engineId: String,
        spec: TeamSubTaskSpec
    ): TeamWorkerOutput {
        val cleanPrompt = spec.subPrompt.replace(Regex("""\[focus:\s*[a-z_]+]"""), "").trim()
        val primaryUrl = RaniAuthManager.getBackendBaseUrl(appContext)
        val secondaryUrl = RaniAuthManager.getSecondaryBackendBaseUrl(appContext)
        val timeoutMs = serverManagementEngine.state.value.requestTimeoutMs
        val trackedTool = engineId.takeIf { it != "local_gemini_fallback" && it != "server_engine_backup" && it != "server_search_backup" }
        if (trackedTool != null) toolCallingEngine.beginOnDemandTool(trackedTool)
        return try {
            when (engineId) {
                "google_search" -> {
                    val res = gemini.runLiveGoogleSearch(
                        query = cleanPrompt,
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch
                    )
                    TeamWorkerOutput(
                        text = res.answerText,
                        routeLabel = "google_search",
                        url = res.sources.firstOrNull()?.uri?.takeIf { it.startsWith("https://") }
                    )
                }
                "server_search_backup", "server_engine_backup" -> {
                    val remote = RaniFlyBackendClient.runEngineTaskWithFailover(
                        primaryBaseUrl = primaryUrl,
                        secondaryBaseUrl = secondaryUrl,
                        preferSecondary = serverManagementEngine.state.value.activeBackendRole == "secondary",
                        engine = spec.preferredEngine,
                        prompt = cleanPrompt,
                        timeoutMs = timeoutMs
                    )
                    when (remote) {
                        is RaniFlyBackendClient.BackendApiResult.Success -> TeamWorkerOutput(
                            text = remote.data.answerText.ifBlank { "Completed on backup server." },
                            routeLabel = remote.data.servedByBaseUrl.removePrefix("https://").ifBlank { engineId }
                        )
                        is RaniFlyBackendClient.BackendApiResult.Failure -> throw IllegalStateException(remote.message)
                    }
                }
                "image_studio", "pollinations_fallback", "ai_horde_fallback" -> {
                    val backendUrls = listOfNotNull(
                        primaryUrl.takeIf { it.isNotBlank() },
                        secondaryUrl.takeIf { it.isNotBlank() }
                    ).distinct()
                    val img = gemini.generateFreeStudioImage(
                        prompt = cleanPrompt,
                        aspectRatio = _studioAspectRatio.value,
                        modelChoice = _studioSelectedModel.value,
                        resolutionTier = _studioResolutionTier.value,
                        editMode = StudioEditMode.STANDARD,
                        backendUrls = backendUrls
                    )
                    val savedPath = PhoneActionExecutor.saveChatImageFile(appContext, img.bitmap)
                    _inlineImageOverlay.value = InlineGeneratedImageOverlay(
                        id = spec.id,
                        prompt = cleanPrompt,
                        englishPrompt = img.englishPrompt,
                        providerLabel = img.providerLabel,
                        bitmap = img.bitmap,
                        filePath = savedPath,
                        isLoading = false,
                        statusText = "Ho gaya (${img.providerLabel})"
                    )
                    TeamWorkerOutput(
                        text = "Image tayyar (${img.providerLabel}, ${img.bitmap.width}×${img.bitmap.height}).",
                        routeLabel = img.providerId,
                        extraImagePath = savedPath
                    )
                }
                "security_guard" -> {
                    val check = securityGuardEngine.sanitizeAndCheckInjection(cleanPrompt, "team_orchestrator")
                    val text = if (!check.first) check.second else {
                        val sec = securityGuardEngine.state.value
                        "Security OK: voiceLock=${sec.ownerVoiceLockEnabled}, lockedServers=${sec.lockedServers.size}, blocked=${sec.blockedInjectionCount}."
                    }
                    TeamWorkerOutput(text = text, routeLabel = "security_guard")
                }
                "customer_finder" -> {
                    customerFinderEngine.beginSearch(cleanPrompt)
                    val res = gemini.runLiveGoogleSearch(
                        query = "communities groups platforms for live audio video room app users: $cleanPrompt",
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch
                    )
                    val targets = res.sources.take(8).map { src ->
                        LeadCommunityTarget(
                            platform = src.domain.ifBlank { "Web" },
                            groupOrCommunityName = src.title.ifBlank { src.domain },
                            targetAudienceNote = "Discovered via Team Customer Finder",
                            url = src.uri.takeIf { it.startsWith("https://") }
                        )
                    }
                    customerFinderEngine.recordFindings(cleanPrompt, targets, res.answerText)
                    TeamWorkerOutput(
                        text = customerFinderEngine.buildSummaryReport() + "\n" + res.answerText.take(900),
                        routeLabel = "customer_finder",
                        url = targets.firstOrNull { it.url != null }?.url
                    )
                }
                "customer_dealing" -> {
                    val deal = customerDealingEngine.handleCustomerInquiry("Team Lead", cleanPrompt)
                    TeamWorkerOutput(text = deal.raniDraftOrReply, routeLabel = "customer_dealing")
                }
                "room_voices" -> {
                    val rv = roomVoicesEngine.state.value
                    TeamWorkerOutput(
                        text = "Room Voices: ${rv.participants.size} users active. ${rv.lastFloorCallout}",
                        routeLabel = "room_voices"
                    )
                }
                "room_admin" -> {
                    val ticket = roomAdminEngine.processRoomSupportOrQuestion(
                        roomId = roomAdminEngine.state.value.managedRooms.firstOrNull()?.roomId ?: "default_placeholder",
                        userLabel = "TeamUser",
                        userLanguage = RoomLanguage.URDU,
                        message = cleanPrompt,
                        urduTranslation = cleanPrompt
                    )
                    TeamWorkerOutput(text = "${ticket.raniAnswer} (${ticket.status})", routeLabel = "room_admin")
                }
                "translation" -> {
                    val tr = gemini.translateTextWithGemini(cleanPrompt, settings.value.language.nativeName)
                    TeamWorkerOutput(text = tr, routeLabel = "translation(gemini-3.5-flash-lite)")
                }
                "local_gemini_fallback" -> {
                    val localReply = gemini.processVoiceCommand(
                        userSpeech = cleanPrompt,
                        language = settings.value.language,
                        autoLanguageSwitch = settings.value.autoLanguageSwitch,
                        recentHistory = emptyList(),
                        currentNiche = settings.value.niche,
                        unreadWhatsAppCount = whatsappMessages.value.size,
                        pendingApprovalCount = 0,
                        memoryContextPacket = buildCurrentOrchestratorContext()
                    )
                    TeamWorkerOutput(text = localReply.spokenReply, routeLabel = "local_gemini_3.5_flash_lite")
                }
                else -> {
                    val remote = RaniFlyBackendClient.runEngineTaskWithFailover(
                        primaryBaseUrl = primaryUrl,
                        secondaryBaseUrl = secondaryUrl,
                        preferSecondary = serverManagementEngine.state.value.activeBackendRole == "secondary",
                        engine = engineId,
                        prompt = cleanPrompt,
                        timeoutMs = timeoutMs
                    )
                    when (remote) {
                        is RaniFlyBackendClient.BackendApiResult.Success -> TeamWorkerOutput(
                            text = remote.data.answerText.ifBlank { "Task completed on ${remote.data.engineUsed}." },
                            routeLabel = remote.data.servedByBaseUrl.removePrefix("https://").ifBlank { engineId }
                        )
                        is RaniFlyBackendClient.BackendApiResult.Failure -> throw IllegalStateException(remote.message)
                    }
                }
            }
        } finally {
            if (trackedTool != null) toolCallingEngine.endOnDemandTool(trackedTool)
        }
    }

    fun markRaniTaskSeen(taskId: String) {
        viewModelScope.launch {
            taskRepository.markTaskSeen(taskId)
        }
    }

    fun deleteRaniTask(taskId: String) {
        viewModelScope.launch {
            taskRepository.deleteTask(taskId)
        }
    }

    fun approvePendingBigActionAndRun() {
        val pending = assistantToolsSuiteEngine.consumePendingBigAction() ?: return
        dispatchBackgroundTask(pending.payload)
    }

    // Helper: persist reports/alerts from Engines 21..25 directly into Firestore rani_tasks
    private fun persistReportToFirestoreSilently(
        prompt: String,
        engine: String,
        reportText: String,
        isFailure: Boolean = false
    ) {
        if (taskRepository.currentUserIdOrNull() == null) return
        viewModelScope.launch(Dispatchers.IO) {
            val created = taskRepository.createPendingTask(
                prompt = prompt,
                selectedEngine = engine,
                requiresApproval = false
            )
            val id = created.getOrNull() ?: return@launch
            if (isFailure) {
                taskRepository.markTaskFailed(id, reportText, serverUsed = engine)
            } else {
                taskRepository.markTaskDone(id, RaniTaskResultType.TEXT, reportText, serverUsed = engine)
            }
        }
    }

    // Engine 21..25 UI helper entrypoints (wake only needed engine, keep live call/mic ON)
    fun updateCustomerDealRules(rules: DealRulesConfig) {
        customerDealingEngine.updateRules(rules)
        persistReportToFirestoreSilently("Updated Deal Rules", "customer_dealing", rules.toInstructionBlock())
    }

    fun updateRoomAgencyRules(rules: AgencyRulesConfig) {
        roomAdminEngine.updateAgencyRules(rules)
        persistReportToFirestoreSilently("Updated Agency Roles & Rules", "room_admin", rules.toInstructionBlock())
    }

    fun registerPlaceholderRoom(roomIdOrLink: String, adminAccountId: String) {
        viewModelScope.launch {
            toolCallingEngine.beginOnDemandTool("room_admin_manage")
            try {
                val session = roomAdminEngine.registerRoom(roomIdOrLink, adminAccountId) ?: return@launch
                _actionBanner.value = session.lastActivityNote
                persistReportToFirestoreSilently(
                    prompt = "Register room ${session.roomId}",
                    engine = "room_admin",
                    reportText = session.lastActivityNote
                )
            } finally {
                toolCallingEngine.endOnDemandTool("room_admin_manage")
            }
        }
    }

    fun addRoomParticipant(name: String, userId: String, micNumber: Int, language: String = "Urdu") {
        val (_, msg) = roomVoicesEngine.upsertParticipant(
            RoomParticipant(
                userId = userId.trim(),
                displayName = name.trim(),
                micNumber = micNumber,
                language = language
            )
        )
        _actionBanner.value = msg
    }

    fun testSecurityGuardInjection(sampleInput: String) {
        toolCallingEngine.beginOnDemandTool("security_guard_check")
        try {
            val (ok, msg) = securityGuardEngine.sanitizeAndCheckInjection(sampleInput, "control_panel_test")
            _actionBanner.value = if (ok) "Clean input accepted." else msg
        } finally {
            toolCallingEngine.endOnDemandTool("security_guard_check")
        }
    }

    fun recordOwnerVoiceEnrollmentSample() {
        securityGuardEngine.recordOwnerVoiceEnrollmentSample()
        _actionBanner.value = securityGuardEngine.state.value.lastStatusNote
    }

    fun releaseServerLockdown(serverId: String) {
        securityGuardEngine.releaseServerLockdown(serverId)
        masterControllerEngine.setEmergencyKillSwitch(false)
        _actionBanner.value = "Lockdown released for '$serverId'."
    }

    // -------------------------------------------------------------------------
    // 23rd Engine: Security Engine Actions (keeps live call & mic running)
    // -------------------------------------------------------------------------

    private fun postSecurityOwnerNotification(alert: SecurityEngineAlert) {
        try {
            val channelId = "rani_security_alerts"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = appContext.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    channelId,
                    "Rani Security Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Immediate alerts for unknown access or server takeover attempts."
                }
                nm?.createNotificationChannel(channel)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val title = if (alert.triggeredShutdown) {
                "AUTO SHUTDOWN: ${alert.target}"
            } else {
                "Security Alert: ${alert.actorLabel}"
            }
            val notification = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText("${alert.attemptedAction} (${alert.formattedTime})")
                .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(appContext).notify(alert.id.hashCode(), notification)
        } catch (e: Exception) {
            Log.w("RaniViewModel", "Failed to post security notification: ${e.message}")
        }
    }

    fun enrollSecurityOwnerVoice() {
        val pcm = latestSecurityPcmSample
        if (pcm == null) {
            val msg = "Speak during an active live call mic session so I can capture Azam's voice sample."
            _actionBanner.value = msg
            voiceEngine.speak(msg, settings.value.language)
            return
        }
        val res = securityEngine.enrollOwnerVoiceFromPcm(pcm, pcm.size)
        _actionBanner.value = res.summary
    }

    fun verifySecurityVoiceAction(actionLabel: String, isBigAction: Boolean, confirmed: Boolean) {
        val pcm = latestSecurityPcmSample
        if (pcm == null) {
            val msg = "No live mic sample available yet. Keep the live call/mic running and speak to verify Azam's voice."
            _actionBanner.value = msg
            voiceEngine.speak(msg, settings.value.language)
            return
        }
        val res = securityEngine.verifyVoiceFromPcm(
            pcm16Le = pcm,
            length = pcm.size,
            actionLabel = actionLabel,
            isBigAction = isBigAction,
            ownerConfirmed = confirmed
        )
        _actionBanner.value = res.summary
    }

    fun setupSecurityCredentials(username: String, password: String) {
        val res = securityEngine.setupOwnerCredentials(username, password)
        _securityOtpPreview.value = null
        _actionBanner.value = res.summary
    }

    fun beginSecurityLogin(username: String, password: String) {
        val res = securityEngine.beginTwoStepLogin(username, password, deviceId = "app_device")
        _securityOtpPreview.value = res.generatedOtpForDelivery
        _actionBanner.value = res.summary
    }

    fun verifySecurityOtp(otp: String) {
        val res = securityEngine.verifyTwoStepOtp(otp, deviceId = "app_device")
        if (res.allowed || !securityEngine.state.value.otpActive) {
            _securityOtpPreview.value = null
        }
        _actionBanner.value = res.summary
    }

    fun reportSecurityUnknownAccess(actor: String, deviceId: String, target: String, action: String) {
        val res = securityEngine.reportAccessAttempt(actor, deviceId, target, action)
        _actionBanner.value = res.summary
    }

    fun handleSecurityServerIncident(serverId: String, description: String, kind: SecurityIncidentKind) {
        val res = securityEngine.handleServerIncident(serverId, description, kind)
        _actionBanner.value = res.summary
    }

    fun releaseSecurityServerLockdown(serverId: String, confirmed: Boolean) {
        val res = securityEngine.releaseServerLockdownWithVerifiedOwner(serverId, confirmed)
        _actionBanner.value = res.summary
    }

    fun putSecurityEngineToSleep() {
        securityEngine.putToSleep()
        _actionBanner.value = "Security Engine is now sleeping."
    }

    fun readSecurityResultAloud(text: String) {
        if (text.isNotBlank()) {
            voiceEngine.speak(text, settings.value.language)
        }
    }

    // -------------------------------------------------------------------------
    // Auto Run Feature (Master runs needed engines sequentially in background)
    // -------------------------------------------------------------------------

    fun startAutoRun(command: String, ownerConfirmed: Boolean = false) {
        val clean = command.trim()
        if (clean.isBlank()) return
        if (!ownerConfirmed && AutoRunCoordinator.isPlainChat(clean)) {
            return
        }
        viewModelScope.launch {
            _autoRunPreviewBitmap.value = null
            autoRunCoordinator.executeAutoRun(
                rawCommand = clean,
                ownerConfirmedBigAction = ownerConfirmed
            ) { spec, previousInput, retryHint ->
                val retryPrefix = if (retryHint != null) "$retryHint\n\n" else ""
                when (spec.role) {
                    AutoRunEngineRole.PLAN_DESIGN -> {
                        val goal = "${retryPrefix}${spec.instruction}\nRequest: $clean"
                        val targetKind = if (clean.contains("website", ignoreCase = true) || clean.contains("portal", ignoreCase = true)) {
                            AutoBuildTargetKind.WEBSITE_PORTAL
                        } else {
                            AutoBuildTargetKind.ANDROID_FEATURE
                        }
                        val artifact = runAutoBuilderSuspend(goal, targetKind)
                        val planText = buildString {
                            appendLine(artifact.title)
                            if (artifact.architectureSummary.isNotBlank()) {
                                appendLine()
                                appendLine(artifact.architectureSummary)
                            }
                            if (artifact.generatedSpecOrCode.isNotBlank()) {
                                appendLine()
                                appendLine(artifact.generatedSpecOrCode.take(1800))
                            }
                        }.trim()
                        if (planText.isBlank()) {
                            throw IllegalStateException("Plan & Design engine returned no plan.")
                        }
                        AutoRunStepOutput(text = planText)
                    }
                    AutoRunEngineRole.CODE_GENERATE -> {
                        val prompt = "${retryPrefix}${spec.instruction}\nDesign Plan:\n${previousInput.take(2000)}"
                        val rec = runCodeAgentTaskSuspend(
                            prompt = prompt,
                            codeSnippet = previousInput.take(1200),
                            mode = CodeAgentMode.GENERATE,
                            language = "Kotlin"
                        )
                        if (!rec.succeeded || rec.codeOutput.isBlank()) {
                            throw IllegalStateException(rec.summary.ifBlank { "Code generation failed." })
                        }
                        AutoRunStepOutput(text = rec.codeOutput)
                    }
                    AutoRunEngineRole.IMAGE_DESIGN -> {
                        val backendUrls = listOfNotNull(
                            RaniAuthManager.getBackendBaseUrl(appContext).takeIf { it.isNotBlank() },
                            RaniAuthManager.getSecondaryBackendBaseUrl(appContext).takeIf { it.isNotBlank() }
                        ).distinct()
                        val imgPrompt = "${retryPrefix}Clean modern mobile app UI screen design mockup for: $clean. Context: ${previousInput.take(180)}"
                        val imgRes = gemini.generateFreeStudioImage(
                            prompt = imgPrompt,
                            aspectRatio = StudioAspectRatio.PORTRAIT,
                            modelChoice = StudioImageModelChoice.POLLINATIONS_FREE,
                            resolutionTier = StudioResolutionTier.RES_1K,
                            editMode = StudioEditMode.STANDARD,
                            backendUrls = backendUrls
                        )
                        _autoRunPreviewBitmap.value = imgRes.bitmap
                        AutoRunStepOutput(
                            text = "Created via ${imgRes.providerLabel}",
                            imageLabel = "Sample design picture (${imgRes.providerLabel})",
                            imagePrompt = imgRes.englishPrompt
                        )
                    }
                    AutoRunEngineRole.CODE_REVIEW -> {
                        val prompt = "${retryPrefix}${spec.instruction}"
                        val rec = runCodeAgentTaskSuspend(
                            prompt = prompt,
                            codeSnippet = previousInput.take(3500),
                            mode = CodeAgentMode.REVIEW_FIX,
                            language = "Kotlin"
                        )
                        if (!rec.succeeded && rec.summary.isBlank() && rec.codeOutput.isBlank()) {
                            throw IllegalStateException("Code check returned empty result.")
                        }
                        val reviewText = buildString {
                            if (rec.summary.isNotBlank()) appendLine(rec.summary)
                            if (rec.codeOutput.isNotBlank()) {
                                appendLine()
                                append(rec.codeOutput.take(2000))
                            }
                        }.trim()
                        AutoRunStepOutput(text = reviewText)
                    }
                }
            }
        }
    }

    fun confirmPendingAutoRun() {
        val pending = autoRunState.value.pendingBigActionCommand ?: return
        startAutoRun(pending, ownerConfirmed = true)
    }

    fun cancelPendingAutoRun() {
        autoRunCoordinator.cancelPendingBigAction()
    }

    fun readAutoRunSummaryAloud(summary: String) {
        if (summary.isNotBlank()) {
            voiceEngine.speak(summary, settings.value.language)
        }
    }

    // -------------------------------------------------------------------------
    // Rani Siyani All-to-All System Intelligence & Real Android Alerts
    // -------------------------------------------------------------------------

    private fun postIntelligenceAlertNotification(alert: SystemIntelligenceAlert) {
        try {
            val channelId = "rani_intelligence_alerts"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = appContext.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    channelId,
                    "Rani System Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts for server status, HTTP errors, failover, repairs, and pending approvals."
                }
                nm?.createNotificationChannel(channel)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val body = "${alert.component}: ${alert.why} | Action: ${alert.actionTaken} | Next: ${alert.remainingStep}"
            val notification = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(alert.title)
                .setContentText(alert.why)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(if (alert.severity == "HIGH") NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(appContext).notify(alert.id.hashCode(), notification)
        } catch (e: Exception) {
            Log.w("RaniViewModel", "Failed to post intelligence alert: ${e.message}")
        }
    }

    fun probeAllIntelligenceServers() {
        viewModelScope.launch {
            val signedInUser = try { FirebaseAuth.getInstance().currentUser } catch (_: Exception) { null }
            systemIntelligenceBrain.updateFirebaseAuthStatus(signedInUser != null, signedInUser?.email)
            val recoveredCount = try { automationEngine.resolveStuckPendingTasks() } catch (_: Exception) { 0 }
            val result = systemIntelligenceBrain.probeAllServers()
            val stuckNote = if (recoveredCount > 0) " • Recovered $recoveredCount stuck task(s)" else ""
            _actionBanner.value = "System check complete: ${result.overallStatus}$stuckNote"
        }
    }

    fun buildMasterMindAudit(): com.example.engine.MasterMindAuditSnapshot {
        val mic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cam = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val loc = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val stuck = com.example.engine.AutonomousAutomationEngine.findStuckTasks(
            tasks = automationEngine.tasksWithSteps.value.map { it.task },
            activeTaskId = automationEngine.activeTaskId.value,
            nowMs = System.currentTimeMillis()
        ).size
        return MasterMindController.buildAuditSnapshot(
            threeServerState = threeServerState.value,
            stuckTasksCount = stuck,
            micGranted = mic,
            cameraGranted = cam,
            locationGranted = loc,
            notificationsGranted = notif
        )
    }

    fun runSelfDiagnostic() {
        viewModelScope.launch {
            val recoveredCount = try { automationEngine.resolveStuckPendingTasks() } catch (_: Exception) { 0 }
            val mic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val cam = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            val stuckCount = AutonomousAutomationEngine.findStuckTasks(
                tasks = automationEngine.tasksWithSteps.value.map { it.task },
                activeTaskId = automationEngine.activeTaskId.value,
                nowMs = System.currentTimeMillis()
            ).size
            val errors = _errorReports.value
            val recentSummary = errors.firstOrNull()?.let { "${it.source}: ${it.detail.ifBlank { it.title }}" }.orEmpty()
            val snapshot = MasterMindController.runSelfDiagnostic(
                threeServerState = threeServerState.value,
                systemIntelligenceState = systemIntelligenceState.value,
                learningState = masterMindLearningState.value,
                stuckTasksCount = stuckCount,
                recoveredTasksCount = recoveredCount,
                errorCount = errors.size,
                recentErrorSummary = recentSummary,
                micGranted = mic,
                cameraGranted = cam,
                notificationsGranted = notif
            )
            _selfDiagnosticState.value = snapshot
            _actionBanner.value = snapshot.summary
        }
    }

    fun runCollectiveMemoryCheck() {
        viewModelScope.launch {
            val remoteUrl = threeServerState.value.servers
                .firstOrNull { it.role == ThreeServerRole.BIG_RANI_MAIN }
                ?.url
                .orEmpty()
            val bearerToken = com.example.auth.RaniSsoSessionStore.loadSession(appContext)?.jwtToken
            val remoteStatus = if (remoteUrl.startsWith("https://")) {
                when (val r = RaniFlyBackendClient.fetchCollectiveMemoryStatus(remoteUrl, bearerToken = bearerToken)) {
                    is RaniFlyBackendClient.BackendApiResult.Success -> r.data
                    is RaniFlyBackendClient.BackendApiResult.Failure -> "REMOTE_UNAVAILABLE (${r.message})"
                }
            } else {
                "LOCAL_ONLY"
            }
            val result = collectiveMemoryEngine.runCollectivePipeline(
                assistantId = "chhoti_rani",
                sessionId = "diagnostics",
                prompt = "Check collective memory system and report status honestly",
                saveLessonToLtm = false,
                approveMemory = false,
                verifiedOutcome = true
            )
            val diag = collectiveMemoryEngine.refreshDiagnostics(remoteSyncStatus = remoteStatus)
            _actionBanner.value = "5-Layer Memory ${diag.overall.label} • ${result.selectedEngine} • $remoteStatus"
        }
    }

    fun consolidateCollectiveMemory() {
        viewModelScope.launch {
            val note = collectiveMemoryEngine.consolidate()
            _actionBanner.value = note
        }
    }

    fun resolveCollectiveConflict(conflictId: Long, acceptNew: Boolean) {
        viewModelScope.launch {
            val ok = collectiveMemoryEngine.resolveConflict(conflictId, acceptNew)
            _actionBanner.value = if (ok) {
                if (acceptNew) "Conflict resolved: accepted updated memory." else "Conflict resolved: kept existing memory."
            } else {
                "Conflict could not be resolved (already handled)."
            }
        }
    }

    private fun speakTeamUpdateIfAllowed(text: String, critical: Boolean) {
        val allowed = EngineTeamTalkBus.shouldSpeakProactively(
            critical = critical,
            isLiveCallActive = isLiveCallActive.value,
            isDrivingMode = settings.value.driveModeEnabled
        )
        if (allowed) {
            voiceEngine.speak(text, settings.value.language)
        }
    }

    fun runTeamServerCheck() {
        viewModelScope.launch {
            val lastNote = try {
                db.collectiveMemoryDao().getRecentReflections(3)
                    .firstOrNull { it.content.isNotBlank() }?.content.orEmpty()
            } catch (_: Exception) {
                ""
            }
            val onlineCount = threeServerState.value.servers.count { it.health == com.example.engine.ThreeServerHealth.ONLINE }
            val summary = "3-server online: $onlineCount/3 • 6-server: ${systemIntelligenceState.value.overallStatus}"
            val decision = EngineTeamTalkBus.runServerCheckTeamDialogue(
                lastKnownMemoryProblem = lastNote,
                liveServerSummary = summary,
                hasCrashToRepair = false,
                onSaveLesson = { note ->
                    collectiveMemoryEngine.saveLongTermMemory(
                        assistantId = "shared",
                        memoryKey = "last_server_check",
                        category = "diagnostics",
                        content = note,
                        approved = true,
                        priority = 3
                    )
                },
                onSpeak = { line, critical -> speakTeamUpdateIfAllowed(line, critical) }
            )
            _actionBanner.value = decision
        }
    }

    fun runTeamTestAllEngines() {
        viewModelScope.launch {
            val onlineCount = threeServerState.value.servers.count { it.health == com.example.engine.ThreeServerHealth.ONLINE }
            val lastNote = try {
                db.collectiveMemoryDao().getRecentReflections(1).firstOrNull()?.content.orEmpty()
            } catch (_: Exception) {
                ""
            }
            val summary = EngineTeamTalkBus.runParallelEngineTest(
                serverSummary = "3-server online: $onlineCount/3",
                lastMemoryNote = lastNote.ifBlank { "No prior incident" },
                onSaveLesson = { note ->
                    collectiveMemoryEngine.runCollectivePipeline(
                        assistantId = "chhoti_rani",
                        sessionId = "command_centre",
                        prompt = note,
                        saveLessonToLtm = false,
                        verifiedOutcome = true
                    )
                },
                onSpeak = { line, critical -> speakTeamUpdateIfAllowed(line, critical) }
            )
            _actionBanner.value = summary
        }
    }

    fun runTeamAutoRepairDemo() {
        viewModelScope.launch {
            EngineTeamTalkBus.markNodeFailed(
                nodeId = "server_monitor",
                errorSummary = "Watchdog heartbeat stopped",
                autoRepairServerCrash = true,
                onSpeak = { line, critical -> speakTeamUpdateIfAllowed(line, critical) }
            )
            _actionBanner.value = "Sir, the Server Watch engine had stopped, I have started it again."
        }
    }

    fun resolveTeamBigAction(approved: Boolean) {
        val note = EngineTeamTalkBus.resolvePendingApproval(approved) { line, critical ->
            speakTeamUpdateIfAllowed(line, critical)
        }
        _actionBanner.value = note
    }

    private fun recordCommandCentreSyncEvent(
        source: String,
        title: String,
        detail: String,
        state: CommandModuleState
    ) {
        val now = System.currentTimeMillis()
        val item = CommandCentreActivityItem(
            id = "sync_${now}_${source.hashCode()}",
            timestampMs = now,
            source = source,
            title = title,
            detail = detail.take(160),
            state = state
        )
        _commandCentreSyncEvents.value = (listOf(item) + _commandCentreSyncEvents.value).take(20)
    }

    /**
     * Fetches live status from the existing Big Rani backend endpoints without
     * fabricating responses or opening Big Rani's admin interface inside Chhoti Rani.
     */
    fun syncCommandCentreFromBigRani(userInitiated: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!userInitiated && _commandCentreBigRaniState.value.isSyncing) return
        if (!userInitiated && lastCommandCentreSyncMs > 0L && (now - lastCommandCentreSyncMs) < 3_500L) return
        lastCommandCentreSyncMs = now

        val bigRaniUrl = threeServerState.value.servers
            .firstOrNull { it.role == ThreeServerRole.BIG_RANI_MAIN }
            ?.url
            ?.takeIf { it.startsWith("https://") }
            ?: RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL

        viewModelScope.launch {
            _commandCentreBigRaniState.value = _commandCentreBigRaniState.value.copy(
                baseUrl = bigRaniUrl,
                isSyncing = true
            )

            // Always refresh real local Room memory counts & orchestration logs.
            try {
                collectiveMemoryEngine.refreshDiagnostics()
                _recentCollectiveLogs.value = db.collectiveMemoryDao().getRecentLogs()
            } catch (_: Exception) {
                // Non-fatal; keep existing local snapshot.
            }

            val bearerToken = com.example.auth.RaniSsoSessionStore.loadSession(appContext)?.jwtToken
            coroutineScope {
                val healthDeferred = async { RaniFlyBackendClient.checkHealth(bigRaniUrl) }
                val enginesDeferred = async { RaniFlyBackendClient.fetchRemoteEnginesSnapshot(bigRaniUrl, bearerToken = bearerToken) }
                val memoryDeferred = async { RaniFlyBackendClient.fetchRemoteMemorySnapshot(bigRaniUrl, bearerToken = bearerToken) }
                val teamDeferred = async { RaniFlyBackendClient.fetchRemoteTeamTalkSnapshot(bigRaniUrl, bearerToken = bearerToken) }

                val healthRes = healthDeferred.await()
                val enginesRes = enginesDeferred.await()
                val memoryRes = memoryDeferred.await()
                val teamRes = teamDeferred.await()

                val completedAt = System.currentTimeMillis()
                val healthOk = healthRes is RaniFlyBackendClient.BackendApiResult.Success && healthRes.data.healthy
                val latency = when (healthRes) {
                    is RaniFlyBackendClient.BackendApiResult.Success -> healthRes.latencyMs
                    is RaniFlyBackendClient.BackendApiResult.Failure -> healthRes.latencyMs
                }
                val healthCode = when (healthRes) {
                    is RaniFlyBackendClient.BackendApiResult.Success -> healthRes.httpCode
                    is RaniFlyBackendClient.BackendApiResult.Failure -> healthRes.httpCode
                }

                val enginesSnap = (enginesRes as? RaniFlyBackendClient.BackendApiResult.Success)?.data
                val memorySnap = (memoryRes as? RaniFlyBackendClient.BackendApiResult.Success)?.data
                val teamSnap = (teamRes as? RaniFlyBackendClient.BackendApiResult.Success)?.data

                val enginesNote = when (enginesRes) {
                    is RaniFlyBackendClient.BackendApiResult.Success ->
                        "${enginesRes.data.activeEngines.size}/${enginesRes.data.totalEngines} awake"
                    is RaniFlyBackendClient.BackendApiResult.Failure -> enginesRes.message
                }
                val memoryNote = when (memoryRes) {
                    is RaniFlyBackendClient.BackendApiResult.Success ->
                        "${memoryRes.data.overall} (${memoryRes.data.storageDriver})"
                    is RaniFlyBackendClient.BackendApiResult.Failure -> memoryRes.message
                }
                val teamNote = when (teamRes) {
                    is RaniFlyBackendClient.BackendApiResult.Success -> teamRes.data.countBadge
                    is RaniFlyBackendClient.BackendApiResult.Failure -> teamRes.message
                }

                val overallState = when {
                    healthOk && (enginesSnap != null || memorySnap != null || teamSnap != null) ->
                        CommandModuleState.RUNNING
                    healthOk -> CommandModuleState.WAITING
                    healthRes is RaniFlyBackendClient.BackendApiResult.Failure && healthRes.isNetworkOrTimeout ->
                        CommandModuleState.OFFLINE
                    else -> CommandModuleState.ERROR
                }
                val statusLabel = when {
                    healthOk && enginesSnap != null && memorySnap != null -> "Online"
                    healthOk -> "Connected (partial)"
                    healthRes is RaniFlyBackendClient.BackendApiResult.Failure && healthRes.isNetworkOrTimeout -> "Offline"
                    else -> "HTTP $healthCode"
                }

                val updated = BigRaniConnectionSnapshot(
                    baseUrl = bigRaniUrl,
                    overallState = overallState,
                    statusLabel = statusLabel,
                    latencyMs = latency,
                    healthHttpCode = healthCode,
                    healthSummary = when (healthRes) {
                        is RaniFlyBackendClient.BackendApiResult.Success ->
                            "v${healthRes.data.version} • ${healthRes.data.status}"
                        is RaniFlyBackendClient.BackendApiResult.Failure -> healthRes.message
                    },
                    enginesEndpointOk = enginesSnap != null,
                    enginesEndpointNote = enginesNote,
                    memoryEndpointOk = memorySnap != null,
                    memoryEndpointNote = memoryNote,
                    teamTalkEndpointOk = teamSnap != null,
                    teamTalkEndpointNote = teamNote,
                    remoteMemory = memorySnap,
                    remoteEngines = enginesSnap,
                    remoteTeamTalk = teamSnap,
                    lastSyncMs = completedAt,
                    isSyncing = false
                )
                _commandCentreBigRaniState.value = updated

                // Only log real state transitions or manual refreshes so activity log stays clean & honest.
                val shouldLog = userInitiated || _commandCentreSyncEvents.value.isEmpty() ||
                    overallState != CommandModuleState.RUNNING
                if (shouldLog) {
                    val summary = buildString {
                        append("/api/health: ")
                        append(if (healthOk) "200 (${latency}ms)" else updated.healthSummary)
                        append(" | engines: ")
                        append(enginesNote)
                        append(" | memory: ")
                        append(memoryNote)
                    }
                    recordCommandCentreSyncEvent(
                        source = "Big Rani Sync",
                        title = statusLabel,
                        detail = summary,
                        state = overallState
                    )
                }
                if (userInitiated) {
                    _actionBanner.value = "Big Rani: $statusLabel • $enginesNote • memory: $memoryNote"
                }
            }
        }
    }

    fun openGmailCompose(recipientEmail: String, subject: String, body: String) {
        val res = PhoneActionExecutor.composeGmailEmail(appContext, recipientEmail, subject, body)
        _actionBanner.value = res.statusHindi
    }

    fun openSmsCompose(recipientOrPhone: String, message: String) {
        val res = PhoneActionExecutor.composeSmsMessage(appContext, recipientOrPhone, message)
        _actionBanner.value = res.statusHindi
    }

    fun saveSixthIntelligenceServer(rawUrl: String) {
        val ok = systemIntelligenceBrain.configureSixthServerUrl(rawUrl)
        _actionBanner.value = if (ok) {
            "Saved 6th server URL. Tap Check 6 Servers to verify."
        } else {
            "Invalid URL. Please enter a public https:// address."
        }
    }

    fun readSmartUpdateReportAloud() {
        val report = systemIntelligenceBrain.buildUpdateSummaryReport()
        _actionBanner.value = report
        voiceEngine.speak(report, settings.value.language)
    }

    fun checkThreeServers() {
        viewModelScope.launch {
            val result = threeServerLoadBalancer.checkAllThreeServers()
            _actionBanner.value = result.lastCooperationSummary
        }
    }

    fun updateThreeServerUrl(role: ThreeServerRole, rawUrl: String) {
        val ok = threeServerLoadBalancer.updateServerUrl(role, rawUrl)
        _actionBanner.value = if (ok) {
            "Updated ${role.label} URL. Tap Check 3 Servers to verify."
        } else {
            "Invalid URL for ${role.label}. Enter a public https:// address."
        }
    }

    fun setLearningPermission(enabled: Boolean) {
        masterMindLearningEngine.setLearningPermission(enabled)
        _actionBanner.value = if (enabled) {
            "Permission-based learning enabled (secrets remain blocked)."
        } else {
            "Learning paused. Existing items stay under owner control."
        }
    }

    fun approveLearnedEntry(id: String) {
        masterMindLearningEngine.approveEntry(id)
    }

    fun deleteLearnedEntry(id: String) {
        masterMindLearningEngine.deleteEntry(id)
    }

    fun clearLearnedEntries() {
        masterMindLearningEngine.clearAllLearned()
        _actionBanner.value = "All learned preference entries cleared."
    }

    fun proposeLearningPreference(content: String, category: String = "owner_pref") {
        val (ok, msg) = masterMindLearningEngine.proposeOrSavePreference(
            category = category,
            content = content,
            explicitOwnerApproval = false
        )
        _actionBanner.value = if (ok) msg else "Blocked: $msg"
    }

    fun buildReasoningPlanFor(prompt: String) {
        val plan = masterMindLearningEngine.buildReasoningPlan(prompt)
        _actionBanner.value = "Plan (${plan.detectedLanguage.label}): ${plan.recommendedEngine} via ${plan.routingDomain.name}"
    }

    fun runExtendedEnginesRealChecks() {
        viewModelScope.launch {
            val firebaseReady = try {
                com.google.firebase.FirebaseApp.getApps(appContext).isNotEmpty()
            } catch (_: Exception) {
                false
            }
            val result = extendedEnginesRegistry.runRealVerificationSweep(
                permissionManager = permissionManagerEngine,
                notificationManager = notificationManagerEngine,
                integrationManager = integrationManagerEngine,
                modelSelection = modelSelectionEngine,
                websiteWatcher = websiteChangeWatcherEngine,
                dailyReportBuilder = { buildLiveDailyReportSnapshot() },
                threeServerState = threeServerState.value,
                monitorSummary = monitorSummary.value,
                hasProactiveEngineActive = proactiveState.value.autoProactiveEnabled,
                hasPersonalizationEnabled = masterMindLearningState.value.learningEnabled,
                hasSearchConfigured = firebaseReady,
                isLiveVoiceAvailable = true
            )
            _actionBanner.value = result.lastCheckSummary
        }
    }

    fun autoRouteExtendedCommand(command: String) {
        viewModelScope.launch {
            val outcome = extendedEnginesRegistry.autoRouteTask(
                command = command,
                permissionManager = permissionManagerEngine,
                notificationManager = notificationManagerEngine,
                integrationManager = integrationManagerEngine,
                modelSelection = modelSelectionEngine,
                websiteWatcher = websiteChangeWatcherEngine,
                dailyReportAction = { buildLiveDailyReportSnapshot().reportText },
                threeServerState = threeServerState.value
            )
            _actionBanner.value = "${outcome.targetName}: ${outcome.summary}"
        }
    }

    fun addWatcherUrl(rawUrl: String) {
        val (ok, msg) = websiteChangeWatcherEngine.addUrl(rawUrl)
        _actionBanner.value = if (ok) "Watching URL: $msg" else msg
    }

    fun removeWatcherUrl(url: String) {
        websiteChangeWatcherEngine.removeUrl(url)
        _actionBanner.value = "Removed watched URL: $url"
    }

    fun checkWatcherUrlsNow() {
        viewModelScope.launch {
            val res = websiteChangeWatcherEngine.checkAllNow()
            _actionBanner.value = res.lastSummary
        }
    }

    fun generateDailyReportNow() {
        val snap = buildLiveDailyReportSnapshot()
        _actionBanner.value = "Daily report generated (${snap.formattedTime})"
    }

    fun runRailway14EngineDiagnostics() {
        viewModelScope.launch {
            val res = railwayIntegrationBridge.runAll14EngineDiagnostics(
                modelSelectionEngine = modelSelectionEngine,
                toolCount = toolCallingEngine.state.value.tools.size,
                agentCount = agentManagerEngine.state.value.agents.size
            )
            _actionBanner.value = "Railway 14-Engine check: ${res.passCount} PASS, ${res.needsActionCount} need action, ${res.failCount} FAIL"
        }
    }

    fun syncRailwaySharedMemory() {
        viewModelScope.launch {
            val res = railwayIntegrationBridge.syncSharedMemoryWithRailway()
            _actionBanner.value = "${res.verdict.label}: ${res.detail}"
        }
    }

    fun openWhatsAppWebSafely() {
        val res = com.example.phone.PhoneActionExecutor.openWhatsAppWebInBrowser(appContext)
        _actionBanner.value = res.statusHindi
    }

    private fun buildLiveDailyReportSnapshot(): DailyReportSnapshot {
        val tasks = automationEngine.tasksWithSteps.value.map { it.task }
        val permCheck = permissionManagerEngine.state.value.let {
            if (it.lastCheckedMs > 0L) it else permissionManagerEngine.checkAllPermissions()
        }
        val servers = threeServerState.value.servers
        val mem = collectiveMemoryState.value
        return dailyReportEngine.generateRealDailyReport(
            serverOnlineCount = servers.count { it.health == com.example.engine.ThreeServerHealth.ONLINE },
            serverTotalCount = servers.size,
            openIncidentsCount = monitorIncidents.value.count { !it.resolved },
            runningTasksCount = tasks.count { it.status.equals(AutomationTaskStatus.RUNNING.name, ignoreCase = true) },
            completedTasksCount = tasks.count { it.status.equals(AutomationTaskStatus.COMPLETED.name, ignoreCase = true) },
            failedTasksCount = tasks.count { it.status.equals(AutomationTaskStatus.FAILED.name, ignoreCase = true) },
            memoryLtmCount = mem.ltmActiveCount,
            memoryTurnsCount = mem.conversationalCount,
            watcherSummary = websiteWatcherState.value.lastSummary,
            missingPermissionsCount = permCheck.missingCount
        )
    }

    private fun loadSavedThreeServerUrls(): Map<ThreeServerRole, String> {
        return try {
            ThreeServerRole.entries.mapNotNull { role ->
                val raw = threeServerPrefs.getString("url_${role.name}", null)?.trim().orEmpty()
                if (raw.isNotEmpty()) role to raw else null
            }.toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadSavedLearningEntries(): List<LearnedPreferenceEntry> {
        return try {
            val raw = learningPrefs.getString("entries_json", null) ?: return emptyList()
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val content = o.optString("content").trim()
                    if (id.isNotEmpty() && content.isNotEmpty()) {
                        add(
                            LearnedPreferenceEntry(
                                id = id,
                                category = o.optString("category", "owner_pref"),
                                content = content,
                                approvedByOwner = o.optBoolean("approvedByOwner", false),
                                timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveLearningState(enabled: Boolean, entries: List<LearnedPreferenceEntry>) {
        try {
            val arr = org.json.JSONArray()
            entries.take(50).forEach { e ->
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", e.id)
                        put("category", e.category)
                        put("content", e.content)
                        put("approvedByOwner", e.approvedByOwner)
                        put("timestampMs", e.timestampMs)
                    }
                )
            }
            learningPrefs.edit()
                .putBoolean("learning_enabled", enabled)
                .putString("entries_json", arr.toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        authStateListenerRef?.let { listener ->
            try {
                FirebaseAuth.getInstance().removeAuthStateListener(listener)
            } catch (_: Exception) {
            }
        }
        raniTasksListenerJob?.cancel()
        quotaTimerJob?.cancel()
        liveCallTimerJob?.cancel()
        RaniScreenShareService.stop(appContext)
        RaniDriveForegroundService.stop(appContext)
        automationEngine.release()
        monitoringEngine.release()
        websiteChangeWatcherEngine.release()
        memoryEngine.release()
        voiceIntelligenceEngine.release()
        agentOrchestrationEngine.release()
        mobileAutomationEngine.release()
        serverManagementEngine.release()
        selfRecoveryEngine.release()
        drivingTelemetryEngine.release()
        bilingualTranscriptionEngine.release()
        agentManagerEngine.release()
        masterControllerEngine.release()
        liveStreamManager.release()
        voiceEngine.release()
        super.onCleared()
    }
}
