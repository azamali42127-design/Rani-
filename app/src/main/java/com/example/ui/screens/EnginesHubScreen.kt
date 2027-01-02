package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MonitorIncidentEntity
import com.example.data.RaniLanguage
import com.example.engine.AgentManagerState
import com.example.engine.AgentOrchestrationState
import com.example.engine.AssistantToolsSuiteState
import com.example.engine.AutomationStepStatus
import com.example.engine.AutomationTaskStatus
import com.example.engine.AutomationTaskWithSteps
import com.example.engine.AutoBuildArtifact
import com.example.engine.AutoBuildTargetKind
import com.example.engine.AutoBuilderState
import com.example.engine.CodeAgentMode
import com.example.engine.CodeAgentState
import com.example.engine.CodeTaskRecord
import com.example.engine.DelegationRecord
import com.example.engine.EngineHealthLevel
import com.example.engine.FeelingsEngineState
import com.example.engine.IncidentSeverity
import com.example.engine.ManagedAgentPriority
import com.example.engine.MasterControllerState
import com.example.engine.MasterOperatingMode
import com.example.engine.MastraWorkflowState
import com.example.engine.MemoryEngineState
import com.example.engine.MobileAutomationState
import com.example.engine.MonitorSummaryState
import com.example.engine.PendingBigActionApproval
import com.example.engine.PipecatPipelineState
import com.example.engine.ProactiveEngineState
import com.example.engine.ProactiveSuggestion
import com.example.engine.RaniEmotionState
import com.example.engine.RaniEngineId
import com.example.engine.RaniOrchestratorEngine
import com.example.engine.RaniToolCategory
import com.example.engine.ReplyDraftItem
import com.example.engine.SelfRecoveryState
import com.example.engine.ServerManagementState
import com.example.engine.ToolCallingState
import com.example.engine.VisionAgentsState
import com.example.engine.VoiceIntelligenceState
import com.example.engine.WakeWordState
import com.example.ai.QuotaCooldownState
import com.example.engine.EngineDiagnosticReport
import com.example.engine.EngineErrorAdvisor
import com.example.ui.components.EngineDiagnosticCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SaffronGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AUTOMATION_PRESETS = listOf(
    "Morning Weather & News + Save Summary" to 1440L,
    "Check AI Server, Internet & RAM Health" to 0L,
    "Research Trending AI Tools & Set Reminder" to 60L
)

