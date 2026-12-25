package com.example.engine

import com.example.data.AutomationStepEntity
import com.example.data.AutomationTaskEntity
import com.example.data.PersonalMemoryEntity
import com.example.data.RaniLanguage
import com.example.data.VoiceMessageEntity

enum class RaniEngineId(val displayName: String) {
    ORCHESTRATOR("1. Memory & Context Orchestrator"),
    AUTONOMOUS_AUTOMATION("2. Autonomous Automation Engine"),
    BACKGROUND_MONITOR("3. Background Monitoring Engine"),
    WAKE_WORD("4. Wake Word Engine"),
    MEMORY_ENGINE("5. Memory Engine"),
    VOICE_INTELLIGENCE("6. Voice Intelligence Engine"),
    AGENT_ORCHESTRATION("7. Agent Orchestration Engine"),
    MOBILE_AUTOMATION("8. Mobile Automation Engine"),
    SERVER_MANAGEMENT("9. Server Management Engine"),
    SELF_RECOVERY("10. Self Recovery Engine"),
    AGENT_MANAGER("11. Agent Manager Engine"),
    TOOL_CALLING("12. Tool Calling Engine"),
    MASTER_CONTROLLER("13. Master Controller Engine"),
    PIPECAT_PIPELINE("14. Pipecat Frame Pipeline"),
    VISION_AGENTS("15. Vision Agents Engine"),
    MASTRA_WORKFLOW("16. Mastra Workflow & Memory"),
    FEELINGS_ENGINE("17. Feelings & Empathy Engine"),
    PROACTIVE_ENGINE("18. Proactive Anticipation Engine"),
    AUTO_BUILDER("19. Auto Builder Engine"),
    CODE_AGENT("20. Code Agent Engine"),
    SECURITY_GUARD("21. Security Guard & Voice Lock"),
    CUSTOMER_FINDER("22. Customer-Finding Engine"),
    CUSTOMER_DEALING("23. Customer-Dealing Engine"),
    ROOM_VOICES("24. Room Voices Engine (50 users)"),
    ROOM_ADMIN("25. Room Admin & 24/7 Support"),
    VOICE_LIVE_STREAM("Voice & Live Stream Engine"),
    GEMINI_AI("Gemini AI Server"),
    GOOGLE_SEARCH("Live Google Search Engine"),
    IMAGE_STUDIO("Image & Layer Studio"),
    DOCS_COACH("Docs & Office Coach"),
    PHONE_ACTIONS("Phone, Maps & Reminders"),
    SECURITY_ENGINE("23. Security Engine")
}

