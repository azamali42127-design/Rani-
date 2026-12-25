package com.example.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class MasterRouteKind {
    SET_MODE,
    EMERGENCY_STOP,
    RESUME_SYSTEM,
    BIKE_RIDE_MODE,
    DISPATCH_AGENT,
    INVOKE_TOOL,
    GEMINI_TOOL_ORCHESTRATE,
    RUN_DIAGNOSTICS,
    START_AUTOMATION,
    RUN_SELF_RECOVERY,
    AUTO_RUN
}

data class MasterRouteDecision(
    val kind: MasterRouteKind,
    val target: String,
    val payload: String,
    val rationale: String
)

/**
 * Engine 13: Master Controller Engine
 *
 * Supreme system coordinator sitting above Agent Manager Engine (11),
 * Tool Calling Engine (12), and Core Engines (1..10):
 * - Enforces Global Operating Modes (Balanced, Autonomous, Safe Manual, Performance, Eco Standby)
 * - Controls Emergency Kill-Switch / System Resume
 * - Aggregates Readiness Score across engines, agents, monitor health & live stream
 * - Routes natural-language Master Directives to the right agent, tool, or engine
 */
class MasterControllerEngine(
    private val agentManager: AgentManagerEngine,
    private val toolCallingEngine: ToolCallingEngine,
    private val onModePolicyApplied: (MasterOperatingMode) -> Unit = {},
    private val onEmergencyStateChanged: (Boolean) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(
        MasterControllerState(
            managedAgentsActive = agentManager.state.value.activeCount,
            toolsRegisteredCount = toolCallingEngine.state.value.tools.size,
            toolsTotalCalls = toolCallingEngine.state.value.totalCalls
        )
    )
    val state: StateFlow<MasterControllerState> = _state.asStateFlow()

    fun setOperatingMode(mode: MasterOperatingMode) {
        when (mode) {
            MasterOperatingMode.BALANCED -> {
                toolCallingEngine.setSafeGuardEnabled(false)
                toolCallingEngine.setAutoOnDemandMode(false)
                agentManager.setAutoOnDemandIsolation(false)
                agentManager.setMaxConcurrency(4)
                if (!_state.value.emergencyKillSwitch) {
                    agentManager.resumeAllAgents("Balanced mode policy active")
                }
            }
            MasterOperatingMode.ON_DEMAND_AUTO -> {
                toolCallingEngine.setSafeGuardEnabled(false)
                toolCallingEngine.setAutoOnDemandMode(true)
                agentManager.setMaxConcurrency(1)
                agentManager.setAutoOnDemandIsolation(true)
                if (_state.value.emergencyKillSwitch) {
                    _state.update { it.copy(emergencyKillSwitch = false) }
                    onEmergencyStateChanged(false)
                }
            }
            MasterOperatingMode.AUTONOMOUS -> {
                toolCallingEngine.setSafeGuardEnabled(false)
                toolCallingEngine.setAutoOnDemandMode(false)
                agentManager.setAutoOnDemandIsolation(false)
                agentManager.setMaxConcurrency(6)
                if (_state.value.emergencyKillSwitch) {
                    _state.update { it.copy(emergencyKillSwitch = false) }
                    onEmergencyStateChanged(false)
                }
                agentManager.resumeAllAgents("Autonomous mode — all agents active")
            }
            MasterOperatingMode.SAFE_MANUAL -> {
                toolCallingEngine.setSafeGuardEnabled(true)
                toolCallingEngine.setAutoOnDemandMode(false)
                agentManager.setAutoOnDemandIsolation(false)
                agentManager.setMaxConcurrency(2)
            }
            MasterOperatingMode.PERFORMANCE_BOOST -> {
                toolCallingEngine.setSafeGuardEnabled(false)
                toolCallingEngine.setAutoOnDemandMode(false)
                agentManager.setAutoOnDemandIsolation(false)
                agentManager.setMaxConcurrency(8)
                if (!_state.value.emergencyKillSwitch) {
                    agentManager.resumeAllAgents("Performance Boost — max concurrency (8)")
                }
            }
            MasterOperatingMode.ECO_STANDBY -> {
                toolCallingEngine.setSafeGuardEnabled(false)
                toolCallingEngine.setAutoOnDemandMode(false)
                agentManager.setAutoOnDemandIsolation(false)
                agentManager.setMaxConcurrency(2)
                agentManager.pauseLowPriorityAgents()
            }
        }
        onModePolicyApplied(mode)
        _state.update {
            it.copy(
                operatingMode = mode,
                autoOnDemandEnabled = (mode == MasterOperatingMode.ON_DEMAND_AUTO),
                lastDirectiveSummary = "Switched Master Mode -> ${mode.label} (${mode.subtitle})"
            )
        }
        syncFromSubEngines()
    }

    fun setAutoOnDemandEnabled(enabled: Boolean) {
        setOperatingMode(if (enabled) MasterOperatingMode.ON_DEMAND_AUTO else MasterOperatingMode.BALANCED)
    }

    fun setBikeRideMode(enabled: Boolean) {
        if (enabled && _state.value.operatingMode != MasterOperatingMode.ON_DEMAND_AUTO) {
            setOperatingMode(MasterOperatingMode.ON_DEMAND_AUTO)
        }
        _state.update {
            it.copy(
                bikeRideModeActive = enabled,
                lastDirectiveSummary = if (enabled) {
                    "Bike / Ride On-Demand Mode ON — only active ride/voice tools run"
                } else {
                    "Bike / Ride Mode turned OFF"
                }
            )
        }
        syncFromSubEngines()
    }

    fun setEmergencyKillSwitch(stopped: Boolean) {
        if (stopped) {
            agentManager.pauseAllAgents("Emergency Kill-Switch active")
        } else {
            agentManager.resumeAllAgents("System resumed from Kill-Switch")
        }
        onEmergencyStateChanged(stopped)
        _state.update {
            it.copy(
                emergencyKillSwitch = stopped,
                lastDirectiveSummary = if (stopped) {
                    "EMERGENCY STOP ACTIVE — All agents & sensitive tools halted"
                } else {
                    "System Resumed — Master Controller back online"
                }
            )
        }
        syncFromSubEngines()
    }

    fun syncFromSubEngines(
        monitorOverallHealth: EngineHealthLevel = EngineHealthLevel.HEALTHY,
        isLiveStreamConnected: Boolean = false
    ) {
        val agentSnap = agentManager.state.value
        val toolSnap = toolCallingEngine.state.value
        val emergency = _state.value.emergencyKillSwitch

        var score = 100
        if (emergency) score -= 45
        score -= (agentSnap.totalFailed.coerceAtMost(5) * 4)
        score -= (toolSnap.totalFailures.coerceAtMost(5) * 3)
        when (monitorOverallHealth) {
            EngineHealthLevel.DOWN -> score -= 25
            EngineHealthLevel.DEGRADED -> score -= 12
            EngineHealthLevel.IDLE -> score -= 5
            EngineHealthLevel.HEALTHY -> Unit
        }
        if (isLiveStreamConnected) score = (score + 2).coerceAtMost(100)

        val activeEngines = when {
            emergency -> 3
            _state.value.operatingMode == MasterOperatingMode.ON_DEMAND_AUTO -> {
                1 + if (agentSnap.isDispatching || toolSnap.isExecuting || _state.value.bikeRideModeActive) 1 else 0
            }
            else -> 25 - if (agentSnap.pausedCount == agentSnap.agents.size) 1 else 0
        }

        _state.update {
            it.copy(
                systemReadinessScore = score.coerceIn(0, 100),
                activeEnginesCount = activeEngines.coerceIn(1, 25),
                totalEnginesCount = 25,
                managedAgentsActive = agentSnap.activeCount,
                toolsRegisteredCount = toolSnap.tools.size,
                toolsTotalCalls = toolSnap.totalCalls
            )
        }
    }

    suspend fun executeMasterDirective(
        directiveText: String,
        executor: suspend (MasterRouteDecision) -> String
    ): MasterDirectiveRecord {
        val clean = directiveText.trim()
        val now = System.currentTimeMillis()
        if (clean.isBlank()) {
            return recordDirective(
                directiveText = "(empty)",
                routedTarget = "Validation",
                outcome = "Enter a master command or goal.",
                succeeded = false,
                timestampMs = now
            )
        }

        val decision = routeDirective(clean)
        if (_state.value.emergencyKillSwitch &&
            decision.kind != MasterRouteKind.RESUME_SYSTEM &&
            decision.kind != MasterRouteKind.SET_MODE &&
            decision.kind != MasterRouteKind.RUN_DIAGNOSTICS
        ) {
            return recordDirective(
                directiveText = clean,
                routedTarget = decision.target,
                outcome = "Blocked: Emergency Kill-Switch is ON. Resume system first.",
                succeeded = false,
                timestampMs = now
            )
        }

        _state.update { it.copy(isProcessingDirective = true) }
        return try {
            val outcome = when (decision.kind) {
                MasterRouteKind.EMERGENCY_STOP -> {
                    setEmergencyKillSwitch(true)
                    "Emergency Kill-Switch activated — agents paused & risky tools blocked."
                }
                MasterRouteKind.RESUME_SYSTEM -> {
                    setEmergencyKillSwitch(false)
                    "System resumed — all managed agents & tools re-enabled."
                }
                MasterRouteKind.SET_MODE -> {
                    val mode = MasterOperatingMode.entries.firstOrNull {
                        it.name.equals(decision.target, ignoreCase = true)
                    } ?: MasterOperatingMode.BALANCED
                    setOperatingMode(mode)
                    "Operating Mode set to ${mode.label}."
                }
                else -> executor(decision)
            }

            val rec = recordDirective(
                directiveText = clean,
                routedTarget = decision.target,
                outcome = outcome,
                succeeded = true,
                timestampMs = System.currentTimeMillis()
            )
            syncFromSubEngines()
            rec
        } catch (e: CancellationException) {
            _state.update { it.copy(isProcessingDirective = false) }
            throw e
        } catch (e: Exception) {
            val rec = recordDirective(
                directiveText = clean,
                routedTarget = decision.target,
                outcome = e.localizedMessage ?: "Master directive failed",
                succeeded = false,
                timestampMs = System.currentTimeMillis()
            )
            syncFromSubEngines()
            rec
        }
    }

    private fun recordDirective(
        directiveText: String,
        routedTarget: String,
        outcome: String,
        succeeded: Boolean,
        timestampMs: Long
    ): MasterDirectiveRecord {
        val rec = MasterDirectiveRecord(
            id = UUID.randomUUID().toString(),
            directiveText = directiveText,
            modeAtExecution = _state.value.operatingMode,
            routedTarget = routedTarget,
            outcomeSummary = outcome.take(220),
            succeeded = succeeded,
            timestampMs = timestampMs
        )
        _state.update { current ->
            current.copy(
                isProcessingDirective = false,
                lastDirectiveSummary = "${rec.routedTarget}: ${rec.outcomeSummary}",
                directiveHistory = (listOf(rec) + current.directiveHistory).take(30)
            )
        }
        return rec
    }

    fun release() {
        scope.cancel()
    }

    companion object {
        fun routeDirective(rawDirective: String): MasterRouteDecision {
            val q = rawDirective.trim().lowercase()
            return when {
                q.contains("kill switch") || q.contains("emergency stop") ||
                    q.contains("stop all") || q.contains("halt all") || q.contains("band karo") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.EMERGENCY_STOP,
                        target = "Emergency Kill-Switch",
                        payload = rawDirective,
                        rationale = "Matched emergency halt command"
                    )
                }
                q.contains("resume system") || q.contains("resume all") ||
                    q.contains("unlock system") || q.contains("chalu karo") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.RESUME_SYSTEM,
                        target = "System Resume",
                        payload = rawDirective,
                        rationale = "Matched system resume command"
                    )
                }
                q.contains("bike") || q.contains("ride mode") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.BIKE_RIDE_MODE,
                        target = "Bike Ride + On-Demand Auto",
                        payload = rawDirective,
                        rationale = "Matched Bike / Ride On-Demand command"
                    )
                }
                q.contains("on demand") || q.contains("on-demand") ||
                    q.contains("baki band") || q.contains("baaki band") ||
                    q.contains("jab chalaye") || q.contains("sirf ek") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.SET_MODE,
                        target = MasterOperatingMode.ON_DEMAND_AUTO.name,
                        payload = rawDirective,
                        rationale = "Matched On-Demand Auto (active-only, rest paused)"
                    )
                }
                q.contains("safe mode") || q.contains("safe manual") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.SET_MODE,
                        target = MasterOperatingMode.SAFE_MANUAL.name,
                        payload = rawDirective,
                        rationale = "Matched Safe Manual mode"
                    )
                }
                q.contains("autonomous mode") || q.contains("full auto") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.SET_MODE,
                        target = MasterOperatingMode.AUTONOMOUS.name,
                        payload = rawDirective,
                        rationale = "Matched Autonomous mode"
                    )
                }
                q.contains("performance") || q.contains("boost mode") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.SET_MODE,
                        target = MasterOperatingMode.PERFORMANCE_BOOST.name,
                        payload = rawDirective,
                        rationale = "Matched Performance Boost mode"
                    )
                }
                q.contains("eco") || q.contains("battery saver") || q.contains("standby mode") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.SET_MODE,
                        target = MasterOperatingMode.ECO_STANDBY.name,
                        payload = rawDirective,
                        rationale = "Matched Eco Standby mode"
                    )
                }
                q.contains("balanced mode") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.SET_MODE,
                        target = MasterOperatingMode.BALANCED.name,
                        payload = rawDirective,
                        rationale = "Matched Balanced mode"
                    )
                }
                q.contains("heal") || q.contains("recover") || q.contains("repair") || q.contains("theek karo") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.RUN_SELF_RECOVERY,
                        target = "10. Self Recovery Engine",
                        payload = rawDirective,
                        rationale = "Routed to Self Recovery Engine"
                    )
                }
                q.contains("health") || q.contains("diagnos") || q.contains("server check") ||
                    q.contains("network check") || q.contains("monitor") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.RUN_DIAGNOSTICS,
                        target = "3. Background Monitor",
                        payload = rawDirective,
                        rationale = "Routed to Diagnostics & Monitor"
                    )
                }
                q.contains("driving report") || q.contains("mileage") || q.contains("fuel") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "get_driving_report",
                        payload = rawDirective,
                        rationale = "Routed to Tool Calling -> get_driving_report"
                    )
                }
                q.contains("research") || q.contains("viral") || q.contains("video") || q.contains("creator") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.DISPATCH_AGENT,
                        target = "creator_researcher",
                        payload = rawDirective,
                        rationale = "Routed to Agent Manager -> Researcher Agent"
                    )
                }
                q.contains("pipecat") || q.contains("frame pipeline") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "pipecat_pipeline_control",
                        payload = rawDirective,
                        rationale = "Routed to Engine 14 -> Pipecat Frame Pipeline"
                    )
                }
                q.contains("vision agent") || q.contains("scene watcher") || q.contains("screen copilot") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "vision_agent_inspect",
                        payload = rawDirective,
                        rationale = "Routed to Engine 15 -> Vision Agents Engine"
                    )
                }
                q.contains("mastra") || q.contains("workflow graph") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "mastra_workflow_run",
                        payload = rawDirective,
                        rationale = "Routed to Engine 16 -> Mastra Workflow & Memory Engine"
                    )
                }
                q.contains("feeling") || q.contains("mood") || q.contains("emotion") ||
                    q.contains("empathy") || q.contains("jazbaat") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "feelings_engine_sense",
                        payload = rawDirective,
                        rationale = "Routed to Engine 17 -> Feelings & Empathy Engine"
                    )
                }
                q.contains("proactive") || q.contains("anticipate") || q.contains("suggest next") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "proactive_engine_pulse",
                        payload = rawDirective,
                        rationale = "Routed to Engine 18 -> Proactive Anticipation Engine"
                    )
                }
                q.contains("auto build") || q.contains("auto builder") ||
                    q.contains("build feature") || q.contains("build app") ||
                    q.contains("website") || q.contains("portal") ||
                    q.contains("blueprint") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "auto_builder_generate",
                        payload = rawDirective,
                        rationale = "Routed to Engine 19 -> Auto Builder Engine"
                    )
                }
                q.contains("code agent") || q.contains("write code") || q.contains("fix bug") ||
                    q.contains("refactor") || q.contains("unit test") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "code_agent_execute",
                        payload = rawDirective,
                        rationale = "Routed to Engine 20 -> Code Agent Engine"
                    )
                }
                q.contains("auto run") || q.contains("autorun") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.AUTO_RUN,
                        target = "Auto Run Coordinator",
                        payload = rawDirective,
                        rationale = "Routed to Master Auto Run multi-engine pipeline"
                    )
                }
                q.contains("security engine") || q.contains("owner voice") ||
                    q.contains("unknown device") || q.contains("auto shutdown") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "security_engine_manage",
                        payload = rawDirective,
                        rationale = "Routed to 23rd Engine -> Security Engine"
                    )
                }
                q.contains("security guard") || q.contains("voice lock") || q.contains("two step") ||
                    q.contains("2-step") || q.contains("lockdown") || q.contains("injection") ||
                    q.contains("intrusion") || q.contains("hack") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "security_guard_check",
                        payload = rawDirective,
                        rationale = "Routed to Engine 21 -> Security Guard & Voice Lock"
                    )
                }
                q.contains("find customer") || q.contains("customer finder") || q.contains("find user") ||
                    q.contains("find group") || q.contains("communit") || q.contains("lead") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "customer_finder_scan",
                        payload = rawDirective,
                        rationale = "Routed to Engine 22 -> Customer-Finding Engine"
                    )
                }
                q.contains("customer deal") || q.contains("reseller") || q.contains("coin rate") ||
                    q.contains("coin bonus") || q.contains("close deal") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "customer_dealing_handle",
                        payload = rawDirective,
                        rationale = "Routed to Engine 23 -> Customer-Dealing Engine"
                    )
                }
                q.contains("room voice") || q.contains("whose turn") || q.contains("mic number") ||
                    q.contains("50 user") || q.contains("overlapping speaker") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "room_voices_floor",
                        payload = rawDirective,
                        rationale = "Routed to Engine 24 -> Room Voices Engine"
                    )
                }
                q.contains("room admin") || q.contains("complaint") || q.contains("agency role") ||
                    q.contains("room rule") || q.contains("24 hour support") || q.contains("room support") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "room_admin_manage",
                        payload = rawDirective,
                        rationale = "Routed to Engine 25 -> Room Admin & 24/7 Support"
                    )
                }
                q.contains("morning brief") || q.contains("subah") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "morning_brief_run",
                        payload = rawDirective,
                        rationale = "Routed to Tool 5 -> Morning Brief"
                    )
                }
                q.contains("reply draft") || q.contains("draft reply") || q.contains("in my style") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "reply_draft_style",
                        payload = rawDirective,
                        rationale = "Routed to Tool 6 -> Reply Drafts (asks before send)"
                    )
                }
                q.contains("follow up") || q.contains("follow-up") || q.contains("promised") || q.contains("wada") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "followup_reminder_manage",
                        payload = rawDirective,
                        rationale = "Routed to Tool 7 -> Follow-up Reminders"
                    )
                }
                q.contains("driving mode") || q.contains("announce call") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "driving_mode_voice",
                        payload = rawDirective,
                        rationale = "Routed to Tool 8 -> Driving Mode Voice"
                    )
                }
                q.contains("screen call") || q.contains("call screen") ||
                    q.contains("unknown caller") || (q.contains("screen") && q.contains("call")) -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "call_screening_manage",
                        payload = rawDirective,
                        rationale = "Routed to Tool 9 -> Call Screening"
                    )
                }
                q.contains("rani, translate") ||
                    q.contains("rani translate") ||
                    q.contains("live translate") ||
                    q.contains("translate speech") ||
                    q.contains("tarjuma") ||
                    q == "translate" ||
                    q.startsWith("translate ") ||
                    q.contains(" translate ") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "live_translation_speech",
                        payload = rawDirective,
                        rationale = "Routed to Tool 10 -> Gemini 4 Live Translate (HI/UR/EN)"
                    )
                }
                q.contains("calendar") || q.contains("schedule meeting") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "calendar_reminder_manage",
                        payload = rawDirective,
                        rationale = "Routed to Tool 11 -> Calendar & Reminders"
                    )
                }
                q.contains("maintenance") || q.contains("service reminder") || q.contains("trip log") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "trip_log_maintenance",
                        payload = rawDirective,
                        rationale = "Routed to Tool 12 -> Trip Log & Maintenance"
                    )
                }
                q.contains("voice note") || q.contains("daily account") || q.contains("hisab") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.INVOKE_TOOL,
                        target = "voice_notes_accounts",
                        payload = rawDirective,
                        rationale = "Routed to Tool 13 -> Voice Notes & Daily Accounts"
                    )
                }
                q.contains("memory") || q.contains("yaad") -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.DISPATCH_AGENT,
                        target = "agent_memory",
                        payload = rawDirective,
                        rationale = "Routed to Agent Manager -> Memory Extractor"
                    )
                }
                else -> {
                    MasterRouteDecision(
                        kind = MasterRouteKind.GEMINI_TOOL_ORCHESTRATE,
                        target = "Gemini Tool Calling Engine",
                        payload = rawDirective,
                        rationale = "Routed to Gemini Tool Calling to activate only needed tool(s)"
                    )
                }
            }
        }
    }
}