@Composable
fun EnginesHubScreen(
    selectedEngineTab: Int,
    onSelectEngineTab: (Int) -> Unit,
    contextStats: RaniOrchestratorEngine.ContextUsageStats,
    delegationHistory: List<DelegationRecord>,
    automationTasks: List<AutomationTaskWithSteps>,
    isPlanningAutomation: Boolean,
    activeAutomationTaskId: Long?,
    schedulerEnabled: Boolean,
    monitorSummary: MonitorSummaryState,
    monitorIncidents: List<MonitorIncidentEntity>,
    wakeWordState: WakeWordState,
    memoryEngineState: MemoryEngineState,
    voiceIntelligenceState: VoiceIntelligenceState,
    agentOrchestrationState: AgentOrchestrationState,
    defaultNiche: String,
    mobileAutomationState: MobileAutomationState,
    serverManagementState: ServerManagementState,
    availableTextModels: List<String>,
    availableLiveModels: List<String>,
    selfRecoveryState: SelfRecoveryState,
    onDelegateTask: (RaniEngineId, String) -> Unit,
    onCreateAutomation: (goal: String, intervalMinutes: Long, delayMinutes: Long, runNow: Boolean) -> Unit,
    onRunOrRetryAutomation: (Long) -> Unit,
    onDeleteAutomation: (Long) -> Unit,
    onToggleScheduler: (Boolean) -> Unit,
    onSyncPhoneReminder: (Long, String) -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
    onRunDiagnosticsNow: () -> Unit,
    onClearIncidents: () -> Unit,
    onToggleWakeEnabled: (Boolean) -> Unit,
    onSetWakeStandby: (Boolean) -> Unit,
    onWakeSensitivityChange: (Float) -> Unit,
    onAddWakePhrase: (String) -> Unit,
    onRemoveWakePhrase: (String) -> Unit,
    onTestWakePhrase: (String) -> Unit,
    onWakeNow: () -> Unit,
    onMemorySearchChange: (String) -> Unit,
    onSaveEngineMemory: (String, String, String) -> Unit,
    onDeleteEngineMemory: (Long) -> Unit,
    onExtractMemoriesNow: () -> Unit,
    onVoiceRateChange: (Float) -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onSelectVoiceLanguage: (RaniLanguage) -> Unit,
    onToggleAutoLanguageSwitch: (Boolean) -> Unit,
    onTestVoiceSample: () -> Unit,
    onAnalyzeVoiceConversation: () -> Unit,
    onToggleAutoApprovePipeline: (Boolean) -> Unit,
    onRunFullSixAgentPipeline: (String) -> Unit,
    onOpenIndividualCreatorAgent: (Int) -> Unit,
    onRefreshMobileSnapshot: () -> Unit,
    onRunMobileRoutine: (String) -> Unit,
    onRunMobileQuickAction: (String, String) -> Unit,
    onSelectPrimaryTextModel: (String) -> Unit,
    onSelectPrimaryLiveModel: (String) -> Unit,
    onToggleServerFailover: (Boolean) -> Unit,
    onProbeAllServers: (String) -> Unit,
    onReconnectLiveServer: () -> Unit,
    onResetServerToken: () -> Unit,
    onSaveServerBackendConfig: (String, Int, Boolean, String) -> Unit = { _, _, _, _ -> },
    onSyncServerBackendConfig: () -> Unit = {},
    onVerifyServerTokenRoute: () -> Unit = {},
    onTestServerMonitor: () -> Unit = {},
    onRunRemoteEngineTask: (String) -> Unit = {},
    onConfirmRemoteBigAction: (Boolean) -> Unit = {},
    onSaveCustomLiveModels: (String, String) -> Unit = { _, _ -> },
    onRefreshLiveModels: () -> Unit = {},
    onToggleAutoRecovery: (Boolean) -> Unit,
    onRunSelfRecoveryNow: () -> Unit,
    agentManagerState: AgentManagerState,
    toolCallingState: ToolCallingState,
    masterControllerState: MasterControllerState,
    onSetAgentMaxConcurrency: (Int) -> Unit,
    onToggleManagedAgentEnabled: (String, Boolean) -> Unit,
    onSetManagedAgentPriority: (String, ManagedAgentPriority) -> Unit,
    onRestartManagedAgent: (String) -> Unit,
    onPauseAllManagedAgents: () -> Unit,
    onResumeAllManagedAgents: () -> Unit,
    onDispatchManagedAgentTask: (String, String) -> Unit,
    onToggleToolSafeGuard: (Boolean) -> Unit,
    onToggleToolAutoOnDemand: (Boolean) -> Unit,
    onToggleToolEnabled: (String, Boolean) -> Unit,
    onToggleToolCategoryEnabled: (RaniToolCategory, Boolean) -> Unit,
    onInvokeTool: (String, String) -> Unit,
    onRunGeminiToolPrompt: (String) -> Unit,
    onClearToolLogs: () -> Unit,
    onSelectMasterMode: (MasterOperatingMode) -> Unit,
    onToggleMasterAutoOnDemand: (Boolean) -> Unit,
    onToggleMasterBikeRideMode: (Boolean) -> Unit,
    onToggleMasterKillSwitch: (Boolean) -> Unit,
    onExecuteMasterDirective: (String) -> Unit,
    pipecatState: PipecatPipelineState,
    visionAgentsState: VisionAgentsState,
    mastraState: MastraWorkflowState,
    onTogglePipecatProcessor: (String, Boolean) -> Unit,
    onSetPipecatLatencyBudget: (Long) -> Unit,
    onRunPipecatTrace: () -> Unit,
    onTriggerPipecatBargeIn: () -> Unit,
    onToggleVisionAgent: (String, Boolean) -> Unit,
    onRunVisionInspection: (String, String) -> Unit,
    onOpenVisionCamera: () -> Unit,
    onRunMastraWorkflow: (String, String) -> Unit,
    feelingsState: FeelingsEngineState,
    proactiveState: ProactiveEngineState,
    autoBuilderState: AutoBuilderState,
    codeAgentState: CodeAgentState,
    codeSupportedLanguages: List<String>,
    onSelectRaniEmotion: (RaniEmotionState) -> Unit,
    onToggleFeelingsAdaptiveVoice: (Boolean) -> Unit,
    onSenseFeelingsDeep: (String) -> Unit,
    onToggleProactiveAuto: (Boolean) -> Unit,
    onEvaluateProactiveNow: () -> Unit,
    onExecuteProactiveSuggestion: (ProactiveSuggestion) -> Unit,
    onDismissProactiveSuggestion: (String) -> Unit,
    onSelectAutoBuildKind: (AutoBuildTargetKind) -> Unit,
    onRunAutoBuild: (String, AutoBuildTargetKind) -> Unit,
    onSaveAutoBuildToMemory: (AutoBuildArtifact) -> Unit,
    onSendAutoBuildToCodeAgent: (AutoBuildArtifact) -> Unit,
    onSelectCodeMode: (CodeAgentMode) -> Unit,
    onSelectCodeLanguage: (String) -> Unit,
    onRunCodeTask: (String, String, CodeAgentMode, String) -> Unit,
    onSaveCodeToMemory: (CodeTaskRecord) -> Unit,
    onToggleFeelingsEnabled: (Boolean) -> Unit = {},
    onUpdateProactivePolicy: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onAcknowledgeProactiveUrgent: () -> Unit = {},
    onStopAutoBuild: () -> Unit = {},
    onApprovePendingAutoBuild: () -> Unit = {},
    onDismissPendingAutoBuild: () -> Unit = {},
    onScanCodeLogs: () -> Unit = {},
    onApproveCodeFix: (String) -> Unit = {},
    onRollbackCodeBackup: (String) -> Unit = {},
    assistantToolsState: AssistantToolsSuiteState = AssistantToolsSuiteState(),
    pendingBigAction: PendingBigActionApproval? = null,
    totalDrivingDistanceKm: Double = 0.0,
    onConfirmBigAction: () -> Unit = {},
    onDismissBigAction: () -> Unit = {},
    onRunMorningBrief: (String) -> Unit = {},
    onDraftStyledReply: (String, String, String) -> Unit = { _, _, _ -> },
    onApproveSendReply: (ReplyDraftItem) -> Unit = {},
    onAddFollowUpPromise: (String, String, Int) -> Unit = { _, _, _ -> },
    onCompleteFollowUpPromise: (String) -> Unit = {},
    onDrivingVoiceAction: (String, String, String) -> Unit = { _, _, _ -> },
    onScreenUnknownCall: (String, String) -> Unit = { _, _ -> },
    onTranslateSpeechHiUrEn: (String, String) -> Unit = { _, _ -> },
    onAddCalendarReminder: (String, String) -> Unit = { _, _ -> },
    onAddMaintenanceReminder: (String, String, Int) -> Unit = { _, _, _ -> },
    onMarkMaintenanceDone: (String) -> Unit = {},
    onAddVoiceNote: (String, String) -> Unit = { _, _ -> },
    onAddDailyAccount: (String, Double, Boolean) -> Unit = { _, _, _ -> },
    onToggleLiveTranslate: (Boolean) -> Unit = {},
    onSelectTranslateSource: (String) -> Unit = {},
    onSelectTranslateTarget: (String) -> Unit = {},
    onSwapTranslateLanguages: () -> Unit = {},
    onTranslateHubSpeechNow: (String, String, String) -> Unit = { _, _, _ -> },
    onTriggerRaniTranslateVoice: () -> Unit = {},
    engineDiagnostics: Map<String, EngineDiagnosticReport> = emptyMap(),
    quotaCooldown: QuotaCooldownState? = null,
    onSendErrorToRani: (EngineDiagnosticReport) -> Unit = {},
    onClearEngineDiagnostic: (String) -> Unit = {},
    securityEngineContent: @Composable () -> Unit = {},
    autoRunContent: @Composable () -> Unit = {},
    systemIntelligenceContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        systemIntelligenceContent()
        autoRunContent()
        // Prominent shortcut so 23. Security Engine is immediately visible without horizontal scrolling
        FilterChip(
            selected = selectedEngineTab == 22,
            onClick = { onSelectEngineTab(22) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_open_security_engine_23"),
            label = {
                Text(
                    text = if (selectedEngineTab == 22) {
                        "23. Security Engine (Open)"
                    } else {
                        "Open 23. Security Engine"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = "Open 23rd Security Engine",
                    modifier = Modifier.size(18.dp)
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = Color(0xFF1A153E),
                labelColor = ElectricCyan,
                iconColor = ElectricCyan,
                selectedContainerColor = ElectricCyan,
                selectedLabelColor = MidnightIndigo,
                selectedLeadingIconColor = MidnightIndigo
            )
        )
        // Horizontal 23-Engine Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(
                Triple(0, "1. Orchestrator", Icons.Rounded.Hub),
                Triple(1, "2. Automation", Icons.Rounded.AutoAwesome),
                Triple(2, "3. Monitor", Icons.Rounded.MonitorHeart),
                Triple(3, "4. Wake Word", Icons.Rounded.Hearing),
                Triple(4, "5. Memory", Icons.Rounded.Psychology),
                Triple(5, "6. Voice AI", Icons.Rounded.GraphicEq),
                Triple(6, "7. 6-Agents", Icons.Rounded.Groups),
                Triple(7, "8. Mobile", Icons.Rounded.PhoneAndroid),
                Triple(8, "9. Server", Icons.Rounded.Dns),
                Triple(9, "10. Recovery", Icons.Rounded.HealthAndSafety),
                Triple(10, "11. Agent Mgr", Icons.Rounded.ManageAccounts),
                Triple(11, "12. Tool Call", Icons.Rounded.Build),
                Triple(12, "13. Master", Icons.Rounded.AdminPanelSettings),
                Triple(13, "14. Pipecat", Icons.Rounded.GraphicEq),
                Triple(14, "15. Vision Agents", Icons.Rounded.RemoveRedEye),
                Triple(15, "16. Mastra", Icons.Rounded.AccountTree),
                Triple(16, "17. Feelings", Icons.Rounded.Favorite),
                Triple(17, "18. Proactive", Icons.Rounded.Lightbulb),
                Triple(18, "19. Auto Builder", Icons.Rounded.Construction),
                Triple(19, "20. Code Agent", Icons.Rounded.Code),
                Triple(20, "21. Voice Tools", Icons.Rounded.AutoAwesome),
                Triple(21, "22. Translate", Icons.Rounded.Translate),
                Triple(22, "23. Security", Icons.Rounded.Security)
            )
            tabs.forEach { (idx, label, icon) ->
                FilterChip(
                    selected = selectedEngineTab == idx,
                    onClick = { onSelectEngineTab(idx) },
                    modifier = Modifier.testTag("core_engine_tab_$idx"),
                    label = { Text(label, fontWeight = FontWeight.SemiBold) },
                    leadingIcon = {
                        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = MidnightIndigo,
                        selectedLeadingIconColor = MidnightIndigo
                    )
                )
            }
        }

            val tabNames = listOf(
                "Orchestrator", "Automation", "Monitor", "Wake Word", "Memory",
                "Voice AI", "6-Agents", "Mobile", "Server", "Recovery",
                "Agent Mgr", "Tool Call", "Master", "Pipecat", "Vision Agents",
                "Mastra", "Feelings", "Proactive", "Auto Builder", "Code Agent",
                "Voice Tools", "Live Translate", "Security Engine"
            )
            val currentTabTitle = tabNames.getOrElse(selectedEngineTab) { "Engine" }
            val currentTabDiagnostic = EngineErrorAdvisor.findDiagnosticForTab(selectedEngineTab, engineDiagnostics)
            EngineDiagnosticCard(
                engineTitle = currentTabTitle,
                diagnostic = currentTabDiagnostic,
                quotaCooldown = quotaCooldown,
                onSendToRani = onSendErrorToRani,
                onClear = onClearEngineDiagnostic
            )

        when (selectedEngineTab) {
            0 -> OrchestratorPanel(
                contextStats = contextStats,
                delegationHistory = delegationHistory,
                onDelegateTask = onDelegateTask
            )
            1 -> AutonomousAutomationPanel(
                tasks = automationTasks,
                isPlanning = isPlanningAutomation,
                activeTaskId = activeAutomationTaskId,
                schedulerEnabled = schedulerEnabled,
                onCreateAutomation = onCreateAutomation,
                onRunOrRetry = onRunOrRetryAutomation,
                onDelete = onDeleteAutomation,
                onToggleScheduler = onToggleScheduler,
                onSyncPhoneReminder = onSyncPhoneReminder
            )
            2 -> BackgroundMonitoringPanel(
                summary = monitorSummary,
                incidents = monitorIncidents,
                onToggleMonitoring = onToggleMonitoring,
                onRunNow = onRunDiagnosticsNow,
                onClearIncidents = onClearIncidents
            )
            3 -> WakeWordEnginePanel(
                state = wakeWordState,
                onToggleEnabled = onToggleWakeEnabled,
                onSetStandby = onSetWakeStandby,
                onSensitivityChange = onWakeSensitivityChange,
                onAddCustomPhrase = onAddWakePhrase,
                onRemoveCustomPhrase = onRemoveWakePhrase,
                onTestPhrase = onTestWakePhrase,
                onWakeNow = onWakeNow
            )
            4 -> MemoryEnginePanel(
                state = memoryEngineState,
                onSearchQueryChange = onMemorySearchChange,
                onSaveMemory = onSaveEngineMemory,
                onDeleteMemory = onDeleteEngineMemory,
                onExtractFromConversation = onExtractMemoriesNow
            )
            5 -> VoiceIntelligencePanel(
                state = voiceIntelligenceState,
                onRateChange = onVoiceRateChange,
                onPitchChange = onVoicePitchChange,
                onSelectLanguage = onSelectVoiceLanguage,
                onToggleAutoSwitch = onToggleAutoLanguageSwitch,
                onTestVoiceSample = onTestVoiceSample,
                onAnalyzeConversation = onAnalyzeVoiceConversation
            )
            6 -> AgentOrchestrationPanel(
                state = agentOrchestrationState,
                defaultNiche = defaultNiche,
                onToggleAutoApprove = onToggleAutoApprovePipeline,
                onRunFullPipeline = onRunFullSixAgentPipeline,
                onOpenIndividualAgent = onOpenIndividualCreatorAgent
            )
            7 -> MobileAutomationPanel(
                state = mobileAutomationState,
                onRefreshSnapshot = onRefreshMobileSnapshot,
                onRunRoutine = onRunMobileRoutine,
                onQuickAction = onRunMobileQuickAction
            )
            8 -> ServerManagementPanel(
                state = serverManagementState,
                availableTextModels = availableTextModels,
                availableLiveModels = availableLiveModels,
                onSelectTextModel = onSelectPrimaryTextModel,
                onSelectLiveModel = onSelectPrimaryLiveModel,
                onToggleFailover = onToggleServerFailover,
                onProbeAll = onProbeAllServers,
                onReconnectLive = onReconnectLiveServer,
                onResetToken = onResetServerToken,
                onSaveBackendConfig = onSaveServerBackendConfig,
                onSyncBackendConfig = onSyncServerBackendConfig,
                onVerifyTokenRoute = onVerifyServerTokenRoute,
                onTestServerMonitor = onTestServerMonitor,
                onRunRemoteEngineTask = onRunRemoteEngineTask,
                onConfirmRemoteBigAction = onConfirmRemoteBigAction,
                onSaveCustomLiveModels = onSaveCustomLiveModels,
                onRefreshLiveModels = onRefreshLiveModels
            )
            9 -> SelfRecoveryPanel(
                state = selfRecoveryState,
                onToggleAutoRecovery = onToggleAutoRecovery,
                onRunRecoveryNow = onRunSelfRecoveryNow
            )
            10 -> AgentManagerPanel(
                state = agentManagerState,
                onSetMaxConcurrency = onSetAgentMaxConcurrency,
                onToggleAgentEnabled = onToggleManagedAgentEnabled,
                onSetAgentPriority = onSetManagedAgentPriority,
                onRestartAgent = onRestartManagedAgent,
                onPauseAll = onPauseAllManagedAgents,
                onResumeAll = onResumeAllManagedAgents,
                onDispatchAgentTask = onDispatchManagedAgentTask
            )
            11 -> ToolCallingPanel(
                state = toolCallingState,
                onToggleSafeGuard = onToggleToolSafeGuard,
                onToggleAutoOnDemand = onToggleToolAutoOnDemand,
                onToggleToolEnabled = onToggleToolEnabled,
                onToggleCategoryEnabled = onToggleToolCategoryEnabled,
                onInvokeTool = onInvokeTool,
                onRunGeminiToolPrompt = onRunGeminiToolPrompt,
                onClearLogs = onClearToolLogs
            )
            12 -> MasterControllerPanel(
                state = masterControllerState,
                onSelectMode = onSelectMasterMode,
                onToggleAutoOnDemand = onToggleMasterAutoOnDemand,
                onToggleBikeRideMode = onToggleMasterBikeRideMode,
                onToggleEmergencyKillSwitch = onToggleMasterKillSwitch,
                onExecuteDirective = onExecuteMasterDirective
            )
            13 -> PipecatPipelinePanel(
                state = pipecatState,
                onToggleProcessor = onTogglePipecatProcessor,
                onSetLatencyBudget = onSetPipecatLatencyBudget,
                onRunTrace = onRunPipecatTrace,
                onTriggerBargeIn = onTriggerPipecatBargeIn
            )
            14 -> VisionAgentsPanel(
                state = visionAgentsState,
                onToggleAgent = onToggleVisionAgent,
                onRunInspection = onRunVisionInspection,
                onOpenCameraScreen = onOpenVisionCamera
            )
            15 -> MastraWorkflowPanel(
                state = mastraState,
                onRunWorkflow = onRunMastraWorkflow
            )
            16 -> FeelingsEnginePanel(
                state = feelingsState,
                onSelectEmotion = onSelectRaniEmotion,
                onToggleAdaptiveVoice = onToggleFeelingsAdaptiveVoice,
                onSenseDeepMood = onSenseFeelingsDeep,
                onToggleEnabled = onToggleFeelingsEnabled
            )
            17 -> ProactiveEnginePanel(
                state = proactiveState,
                onToggleAutoProactive = onToggleProactiveAuto,
                onEvaluateNow = onEvaluateProactiveNow,
                onExecuteSuggestion = onExecuteProactiveSuggestion,
                onDismissSuggestion = onDismissProactiveSuggestion,
                onUpdatePolicy = onUpdateProactivePolicy,
                onAcknowledgeUrgent = onAcknowledgeProactiveUrgent
            )
            18 -> AutoBuilderPanel(
                state = autoBuilderState,
                onSelectKind = onSelectAutoBuildKind,
                onRunBuild = onRunAutoBuild,
                onSaveToMemory = onSaveAutoBuildToMemory,
                onSendToCodeAgent = onSendAutoBuildToCodeAgent,
                onStopBuild = onStopAutoBuild,
                onApprovePendingBuild = onApprovePendingAutoBuild,
                onDismissPendingBuild = onDismissPendingAutoBuild
            )
            19 -> CodeAgentPanel(
                state = codeAgentState,
                supportedLanguages = codeSupportedLanguages,
                onSelectMode = onSelectCodeMode,
                onSelectLanguage = onSelectCodeLanguage,
                onRunTask = onRunCodeTask,
                onSaveToMemory = onSaveCodeToMemory,
                onScanLogs = onScanCodeLogs,
                onApproveFix = onApproveCodeFix,
                onRollbackBackup = onRollbackCodeBackup
            )
            20 -> AssistantToolsPanel(
                state = assistantToolsState,
                pendingBigAction = pendingBigAction,
                totalDrivingDistanceKm = totalDrivingDistanceKm,
                onConfirmBigAction = onConfirmBigAction,
                onDismissBigAction = onDismissBigAction,
                onRunMorningBrief = onRunMorningBrief,
                onDraftStyledReply = onDraftStyledReply,
                onApproveSendReply = onApproveSendReply,
                onAddFollowUpPromise = onAddFollowUpPromise,
                onCompleteFollowUpPromise = onCompleteFollowUpPromise,
                onDrivingVoiceAction = onDrivingVoiceAction,
                onScreenUnknownCall = onScreenUnknownCall,
                onTranslateSpeechHiUrEn = onTranslateSpeechHiUrEn,
                onAddCalendarReminder = onAddCalendarReminder,
                onAddMaintenanceReminder = onAddMaintenanceReminder,
                onMarkMaintenanceDone = onMarkMaintenanceDone,
                onAddVoiceNote = onAddVoiceNote,
                onAddDailyAccount = onAddDailyAccount
            )
            22 -> securityEngineContent()
            else -> LiveTranslationHubPanel(
                state = assistantToolsState,
                onToggleEnabled = onToggleLiveTranslate,
                onSelectSourceLanguage = onSelectTranslateSource,
                onSelectTargetLanguage = onSelectTranslateTarget,
                onSwapLanguages = onSwapTranslateLanguages,
                onTranslateSpeechNow = onTranslateHubSpeechNow,
                onTriggerRaniTranslateVoice = onTriggerRaniTranslateVoice
            )
        }
    }
}