enum class AutomationTaskStatus(val label: String) {
    PENDING("Pending"),
    SCHEDULED("Scheduled"),
    RUNNING("Running"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

enum class AutomationStepStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    RETRYING("Retrying"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

enum class EngineHealthLevel(val label: String) {
    HEALTHY("Healthy"),
    DEGRADED("Degraded"),
    DOWN("Down"),
    IDLE("Idle")
}

enum class IncidentSeverity(val label: String) {
    INFO("Info"),
    WARNING("Warning"),
    CRITICAL("Critical")
}

data class DelegationRecord(
    val id: String,
    val timestampMs: Long,
    val targetEngine: RaniEngineId,
    val instruction: String,
    val usedMemoriesCount: Int,
    val usedConversationTurns: Int,
    val outcomeSummary: String,
    val succeeded: Boolean
)

data class AutomationTaskWithSteps(
    val task: AutomationTaskEntity,
    val steps: List<AutomationStepEntity>
)

data class PlannedAutomationStep(
    val title: String,
    val targetEngine: RaniEngineId,
    val actionPayload: String
)

data class PlannedAutomationWorkflow(
    val title: String,
    val steps: List<PlannedAutomationStep>
)

data class ServerHealthSnapshot(
    val endpointHost: String,
    val reachable: Boolean,
    val latencyMs: Long,
    val lastCheckedMs: Long,
    val statusNote: String
)

data class EngineStatusSnapshot(
    val engineId: RaniEngineId,
    val health: EngineHealthLevel,
    val summary: String,
    val detail: String,
    val lastUpdatedMs: Long
)

data class SystemPerformanceSnapshot(
    val jvmUsedMb: Long,
    val jvmMaxMb: Long,
    val deviceAvailableRamMb: Long,
    val deviceTotalRamMb: Long,
    val lowMemory: Boolean,
    val cpuCores: Int,
    val sessionUptimeSeconds: Long,
    val capturedAtMs: Long
)

data class MonitorSummaryState(
    val isMonitoringActive: Boolean = true,
    val internetConnected: Boolean = true,
    val internetLabel: String = "Checking…",
    val internetBandwidthKbps: Int = 0,
    val isUnmeteredNetwork: Boolean = false,
    val serverHealth: ServerHealthSnapshot = ServerHealthSnapshot(
        endpointHost = "generativelanguage.googleapis.com",
        reachable = true,
        latencyMs = 0L,
        lastCheckedMs = 0L,
        statusNote = "Waiting for initial probe"
    ),
    val engineStatuses: List<EngineStatusSnapshot> = emptyList(),
    val systemPerformance: SystemPerformanceSnapshot = SystemPerformanceSnapshot(
        jvmUsedMb = 0L,
        jvmMaxMb = 0L,
        deviceAvailableRamMb = 0L,
        deviceTotalRamMb = 0L,
        lowMemory = false,
        cpuCores = 1,
        sessionUptimeSeconds = 0L,
        capturedAtMs = 0L
    ),
    val overallHealth: EngineHealthLevel = EngineHealthLevel.HEALTHY,
    val lastSweepAtMs: Long = 0L
)

// Engine 4: Wake Word Engine
data class WakeWordState(
    val enabled: Boolean = true,
    val standbyActive: Boolean = false,
    val sensitivityThreshold: Float = 0.045f,
    val customPhrases: List<String> = emptyList(),
    val triggerCount: Int = 0,
    val lastPhraseHeard: String = "",
    val lastTriggeredAtMs: Long = 0L,
    val currentMicRms: Float = 0f,
    val lastTestResult: String = ""
)

// Engine 5: Memory Engine
data class MemoryEngineState(
    val totalMemories: Int = 0,
    val totalConversations: Int = 0,
    val categoryCounts: Map<String, Int> = emptyMap(),
    val searchQuery: String = "",
    val matchedMemories: List<PersonalMemoryEntity> = emptyList(),
    val matchedMessages: List<VoiceMessageEntity> = emptyList(),
    val isExtracting: Boolean = false,
    val lastExtractionStatus: String = ""
)

// Engine 6: Voice Intelligence Engine
data class ConversationIntelligenceReport(
    val detectedLanguagesSummary: String,
    val userMoodAndTone: String,
    val activeTopics: String,
    val recommendedResponseStyle: String,
    val suggestedFollowUp: String,
    val analyzedAtMs: Long = System.currentTimeMillis()
)

data class VoiceIntelligenceState(
    val speechRate: Float = 1.02f,
    val pitch: Float = 1.04f,
    val primaryLanguage: RaniLanguage = RaniLanguage.ENGLISH,
    val autoLanguageSwitch: Boolean = true,
    val liveTranslateEnabled: Boolean = false,
    val liveTranslateTarget: String = "English",
    val isAnalyzing: Boolean = false,
    val lastReport: ConversationIntelligenceReport? = null,
    val errorNote: String? = null
)

// Engine 7: Agent Orchestration Engine (Controlling the 6 Creator Agents)
enum class CreatorAgentRole(val number: Int, val title: String, val subtitle: String) {
    RESEARCHER(1, "Researcher", "Viral Topics"),
    COMPETITOR(2, "Competitor", "Daily Intel"),
    VIDEO_MAKER(3, "Video Maker", "Script & Avatar"),
    VIDEO_EDITING(4, "Video Editing", "Music & Captions"),
    APPROVAL(5, "Approval", "Quality Gate"),
    AUTO_UPLOAD(6, "Auto Upload", "SEO & Share")
}

data class CreatorAgentStatusItem(
    val role: CreatorAgentRole,
    val statusLabel: String,
    val detail: String,
    val isRunning: Boolean = false
)

data class AgentOrchestrationState(
    val isPipelineRunning: Boolean = false,
    val currentStageLabel: String = "Idle — ready to orchestrate all 6 agents",
    val autoApprovePipeline: Boolean = false,
    val agentStatuses: List<CreatorAgentStatusItem> = CreatorAgentRole.entries.map {
        CreatorAgentStatusItem(role = it, statusLabel = "Ready", detail = it.subtitle)
    },
    val pipelineLogs: List<String> = emptyList(),
    val lastCompletedAtMs: Long = 0L
)

// Engine 8: Mobile Automation Engine
data class DeviceRuntimeSnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val mediaVolumePercent: Int = 50,
    val flashlightOn: Boolean = false,
    val networkLabel: String = "Checking…",
    val unreadWhatsAppCount: Int = 0,
    val capturedAtMs: Long = 0L
)

data class PhoneMacroLog(
    val id: String,
    val routineName: String,
    val stepsSummary: String,
    val succeeded: Boolean,
    val timestampMs: Long
)

data class MobileAutomationState(
    val deviceSnapshot: DeviceRuntimeSnapshot = DeviceRuntimeSnapshot(),
    val isRunningRoutine: Boolean = false,
    val activeRoutineName: String = "",
    val logs: List<PhoneMacroLog> = emptyList()
)

// Engine 9: Server Management Engine
data class ServerEndpointProbe(
    val label: String,
    val host: String,
    val port: Int,
    val reachable: Boolean,
    val latencyMs: Long,
    val note: String,
    val checkedAtMs: Long
)

data class ServerManagementState(
    val activeTextModel: String = "gemini-3.5-flash-lite",
    val fallbackTextModel: String = "gemini-3.5-flash-lite",
    val activeLiveModel: String = "gemini-3.1-flash-live-preview",
    val fallbackLiveModel: String = "gemini-3.1-flash-live-preview",
    val forceFallbackMode: Boolean = false,
    val hasSessionResumptionToken: Boolean = false,
    val backendBaseUrl: String = "https://muhammad-azam-production.up.railway.app",
    val secondaryBaseUrl: String = "https://muhammad-azam.fly.dev",
    val activeBackendRole: String = "primary",
    val freeUsageRemainingPct: Double = 100.0,
    val quotaExhausted: Boolean = false,
    val failoverStatusNote: String = "Bari Rani (Railway) primary • Backup: Fly.io",
    val serverMonitorState: String = "sleeping",
    val sleepingEnginesCount: Int = 20,
    val lastEngineRunAnswer: String = "",
    val pendingRemoteApprovalId: String = "",
    val pendingRemoteApprovalAction: String = "",
    val requestTimeoutMs: Int = 5_000,
    val autoHealthCheckEnabled: Boolean = true,
    val healthStatusLabel: String = "Not checked",
    val healthHttpCode: Int = 0,
    val backendLatencyMs: Long = 0L,
    val backendVersion: String = "",
    val tokenRouteStatus: String = "Ready",
    val isSyncingConfig: Boolean = false,
    val endpoints: List<ServerEndpointProbe> = emptyList(),
    val isProbing: Boolean = false,
    val lastActionNote: String = "Ready",
    val lastProbeAtMs: Long = 0L
)

// Engine 10: Self Recovery Engine
data class RecoveryActionRecord(
    val id: String,
    val timestampMs: Long,
    val faultDetected: String,
    val recoveryPlaybook: String,
    val actionTaken: String,
    val succeeded: Boolean
)

data class SelfRecoveryState(
    val autoRecoveryEnabled: Boolean = true,
    val isRecovering: Boolean = false,
    val totalHealsAttempted: Int = 0,
    val totalHealsSucceeded: Int = 0,
    val lastHealSummary: String = "Standing by — watching all engines",
    val lastSweepAtMs: Long = 0L,
    val history: List<RecoveryActionRecord> = emptyList()
)

// Engine 11: Agent Manager Engine
enum class ManagedAgentCategory(val label: String) {
    CREATOR("Creator"),
    ASSISTANT("Assistant"),
    AUTOMATION("Automation"),
    TELEMETRY("Telemetry")
}

enum class ManagedAgentPriority(val label: String) {
    HIGH("High"),
    NORMAL("Normal"),
    LOW("Low")
}

enum class ManagedAgentStatus(val label: String) {
    IDLE("Idle"),
    RUNNING("Running"),
    PAUSED("Paused"),
    ERROR("Error")
}

data class ManagedAgentProfile(
    val id: String,
    val name: String,
    val roleTitle: String,
    val category: ManagedAgentCategory,
    val status: ManagedAgentStatus = ManagedAgentStatus.IDLE,
    val priority: ManagedAgentPriority = ManagedAgentPriority.NORMAL,
    val enabled: Boolean = true,
    val tasksCompleted: Int = 0,
    val tasksFailed: Int = 0,
    val lastRunSummary: String = "Ready",
    val lastActiveMs: Long = 0L
)

data class AgentDispatchLog(
    val id: String,
    val agentId: String,
    val agentName: String,
    val taskPrompt: String,
    val outcome: String,
    val succeeded: Boolean,
    val durationMs: Long,
    val timestampMs: Long
)

data class AgentManagerState(
    val agents: List<ManagedAgentProfile> = emptyList(),
    val maxConcurrentAgents: Int = 4,
    val activeCount: Int = 0,
    val pausedCount: Int = 0,
    val totalDispatched: Int = 0,
    val totalSucceeded: Int = 0,
    val totalFailed: Int = 0,
    val isDispatching: Boolean = false,
    val autoOnDemandIsolation: Boolean = false,
    val activeAgentId: String? = null,
    val lastPolicyNote: String = "All managed agents online",
    val logs: List<AgentDispatchLog> = emptyList()
)

// Engine 12: Tool Calling Engine
enum class RaniToolCategory(val label: String) {
    AI_SEARCH("AI & Search"),
    PHONE_SYSTEM("Phone & System"),
    MEDIA_DOCS("Media & Docs"),
    DRIVING("Driving & Maps"),
    ENGINES_AGENTS("Engines & Agents")
}

data class RaniToolDefinition(
    val name: String,
    val displayName: String,
    val category: RaniToolCategory,
    val description: String,
    val parametersHint: String,
    val requiresSafeModeCheck: Boolean = false,
    val enabled: Boolean = true,
    val invocationCount: Int = 0,
    val failureCount: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastInvokedMs: Long = 0L
)

data class ToolExecutionRecord(
    val id: String,
    val toolName: String,
    val source: String,
    val argumentsSummary: String,
    val resultSummary: String,
    val succeeded: Boolean,
    val blockedByGuard: Boolean = false,
    val latencyMs: Long = 0L,
    val timestampMs: Long = 0L
)

data class ToolCallingState(
    val tools: List<RaniToolDefinition> = emptyList(),
    val totalCalls: Int = 0,
    val totalFailures: Int = 0,
    val totalBlocked: Int = 0,
    val avgLatencyMs: Long = 0L,
    val safeGuardEnabled: Boolean = false,
    val autoOnDemandMode: Boolean = false,
    val activeToolName: String? = null,
    val isExecuting: Boolean = false,
    val lastExecutionNote: String = "Tool registry initialized",
    val executionLogs: List<ToolExecutionRecord> = emptyList()
)

// Engine 13: Master Controller Engine
enum class MasterOperatingMode(val label: String, val subtitle: String) {
    BALANCED("Balanced", "Smart coordination across all engines and tools"),
    ON_DEMAND_AUTO("On-Demand Auto", "Only the triggered Gemini tool or agent runs; all others stay off"),
    AUTONOMOUS("Autonomous", "Full auto-dispatch and continuous workflows"),
    SAFE_MANUAL("Safe Manual", "Requires guard clearance for sensitive phone tools"),
    PERFORMANCE_BOOST("Performance", "Maximum agent concurrency and priority"),
    ECO_STANDBY("Eco Standby", "Pauses low-priority agents to conserve battery")
}

data class MasterDirectiveRecord(
    val id: String,
    val directiveText: String,
    val modeAtExecution: MasterOperatingMode,
    val routedTarget: String,
    val outcomeSummary: String,
    val succeeded: Boolean,
    val timestampMs: Long
)

data class MasterControllerState(
    val operatingMode: MasterOperatingMode = MasterOperatingMode.BALANCED,
    val emergencyKillSwitch: Boolean = false,
    val autoOnDemandEnabled: Boolean = false,
    val bikeRideModeActive: Boolean = false,
    val systemReadinessScore: Int = 100,
    val activeEnginesCount: Int = 25,
    val totalEnginesCount: Int = 25,
    val managedAgentsActive: Int = 12,
    val toolsRegisteredCount: Int = 0,
    val toolsTotalCalls: Int = 0,
    val isProcessingDirective: Boolean = false,
    val lastDirectiveSummary: String = "Master Controller standing by — all 25 engines coordinated",
    val directiveHistory: List<MasterDirectiveRecord> = emptyList()
)

// Engine 14: Pipecat Frame Pipeline Engine
enum class PipecatProcessorStage(val label: String) {
    TRANSPORT_IN("Audio / Video Transport In"),
    VAD_GATE("VAD & Silence Gate"),
    STT_TRANSCRIPTION("Multilingual STT Processor"),
    LLM_CONTEXT("Gemini Context & Tool Frame"),
    TTS_OUTPUT("Natural Speech Synthesis"),
    BARGE_IN_FILTER("Interruption / Barge-In Filter")
}

data class PipecatProcessorNode(
    val id: String,
    val name: String,
    val stage: PipecatProcessorStage,
    val enabled: Boolean = true,
    val latencyBudgetMs: Long = 40L,
    val framesProcessed: Long = 0L,
    val lastNote: String = "Ready"
)

data class PipecatFrameLog(
    val id: String,
    val frameType: String,
    val processorName: String,
    val summary: String,
    val latencyMs: Long,
    val timestampMs: Long
)

data class PipecatPipelineState(
    val pipelineRunning: Boolean = false,
    val transportLabel: String = "Standby",
    val transportProtocol: String = "WebSocket PCM 16kHz / 24kHz",
    val bargeInEnabled: Boolean = true,
    val vadSpeaking: Boolean = false,
    val assistantSpeaking: Boolean = false,
    val targetPipelineLatencyMs: Long = 180L,
    val observedTurnLatencyMs: Long = 0L,
    val totalFramesRouted: Long = 0L,
    val interruptionCount: Int = 0,
    val reconnectCount: Int = 0,
    val isRunningTrace: Boolean = false,
    val lastTraceSummary: String = "Pipecat frame pipeline ready",
    val processors: List<PipecatProcessorNode> = emptyList(),
    val recentFrames: List<PipecatFrameLog> = emptyList()
)

// Engine 15: Vision Agents Engine
enum class VisionAgentRole(val title: String, val subtitle: String) {
    SCENE_WATCHER("Scene Watcher", "Live camera environment & safety"),
    OBJECT_INSPECTOR("Object Inspector", "Products, labels, QR & details"),
    SCREEN_COPILOT("Screen Copilot", "Live UI & on-screen assistance"),
    DOC_VISUAL_COACH("Visual Doc Coach", "Pages, forms & step guidance")
}

data class VisionAgentProfile(
    val id: String,
    val role: VisionAgentRole,
    val enabled: Boolean = false,
    val activeNow: Boolean = false,
    val inspectionsCount: Int = 0,
    val lastInsight: String = "Waiting for visual frame",
    val lastUpdatedMs: Long = 0L
)

data class VisionObservationLog(
    val id: String,
    val agentTitle: String,
    val sourceLabel: String,
    val insight: String,
    val latencyMs: Long,
    val timestampMs: Long
)

data class VisionAgentsState(
    val agents: List<VisionAgentProfile> = emptyList(),
    val cameraStreamOnline: Boolean = false,
    val screenShareOnline: Boolean = false,
    val proactiveWatching: Boolean = false,
    val isInspecting: Boolean = false,
    val activeAgentId: String? = null,
    val totalInspections: Int = 0,
    val lastVisionSummary: String = "Vision Agents idle — turn on Camera, Screen Share, or trigger an inspection",
    val observations: List<VisionObservationLog> = emptyList()
)

// Engine 16: Mastra Workflow & Memory Network Engine
enum class MastraStepState(val label: String) {
    IDLE("Pending"),
    RUNNING("Running"),
    COMPLETED("Done"),
    FAILED("Failed")
}

data class MastraWorkflowStep(
    val id: String,
    val title: String,
    val targetCapability: String,
    val state: MastraStepState = MastraStepState.IDLE,
    val outputPreview: String = ""
)

data class MastraWorkflowDefinition(
    val id: String,
    val name: String,
    val description: String,
    val memoryThreadId: String,
    val evalScore: Int = 100,
    val lastRunMs: Long = 0L,
    val steps: List<MastraWorkflowStep>
)

data class MastraExecutionTrace(
    val id: String,
    val workflowName: String,
    val memoryThreadId: String,
    val evalScore: Int,
    val totalSteps: Int,
    val completedSteps: Int,
    val summary: String,
    val succeeded: Boolean,
    val durationMs: Long,
    val timestampMs: Long
)

data class MastraWorkflowState(
    val workflows: List<MastraWorkflowDefinition> = emptyList(),
    val isExecuting: Boolean = false,
    val activeWorkflowId: String? = null,
    val activeThreadMemoryCount: Int = 0,
    val avgEvalScore: Int = 100,
    val totalRuns: Int = 0,
    val lastRunSummary: String = "Mastra declarative workflow graph standing by",
    val traces: List<MastraExecutionTrace> = emptyList()
)

// Engine 17: Feelings & Empathy Engine
enum class RaniEmotionState(val label: String, val badge: String) {
    CALM("Calm & Grounded", "Calm"),
    CARING("Warm & Caring", "Caring"),
    EMPATHETIC("Deeply Empathetic", "Empathetic"),
    EXCITED("Upbeat & Inspired", "Upbeat"),
    FOCUSED("Focused & Sharp", "Focused"),
    PROTECTIVE("Protective & Alert", "Protective")
}

enum class UserMoodCategory(val label: String, val replyStyleGuidance: String) {
    HAPPY("Happy", "Cheerful, warm, brief celebration without overdoing it."),
    TIRED("Tired", "Gentle, warm, soft-spoken and effortless to follow."),
    ANGRY("Angry", "Steady, calm, patient, respectful 'Yes sir' tone."),
    SAD("Sad", "Gentle, warm, comforting and supportive without pretending to be human."),
    STRESSED("Stressed", "Steady, patient, reassuring and clear next steps."),
    IN_A_HURRY("In a Hurry", "Short, calm, direct and to-the-point."),
    DRIVING_FOCUSED("Driving & Focused", "Short, calm, crisp hands-free delivery only."),
    NEUTRAL("Steady / Neutral", "Balanced, polite 'Yes sir' clarity.")
}

data class FeelingSnapshotLog(
    val id: String,
    val userInputSample: String,
    val detectedUserMood: String,
    val moodCategory: UserMoodCategory = UserMoodCategory.NEUTRAL,
    val raniEmotion: RaniEmotionState,
    val empathyCue: String,
    val timestampMs: Long
)

data class FeelingsEngineState(
    val enabled: Boolean = false, // Asleep by default until Master wakes or user turns ON
    val userVoiceOnly: Boolean = true,
    val currentEmotion: RaniEmotionState = RaniEmotionState.CARING,
    val detectedMoodCategory: UserMoodCategory = UserMoodCategory.NEUTRAL,
    val detectedUserMood: String = "Neutral / Steady",
    val empathyLevelPercent: Int = 88,
    val warmthPercent: Int = 85,
    val energyPercent: Int = 72,
    val adaptiveVoiceToneCue: String = "Polite 'Yes sir' clarity — asleep until triggered or turned on",
    val adaptiveVoiceEnabled: Boolean = true,
    val isSensingDeepMood: Boolean = false,
    val totalMoodShifts: Int = 0,
    val moodLogCount: Int = 0,
    val recentSnapshots: List<FeelingSnapshotLog> = emptyList()
)

// Engine 18: Proactive Anticipation Engine
enum class ProactivePriority(val label: String) {
    HIGH("Urgent"),
    MEDIUM("Normal"),
    LOW("Tip")
}

data class ProactiveSpokenRecord(
    val id: String,
    val title: String,
    val spokenText: String,
    val urgentCall: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ProactiveSuggestion(
    val id: String,
    val title: String,
    val rationale: String,
    val suggestedActionLabel: String,
    val actionTargetTool: String,
    val actionPayload: String,
    val priority: ProactivePriority = ProactivePriority.MEDIUM,
    val requiresUrgentCall: Boolean = false,
    val bypassesQuietHours: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val status: String = "Pending" // Pending, Executed, Dismissed
)

data class ProactiveEngineState(
    val autoProactiveEnabled: Boolean = false, // Asleep by default (server crash & security alerts stay on auto)
    val isEvaluating: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val maxPerHour: Int = 3,
    val spokenThisHour: Int = 0,
    val urgentCallPending: Boolean = false,
    val urgentCallReason: String = "",
    val urgentRetryAttempts: Int = 0,
    val contextSummary: String = "Asleep by default (urgent server crash & security alerts active)",
    val suggestions: List<ProactiveSuggestion> = emptyList(),
    val spokenTodayLogs: List<ProactiveSpokenRecord> = emptyList(),
    val totalTriggered: Int = 0,
    val totalAccepted: Int = 0,
    val lastEvaluatedAtMs: Long = 0L
)

// Engine 19: Auto Builder Engine
enum class AutoBuildTargetKind(val label: String, val subtitle: String) {
    WEBSITE_PORTAL("Website & Server Portal", "Web pages, panels, routes & setup checklist"),
    ANDROID_FEATURE("Android Compose Feature", "ViewModel, State, Screen & Tests"),
    AUTOMATION_BLUEPRINT("Autonomous Workflow", "Mastra, Screen Agent & Phone Control steps"),
    API_BACKEND("Backend API & Schema", "Endpoints, models & security rules"),
    CREATOR_LAUNCH_PACK("Creator Launch Pack", "Hooks, scripts, visual plan & SEO")
}

data class AutoBuildTaskItem(
    val id: String,
    val title: String,
    val helperEngine: String,
    val completed: Boolean = false,
    val note: String = ""
)

data class AutoBuildArtifact(
    val id: String,
    val title: String,
    val targetKind: AutoBuildTargetKind,
    val goal: String,
    val architectureSummary: String,
    val generatedSpecOrCode: String,
    val verificationChecklist: List<String>,
    val honestHelpNote: String = "",
    val qualityScore: Int,
    val durationMs: Long,
    val timestampMs: Long
)

data class AutoBuilderState(
    val selectedKind: AutoBuildTargetKind = AutoBuildTargetKind.WEBSITE_PORTAL,
    val isBuilding: Boolean = false,
    val stopRequested: Boolean = false,
    val awaitingBigActionApproval: Boolean = false,
    val pendingGoal: String = "",
    val pendingKind: AutoBuildTargetKind = AutoBuildTargetKind.WEBSITE_PORTAL,
    val proposedPlan: List<String> = emptyList(),
    val tasks: List<AutoBuildTaskItem> = emptyList(),
    val activeStageLabel: String = "Asleep — ready to plan & build on command",
    val honestReportNote: String = "",
    val totalBuildsCompleted: Int = 0,
    val artifacts: List<AutoBuildArtifact> = emptyList(),
    val lastError: String? = null
)

// Engine 20: Code Agent Engine
enum class CodeAgentMode(val label: String) {
    GENERATE("Generate Code"),
    REVIEW_FIX("Find & Fix Bugs"),
    REFACTOR("Clean Refactor"),
    WRITE_TESTS("Write Unit Tests"),
    EXPLAIN("Explain Logic")
}

data class FoundProblemItem(
    val id: String,
    val source: String,
    val title: String,
    val simpleSummary: String,
    val severity: String,
    val detectedAtMs: Long = System.currentTimeMillis()
)

data class CodeFixProposal(
    val id: String,
    val problemId: String,
    val title: String,
    val whatWasWrong: String,
    val whatChanged: String,
    val codePatch: String,
    val approved: Boolean = false,
    val appliedAtMs: Long = 0L
)

data class CodeBackupSnapshot(
    val id: String,
    val label: String,
    val snapshotSummary: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class CodeTaskRecord(
    val id: String,
    val mode: CodeAgentMode,
    val languageLabel: String,
    val prompt: String,
    val summary: String,
    val codeOutput: String,
    val diagnostics: List<String>,
    val succeeded: Boolean,
    val durationMs: Long,
    val timestampMs: Long
)

data class CodeAgentState(
    val selectedMode: CodeAgentMode = CodeAgentMode.REVIEW_FIX,
    val selectedLanguage: String = "Kotlin / Jetpack Compose",
    val isRunning: Boolean = false,
    val runningVersionTag: String = "v1.0-live",
    val preparedVersionTag: String = "",
    val lastCodeAuditSummary: String = "Not scanned yet — tap Scan App Code & Logs",
    val scannedComponentsCount: Int = 0,
    val activeStatus: String = "Asleep — ready to inspect logs, prepare fixes & keep backups",
    val foundProblems: List<FoundProblemItem> = emptyList(),
    val fixesReady: List<CodeFixProposal> = emptyList(),
    val backups: List<CodeBackupSnapshot> = emptyList(),
    val totalTasksCompleted: Int = 0,
    val records: List<CodeTaskRecord> = emptyList(),
    val lastError: String? = null
)

// Unified Big Action Approval Gate & Tools 5..13 Suite Models
data class PendingBigActionApproval(
    val id: String,
    val actionName: String,
    val title: String,
    val description: String,
    val payload: String,
    val targetArg: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ReplyDraftItem(
    val id: String,
    val recipient: String,
    val incomingMessage: String,
    val draftedReply: String,
    val styleNote: String,
    val status: String = "Awaiting Approval", // Awaiting Approval, Sent, Cancelled
    val createdAtMs: Long = System.currentTimeMillis()
)

data class FollowUpPromiseItem(
    val id: String,
    val personName: String,
    val promiseText: String,
    val dueLabel: String,
    val dueAtMs: Long,
    val completed: Boolean = false
)

data class CallScreeningLog(
    val id: String,
    val callerLabel: String,
    val reason: String,
    val recommendation: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class MaintenanceReminderItem(
    val id: String,
    val vehicleLabel: String,
    val taskTitle: String,
    val intervalKm: Int,
    val dueAtKm: Double,
    val completed: Boolean = false
)

data class VoiceNoteItem(
    val id: String,
    val title: String,
    val transcript: String,
    val languageLabel: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DailyAccountEntry(
    val id: String,
    val title: String,
    val amount: Double,
    val isIncome: Boolean,
    val category: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AssistantToolsSuiteState(
    val lastMorningBrief: String = "Morning Brief asleep — ask Rani or tap Run Morning Brief.",
    val morningBriefAtMs: Long = 0L,
    val drivingVoiceActive: Boolean = false,
    val lastDrivingAnnouncement: String = "No incoming driving alerts yet.",
    val replyDrafts: List<ReplyDraftItem> = emptyList(),
    val followUpPromises: List<FollowUpPromiseItem> = emptyList(),
    val callScreenLogs: List<CallScreeningLog> = emptyList(),
    val liveTranslateEnabled: Boolean = false,
    val liveTranslateSource: String = "Urdu",
    val liveTranslateTarget: String = "English",
    val liveTranslateDrivingMode: Boolean = false,
    val liveTranslateModelLabel: String = "Gemini 4 Live Translate",
    val lastSpeechTranslation: String = "",
    val maintenanceReminders: List<MaintenanceReminderItem> = emptyList(),
    val voiceNotes: List<VoiceNoteItem> = emptyList(),
    val dailyAccounts: List<DailyAccountEntry> = emptyList()
)