@Composable
private fun OrchestratorPanel(
    contextStats: RaniOrchestratorEngine.ContextUsageStats,
    delegationHistory: List<DelegationRecord>,
    onDelegateTask: (RaniEngineId, String) -> Unit
) {
    var instruction by rememberSaveable { mutableStateOf("") }
    var selectedEngineIdx by rememberSaveable { mutableIntStateOf(0) }
    val delegatableEngines = listOf(
        RaniEngineId.AUTONOMOUS_AUTOMATION,
        RaniEngineId.GOOGLE_SEARCH,
        RaniEngineId.IMAGE_STUDIO,
        RaniEngineId.BACKGROUND_MONITOR,
        RaniEngineId.DOCS_COACH
    )
    val chosenEngine = delegatableEngines[selectedEngineIdx.coerceIn(delegatableEngines.indices)]

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(
            1.dp,
            Brush.horizontalGradient(listOf(ElectricCyan.copy(alpha = 0.5f), NeonViolet.copy(alpha = 0.5f))),
            RoundedCornerShape(22.dp)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Memory & Conversation Context",
                style = MaterialTheme.typography.titleMedium,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = "Memories",
                    value = "${contextStats.memoriesLoaded}",
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Chat Turns",
                    value = "${contextStats.conversationTurnsLoaded}",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Checklists",
                    value = "${contextStats.activeChecklistCount}",
                    accent = SaffronGold,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "All saved Personal Memories, recent conversations, and active checklists are automatically injected into Voice, Chat, Live Call, and Automation tasks.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Delegate Task to Any Engine",
                style = MaterialTheme.typography.titleMedium,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                delegatableEngines.forEachIndexed { idx, engine ->
                    FilterChip(
                        selected = selectedEngineIdx == idx,
                        onClick = { selectedEngineIdx = idx },
                        modifier = Modifier.testTag("delegate_engine_${engine.name}"),
                        label = { Text(engine.displayName) }
                    )
                }
            }
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                placeholder = { Text("Enter task or prompt using your Memory + History…") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delegate_instruction_input")
            )
            Button(
                onClick = {
                    if (instruction.isNotBlank()) {
                        onDelegateTask(chosenEngine, instruction)
                        instruction = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("delegate_run_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delegate with Memory Context", fontWeight = FontWeight.Bold)
            }
        }
    }

    Text(
        text = "Cross-Engine Delegation Log (${delegationHistory.size})",
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold
    )

    if (delegationHistory.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No delegations logged yet. Send a command or run an autonomous workflow to watch engines collaborate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp)
            )
        }
    } else {
        delegationHistory.take(12).forEach { rec ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF141132),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (rec.succeeded) EmeraldSuccess.copy(alpha = 0.4f) else LotusCoral.copy(alpha = 0.5f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rec.targetEngine.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (rec.succeeded) EmeraldSuccess else LotusCoral,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatClock(rec.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = rec.instruction,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Context: ${rec.usedMemoriesCount} memories, ${rec.usedConversationTurns} msgs → ${rec.outcomeSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun AutonomousAutomationPanel(
    tasks: List<AutomationTaskWithSteps>,
    isPlanning: Boolean,
    activeTaskId: Long?,
    schedulerEnabled: Boolean,
    onCreateAutomation: (goal: String, intervalMinutes: Long, delayMinutes: Long, runNow: Boolean) -> Unit,
    onRunOrRetry: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onToggleScheduler: (Boolean) -> Unit,
    onSyncPhoneReminder: (Long, String) -> Unit
) {
    var goalInput by rememberSaveable { mutableStateOf("") }
    var selectedIntervalMins by rememberSaveable { mutableLongStateOf(0L) }
    var selectedDelayMins by rememberSaveable { mutableLongStateOf(0L) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(
            1.dp,
            Brush.horizontalGradient(listOf(NeonViolet.copy(alpha = 0.5f), ElectricCyan.copy(alpha = 0.5f))),
            RoundedCornerShape(22.dp)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Autonomous Multi-Step Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Plans steps, delegates, retries on errors & reports results",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Scheduler", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = schedulerEnabled,
                        onCheckedChange = onToggleScheduler,
                        modifier = Modifier.testTag("automation_scheduler_switch")
                    )
                }
            }

            OutlinedTextField(
                value = goalInput,
                onValueChange = { goalInput = it },
                placeholder = { Text("e.g. Check today's weather & tech news, save summary to memory") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("automation_goal_input")
            )

            // Quick Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AUTOMATION_PRESETS.forEachIndexed { idx, (label, interval) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            goalInput = label
                            selectedIntervalMins = interval
                        },
                        modifier = Modifier.testTag("automation_preset_$idx"),
                        label = { Text(label) }
                    )
                }
            }

            // Scheduling & Reminders selector
            Text("Schedule / Reminder Timing", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    Triple("Run Now", 0L, 0L),
                    Triple("In 5 min", 0L, 5L),
                    Triple("Every 15 min", 15L, 0L),
                    Triple("Hourly", 60L, 0L),
                    Triple("Daily", 1440L, 0L)
                )
                options.forEach { (label, interval, delay) ->
                    val selected = selectedIntervalMins == interval && selectedDelayMins == delay
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedIntervalMins = interval
                            selectedDelayMins = delay
                        },
                        label = { Text(label) }
                    )
                }
            }

            AnimatedVisibility(visible = isPlanning) {
                LinearProgressIndicator(
                    color = ElectricCyan,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (goalInput.isNotBlank()) {
                            onCreateAutomation(
                                goalInput,
                                selectedIntervalMins,
                                selectedDelayMins,
                                selectedDelayMins == 0L
                            )
                            goalInput = ""
                        }
                    },
                    enabled = !isPlanning && goalInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("automation_start_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (selectedDelayMins > 0L) "Schedule Task" else "Start Autonomous Task",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (selectedDelayMins > 0L || selectedIntervalMins > 0L) {
                    OutlinedButton(
                        onClick = {
                            val mins = if (selectedDelayMins > 0L) selectedDelayMins else selectedIntervalMins
                            onSyncPhoneReminder(mins, goalInput.ifBlank { "Rani Scheduled Task" })
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("automation_phone_reminder_button")
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = "Set Phone Reminder", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reminder")
                    }
                }
            }
        }
    }

    Text(
        text = "Automation Workflows & Reports (${tasks.size})",
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold
    )

    if (tasks.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No autonomous workflows yet. Enter a goal or pick a preset above to run multi-step tasks.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp)
            )
        }
    } else {
        tasks.forEach { item ->
            val task = item.task
            val isRunning = task.status == AutomationTaskStatus.RUNNING.name || activeTaskId == task.id
            val borderCol = when (task.status) {
                AutomationTaskStatus.COMPLETED.name -> EmeraldSuccess
                AutomationTaskStatus.FAILED.name -> LotusCoral
                AutomationTaskStatus.RUNNING.name -> ElectricCyan
                AutomationTaskStatus.SCHEDULED.name -> SaffronGold
                else -> NeonViolet
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141132)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, borderCol.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append(task.status)
                                    if (task.scheduleIntervalMinutes > 0L) {
                                        append(" • Every ${task.scheduleIntervalMinutes}m")
                                    }
                                    if (task.retryCount > 0) {
                                        append(" • Retries: ${task.retryCount}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = borderCol
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { onRunOrRetry(task.id) },
                                enabled = !isRunning,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (task.status == AutomationTaskStatus.FAILED.name) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                                    contentDescription = "Run or retry task",
                                    tint = EmeraldSuccess
                                )
                            }
                            IconButton(
                                onClick = { onDelete(task.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete workflow",
                                    tint = LotusCoral
                                )
                            }
                        }
                    }

                    if (isRunning) {
                        LinearProgressIndicator(color = ElectricCyan, modifier = Modifier.fillMaxWidth())
                    }

                    // Multi-step progress rows
                    item.steps.forEach { step ->
                        val stepColor = when (step.status) {
                            AutomationStepStatus.COMPLETED.name -> EmeraldSuccess
                            AutomationStepStatus.FAILED.name -> LotusCoral
                            AutomationStepStatus.RETRYING.name -> SaffronGold
                            AutomationStepStatus.RUNNING.name -> ElectricCyan
                            else -> Color.Gray
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(stepColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${step.stepIndex + 1}. ${step.title} [${step.targetEngine}]",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                                if (step.errorMessage.isNotBlank()) {
                                    Text(
                                        text = step.errorMessage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SaffronGold
                                    )
                                } else if (step.resultOutput.isNotBlank()) {
                                    Text(
                                        text = step.resultOutput.take(120),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (task.reportSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0E1B33),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Task Report",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = task.reportSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundMonitoringPanel(
    summary: MonitorSummaryState,
    incidents: List<MonitorIncidentEntity>,
    onToggleMonitoring: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onClearIncidents: () -> Unit
) {
    val overallColor = healthColor(summary.overallHealth)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier.border(1.5.dp, overallColor.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Background Monitoring: ${summary.overallHealth.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = overallColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (summary.lastSweepAtMs > 0L) {
                            "Last checked ${formatClock(summary.lastSweepAtMs)}"
                        } else {
                            "Running live system & network telemetry"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = summary.isMonitoringActive,
                    onCheckedChange = onToggleMonitoring,
                    modifier = Modifier.testTag("monitor_active_switch")
                )
            }

            // Server + Internet Cards
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF18143B),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (summary.serverHealth.reachable) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = "AI Server status",
                                tint = if (summary.serverHealth.reachable) EmeraldSuccess else LotusCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI Server", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = summary.serverHealth.statusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (summary.serverHealth.reachable) EmeraldSuccess else LotusCoral
                        )
                        Text(
                            text = summary.serverHealth.endpointHost,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF18143B),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (summary.internetConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                contentDescription = "Internet status",
                                tint = if (summary.internetConnected) ElectricCyan else LotusCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Internet", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = summary.internetLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (summary.internetConnected) ElectricCyan else LotusCoral,
                            fontWeight = FontWeight.SemiBold
                        )
                        val bw = if (summary.internetBandwidthKbps > 0) "${summary.internetBandwidthKbps / 1000} Mbps" else "Active"
                        Text(
                            text = "$bw • ${if (summary.isUnmeteredNetwork) "Unmetered" else "Metered"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // System Performance Telemetry
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF18143B),
                modifier = Modifier.fillMaxWidth()
            ) {
                val p = summary.systemPerformance
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = "System performance", tint = SaffronGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("System Performance", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            label = "App Heap",
                            value = "${p.jvmUsedMb}/${p.jvmMaxMb} MB",
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Device RAM Free",
                            value = "${p.deviceAvailableRamMb} MB",
                            accent = if (p.lowMemory) LotusCoral else EmeraldSuccess,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "CPU / Uptime",
                            value = "${p.cpuCores}c • ${p.sessionUptimeSeconds}s",
                            accent = SaffronGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Button(
                onClick = onRunNow,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("monitor_run_now_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run Server, Network & System Check", fontWeight = FontWeight.Bold)
            }
        }
    }

    // All Engines Live Status
    Text(
        text = "Other Engines Live Status",
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold
    )

    summary.engineStatuses.forEach { st ->
        val c = healthColor(st.health)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, c.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when (st.health) {
                        EngineHealthLevel.HEALTHY -> Icons.Rounded.CheckCircle
                        EngineHealthLevel.DEGRADED -> Icons.Rounded.WarningAmber
                        EngineHealthLevel.DOWN -> Icons.Rounded.ErrorOutline
                        EngineHealthLevel.IDLE -> Icons.Rounded.Schedule
                    },
                    contentDescription = st.health.label,
                    tint = c,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = st.engineId.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${st.summary} • ${st.detail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = c.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = st.health.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = c,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    // Error Alerts & Incident Feed
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Error & Health Alerts (${incidents.size})",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        if (incidents.isNotEmpty()) {
            OutlinedButton(
                onClick = onClearIncidents,
                modifier = Modifier.testTag("monitor_clear_alerts_button")
            ) {
                Text("Clear Alerts")
            }
        }
    }

    if (incidents.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141132),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "All clear — zero active errors detected.",
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldSuccess,
                modifier = Modifier.padding(14.dp)
            )
        }
    } else {
        incidents.take(15).forEach { inc ->
            val sevColor = when (inc.severity) {
                IncidentSeverity.CRITICAL.name -> LotusCoral
                IncidentSeverity.WARNING.name -> SaffronGold
                else -> ElectricCyan
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF191335),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, sevColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${inc.severity} • ${inc.engineName}${if (inc.resolved) " (Resolved)" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            color = sevColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatClock(inc.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(text = inc.title, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(text = inc.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF191540),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun healthColor(level: EngineHealthLevel): Color = when (level) {
    EngineHealthLevel.HEALTHY -> EmeraldSuccess
    EngineHealthLevel.DEGRADED -> SaffronGold
    EngineHealthLevel.DOWN -> LotusCoral
    EngineHealthLevel.IDLE -> ElectricCyan
}

private fun formatClock(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
}
