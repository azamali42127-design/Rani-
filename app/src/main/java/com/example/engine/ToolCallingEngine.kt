package com.example.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Engine 12: Tool Calling Engine
 *
 * Central registry, parameter/policy guard, latency profiler, and audit log
 * for every Gemini Live function call, voice intent action, and manual/autonomous
 * tool invocation across Rani AI.
 */
class ToolCallingEngine {

    private val _state = MutableStateFlow(
        ToolCallingState(
            tools = defaultToolRegistry(),
            lastExecutionNote = "${defaultToolRegistry().size} tools registered and ready"
        )
    )
    val state: StateFlow<ToolCallingState> = _state.asStateFlow()

    fun setSafeGuardEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                safeGuardEnabled = enabled,
                lastExecutionNote = if (enabled) {
                    "Safe Guard ON — sensitive phone/external tools require clearance"
                } else {
                    "Safe Guard OFF — direct tool calling active"
                }
            )
        }
    }

    fun toggleToolEnabled(toolName: String, enabled: Boolean) {
        _state.update { current ->
            val updated = current.tools.map { tool ->
                if (tool.name == toolName) tool.copy(enabled = enabled) else tool
            }
            current.copy(
                tools = updated,
                lastExecutionNote = "Tool '$toolName' ${if (enabled) "enabled" else "disabled"}"
            )
        }
    }

    fun enableCategory(category: RaniToolCategory, enabled: Boolean) {
        _state.update { current ->
            val updated = current.tools.map { tool ->
                if (tool.category == category) tool.copy(enabled = enabled) else tool
            }
            current.copy(
                tools = updated,
                lastExecutionNote = "${category.label} tools ${if (enabled) "enabled" else "disabled"}"
            )
        }
    }

    private fun shouldStayAwake(toolName: String): Boolean {
        return toolName == "master_controller_directive" ||
            toolName == "tool_registry_inspect" ||
            toolName == "set_on_demand_auto_mode" ||
            toolName == "check_system_health" ||
            toolName == "server_management_control" ||
            toolName == "check_free_server_dns_uptime"
    }

    fun setAutoOnDemandMode(enabled: Boolean) {
        _state.update { current ->
            val updated = current.tools.map { tool ->
                if (enabled) {
                    tool.copy(enabled = shouldStayAwake(tool.name))
                } else {
                    tool.copy(enabled = true)
                }
            }
            current.copy(
                tools = updated,
                autoOnDemandMode = enabled,
                activeToolName = null,
                lastExecutionNote = if (enabled) {
                    "Auto On-Demand ON — task tools sleep after work; server monitoring stays awake"
                } else {
                    "All ${updated.size} tools enabled"
                }
            )
        }
    }

    fun beginOnDemandTool(toolName: String) {
        if (!_state.value.autoOnDemandMode) return
        _state.update { current ->
            val updated = current.tools.map { tool ->
                tool.copy(enabled = tool.name == toolName || shouldStayAwake(tool.name))
            }
            current.copy(
                tools = updated,
                activeToolName = toolName,
                isExecuting = true,
                lastExecutionNote = "On-Demand Active: $toolName (server monitor running, rest asleep)"
            )
        }
    }

    fun endOnDemandTool(toolName: String) {
        if (!_state.value.autoOnDemandMode) return
        _state.update { current ->
            val updated = current.tools.map { tool ->
                tool.copy(enabled = shouldStayAwake(tool.name))
            }
            current.copy(
                tools = updated,
                activeToolName = null,
                isExecuting = false,
                lastExecutionNote = if (shouldStayAwake(toolName)) {
                    "Server monitor stays active — $toolName ready"
                } else {
                    "On-Demand Standby — $toolName slept after run; server monitor active"
                }
            )
        }
    }

    /**
     * Checks whether [toolName] is permitted under current registry enable state,
     * emergency kill-switch, and Safe Guard policy. Returns null when allowed or
     * a clear reason string when blocked.
     */
    fun checkPermission(
        toolName: String,
        emergencyKillSwitch: Boolean,
        safeModeOverride: Boolean? = null
    ): String? {
        if (emergencyKillSwitch && toolName != "master_controller_directive" &&
            toolName != "tool_registry_inspect" && toolName != "check_system_health"
        ) {
            return "Blocked by Master Controller Emergency Kill-Switch."
        }
        val current = _state.value
        val tool = current.tools.firstOrNull { it.name == toolName }
        // In On-Demand Auto mode, tools wake automatically when called instead of rejecting as disabled.
        if (!current.autoOnDemandMode && tool != null && !tool.enabled) {
            return "Tool '${tool.displayName}' is disabled in Tool Calling Engine."
        }
        val safeGuard = safeModeOverride ?: current.safeGuardEnabled
        if (safeGuard && tool?.requiresSafeModeCheck == true) {
            return "Blocked by Safe Guard: '${tool.displayName}' sends/triggers external action while Safe Mode is active."
        }
        return null
    }

    fun recordInvocation(
        toolName: String,
        source: String,
        argumentsSummary: String,
        resultSummary: String,
        succeeded: Boolean,
        blockedByGuard: Boolean = false,
        latencyMs: Long = 0L
    ): ToolExecutionRecord {
        val now = System.currentTimeMillis()
        val record = ToolExecutionRecord(
            id = UUID.randomUUID().toString(),
            toolName = toolName,
            source = source,
            argumentsSummary = argumentsSummary.ifBlank { "none" }.take(140),
            resultSummary = resultSummary.take(200),
            succeeded = succeeded,
            blockedByGuard = blockedByGuard,
            latencyMs = latencyMs.coerceAtLeast(0L),
            timestampMs = now
        )
        _state.update { current ->
            val exists = current.tools.any { it.name == toolName }
            val updatedTools = if (exists) {
                current.tools.map { tool ->
                    if (tool.name == toolName) {
                        tool.copy(
                            invocationCount = tool.invocationCount + 1,
                            failureCount = if (!succeeded && !blockedByGuard) tool.failureCount + 1 else tool.failureCount,
                            lastLatencyMs = latencyMs.coerceAtLeast(0L),
                            lastInvokedMs = now
                        )
                    } else {
                        tool
                    }
                }
            } else {
                current.tools
            }
            val newLogs = (listOf(record) + current.executionLogs).take(40)
            val nextCalls = current.totalCalls + 1
            val nextFails = if (!succeeded && !blockedByGuard) current.totalFailures + 1 else current.totalFailures
            val nextBlocked = if (blockedByGuard) current.totalBlocked + 1 else current.totalBlocked
            val latencies = newLogs.filter { !it.blockedByGuard && it.latencyMs > 0L }.map { it.latencyMs }
            val avgLat = if (latencies.isNotEmpty()) latencies.average().toLong() else 0L

            current.copy(
                tools = updatedTools,
                totalCalls = nextCalls,
                totalFailures = nextFails,
                totalBlocked = nextBlocked,
                avgLatencyMs = avgLat,
                isExecuting = false,
                lastExecutionNote = "${record.toolName}: ${record.resultSummary.take(70)}",
                executionLogs = newLogs
            )
        }
        return record
    }

    suspend fun invokeAndTrack(
        toolName: String,
        source: String,
        argumentsSummary: String,
        emergencyKillSwitch: Boolean = false,
        safeModeOverride: Boolean? = null,
        block: suspend () -> Pair<Boolean, String>
    ): ToolExecutionRecord {
        val guardReason = checkPermission(
            toolName = toolName,
            emergencyKillSwitch = emergencyKillSwitch,
            safeModeOverride = safeModeOverride
        )
        if (guardReason != null) {
            return recordInvocation(
                toolName = toolName,
                source = source,
                argumentsSummary = argumentsSummary,
                resultSummary = guardReason,
                succeeded = false,
                blockedByGuard = true,
                latencyMs = 0L
            )
        }

        beginOnDemandTool(toolName)
        _state.update { it.copy(isExecuting = true, activeToolName = toolName) }
        val startMs = System.currentTimeMillis()
        return try {
            val (ok, msg) = block()
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            recordInvocation(
                toolName = toolName,
                source = source,
                argumentsSummary = argumentsSummary,
                resultSummary = msg,
                succeeded = ok,
                blockedByGuard = false,
                latencyMs = elapsed
            )
        } catch (e: CancellationException) {
            _state.update { it.copy(isExecuting = false, activeToolName = null) }
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            recordInvocation(
                toolName = toolName,
                source = source,
                argumentsSummary = argumentsSummary,
                resultSummary = e.localizedMessage ?: "Tool execution exception",
                succeeded = false,
                blockedByGuard = false,
                latencyMs = elapsed
            )
        } finally {
            endOnDemandTool(toolName)
        }
    }

    fun clearLogs() {
        _state.update {
            it.copy(
                executionLogs = emptyList(),
                lastExecutionNote = "Tool execution logs cleared"
            )
        }
    }

    fun getRegistrySummaryText(): String {
        val s = _state.value
        val enabledCount = s.tools.count { it.enabled }
        return "$enabledCount/${s.tools.size} tools enabled • ${s.totalCalls} calls (${s.totalFailures} errors, ${s.totalBlocked} blocked) • avg ${s.avgLatencyMs}ms"
    }

    companion object {
        fun defaultToolRegistry(): List<RaniToolDefinition> = listOf(
            RaniToolDefinition(
                name = "google_search_live",
                displayName = "Google Search Live",
                category = RaniToolCategory.AI_SEARCH,
                description = "Live grounded web search for weather, news, scores & prices",
                parametersHint = "query: string"
            ),
            RaniToolDefinition(
                name = "save_memory",
                displayName = "Save Personal Memory",
                category = RaniToolCategory.AI_SEARCH,
                description = "Stores persistent facts/preferences in Personal Memory",
                parametersHint = "title, content"
            ),
            RaniToolDefinition(
                name = "recall_memory",
                displayName = "Recall Personal Memory",
                category = RaniToolCategory.AI_SEARCH,
                description = "Searches saved Personal Memory facts",
                parametersHint = "query: string"
            ),
            RaniToolDefinition(
                name = "add_note_or_checklist",
                displayName = "Note / Checklist",
                category = RaniToolCategory.AI_SEARCH,
                description = "Adds structured notes or checklist tasks",
                parametersHint = "title, body, type"
            ),
            RaniToolDefinition(
                name = "call_phone",
                displayName = "Phone Call",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Dials a contact name or phone number",
                parametersHint = "target: contact/number",
                requiresSafeModeCheck = true
            ),
            RaniToolDefinition(
                name = "send_whatsapp",
                displayName = "Send WhatsApp",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Prepares & sends WhatsApp message",
                parametersHint = "recipient, message",
                requiresSafeModeCheck = true
            ),
            RaniToolDefinition(
                name = "set_alarm",
                displayName = "Set Alarm",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Creates system alarm clock",
                parametersHint = "time_hhmm, label"
            ),
            RaniToolDefinition(
                name = "set_reminder",
                displayName = "Set Reminder",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Sets countdown timer/reminder",
                parametersHint = "minutes, title"
            ),
            RaniToolDefinition(
                name = "control_device",
                displayName = "Device Control",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Controls flashlight, volume, Wi-Fi, Bluetooth & display",
                parametersHint = "command"
            ),
            RaniToolDefinition(
                name = "control_smart_home",
                displayName = "Smart Home Control",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Switches lights, AC, fan or smart lock",
                parametersHint = "device_name, state",
                requiresSafeModeCheck = true
            ),
            RaniToolDefinition(
                name = "open_camera",
                displayName = "Open Camera",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Opens Rani Camera capture & live lens",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "generate_or_edit_image",
                displayName = "Image Studio Gen/Edit",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Generates or edits images with Nano Banana / Gemini",
                parametersHint = "prompt"
            ),
            RaniToolDefinition(
                name = "open_docs_coach",
                displayName = "Docs & PDF Coach",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Opens PDF/Office summary, translation & step coaching",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "create_document",
                displayName = "Create Document",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Generates and saves a structured document in the background while call continues",
                parametersHint = "title, instructions"
            ),
            RaniToolDefinition(
                name = "navigate_maps",
                displayName = "Maps Navigation",
                category = RaniToolCategory.DRIVING,
                description = "Launches Google Maps search or turn-by-turn navigation",
                parametersHint = "destination"
            ),
            RaniToolDefinition(
                name = "toggle_drive_mode",
                displayName = "Toggle Drive Mode",
                category = RaniToolCategory.DRIVING,
                description = "Turns hands-free Drive Mode ON/OFF",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "start_driving_trip",
                displayName = "Start Driving Trip",
                category = RaniToolCategory.DRIVING,
                description = "Starts GPS Driving Telemetry distance/speed tracker",
                parametersHint = "title"
            ),
            RaniToolDefinition(
                name = "stop_driving_trip",
                displayName = "Stop Driving Trip",
                category = RaniToolCategory.DRIVING,
                description = "Stops active trip & saves mileage/fuel summary",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "log_driving_expense",
                displayName = "Log Driving Expense",
                category = RaniToolCategory.DRIVING,
                description = "Records Fuel, Toll Tax, Maintenance or Parking cost",
                parametersHint = "category, amount, notes"
            ),
            RaniToolDefinition(
                name = "get_driving_report",
                displayName = "Driving Telemetry Report",
                category = RaniToolCategory.DRIVING,
                description = "Generates distance, fuel & expense breakdown report",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "start_automation",
                displayName = "Autonomous Automation",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Plans & runs multi-step autonomous workflows",
                parametersHint = "goal, schedule_minutes"
            ),
            RaniToolDefinition(
                name = "check_system_health",
                displayName = "System Health Check",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Runs network, AI server & RAM diagnostics sweep",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "run_researcher_agent",
                displayName = "Researcher Agent",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Finds viral topics for creator niche",
                parametersHint = "niche"
            ),
            RaniToolDefinition(
                name = "run_creator_pipeline",
                displayName = "6-Agent Creator Pipeline",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Runs all 6 creator agents end-to-end",
                parametersHint = "niche"
            ),
            RaniToolDefinition(
                name = "run_mobile_routine",
                displayName = "Mobile Routine",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Runs morning, night or driving phone macro",
                parametersHint = "routine"
            ),
            RaniToolDefinition(
                name = "run_self_recovery",
                displayName = "Self Recovery Sweep",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Heals disconnects, stalled agents & low memory",
                parametersHint = "none"
            ),
            RaniToolDefinition(
                name = "manage_agents",
                displayName = "Agent Manager Control",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Pause, resume, prioritize or dispatch any managed agent",
                parametersHint = "command, agent_query, task"
            ),
            RaniToolDefinition(
                name = "tool_registry_inspect",
                displayName = "Tool Registry Inspect",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Inspects registered tools, latency metrics & guard state",
                parametersHint = "tool_name"
            ),
            RaniToolDefinition(
                name = "master_controller_directive",
                displayName = "Master Controller Command",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Top-level mode switch, kill-switch & unified engine routing",
                parametersHint = "directive"
            ),
            RaniToolDefinition(
                name = "toggle_bike_ride_mode",
                displayName = "Bike / Ride Auto Mode",
                category = RaniToolCategory.DRIVING,
                description = "Turns Bike/Ride telemetry + On-Demand Auto ON/OFF so only active ride tools run",
                parametersHint = "enabled (on/off/toggle), trip_title"
            ),
            RaniToolDefinition(
                name = "set_on_demand_auto_mode",
                displayName = "On-Demand Auto Mode",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Enables 'active-only, rest paused' auto policy across all engines",
                parametersHint = "enabled (on/off)"
            ),
            RaniToolDefinition(
                name = "live_translate_text",
                displayName = "Live Translate 75+ Langs",
                category = RaniToolCategory.AI_SEARCH,
                description = "Translates text or speech across 75+ languages & toggles Live Translate",
                parametersHint = "text, target_language, enable_live_translate"
            ),
            RaniToolDefinition(
                name = "format_bilingual_transcript",
                displayName = "Bilingual Transcript Formatter",
                category = RaniToolCategory.AI_SEARCH,
                description = "Polishes Urdu, English, Roman Urdu or Code-Switched transcripts",
                parametersHint = "text, mode (code_switch/urdu/english/roman_urdu)"
            ),
            RaniToolDefinition(
                name = "inspect_live_vision",
                displayName = "Inspect Live Camera / Screen",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Inspects current live camera or screen-share frame with Gemini Vision",
                parametersHint = "prompt"
            ),
            RaniToolDefinition(
                name = "control_live_media",
                displayName = "Live Camera & Screen Control",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Toggles Camera Share, flips lens, stops Screen Share or toggles Proactive Vision",
                parametersHint = "action (camera_on/camera_off/flip_camera/screen_stop/proactive_on/proactive_off)"
            ),
            RaniToolDefinition(
                name = "control_wake_word",
                displayName = "Wake Word Engine Control",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Sets Hey Rani standby/wake, sensitivity or adds custom wake phrases",
                parametersHint = "action (standby/wake/add_phrase/remove_phrase/set_sensitivity/status), value"
            ),
            RaniToolDefinition(
                name = "memory_engine_manage",
                displayName = "Memory Engine (Extract & Categorize)",
                category = RaniToolCategory.AI_SEARCH,
                description = "AI-extracts durable facts from chat or saves categorized memories",
                parametersHint = "action (extract/save/search), title, content, category"
            ),
            RaniToolDefinition(
                name = "voice_intelligence_control",
                displayName = "Voice Intelligence & Barge-In",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Analyzes conversation mood/tone, switches voice language, rate, pitch or Barge-In",
                parametersHint = "action (analyze/set_language/set_rate/set_pitch/barge_in_on/barge_in_off/test_sample), value"
            ),
            RaniToolDefinition(
                name = "server_management_control",
                displayName = "Server & Model Manager",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Probes Gemini endpoints, reconnects WebSocket stream, or switches AI model/failover",
                parametersHint = "action (probe_all/reconnect_live/failover_on/failover_off/select_text_model/select_live_model), value"
            ),
            RaniToolDefinition(
                name = "toggle_background_engines",
                displayName = "Automation & Monitor Toggle",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Pauses or resumes Engine 2 Automation Scheduler and Engine 3 Background Monitor",
                parametersHint = "target (scheduler/monitor/both), enabled (on/off)"
            ),
            RaniToolDefinition(
                name = "read_whatsapp_and_alerts",
                displayName = "Read WhatsApp & Alerts",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Reads recent WhatsApp messages and pending Creator Video approvals",
                parametersHint = "limit"
            ),
            RaniToolDefinition(
                name = "open_app_screen",
                displayName = "Open App Screen",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Navigates directly to voice, live_call, camera, images, docs, engines, memory, tools or settings",
                parametersHint = "screen"
            ),
            RaniToolDefinition(
                name = "pipecat_pipeline_control",
                displayName = "Pipecat Frame Pipeline",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Runs diagnostic trace, toggles VAD/STT/LLM/TTS/Barge-In processors, or checks live frame pipeline",
                parametersHint = "action (trace/status/toggle_processor/barge_in), processor_id"
            ),
            RaniToolDefinition(
                name = "vision_agent_inspect",
                displayName = "Vision Agents Inspector",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Runs Scene Watcher, Object Inspector, Screen Copilot, or Visual Doc Coach on live frame",
                parametersHint = "agent_role (scene_watcher/object_inspector/screen_copilot/doc_coach), prompt"
            ),
            RaniToolDefinition(
                name = "mastra_workflow_run",
                displayName = "Mastra Workflow Graph",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Executes a stateful multi-step Mastra workflow with semantic memory threads and eval scoring",
                parametersHint = "workflow_id (mastra_voice_action/mastra_vision_research/mastra_daily_brief/mastra_bike_telemetry), topic"
            ),
            RaniToolDefinition(
                name = "feelings_engine_sense",
                displayName = "Feelings & Empathy Engine",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Senses user mood, adapts empathy/warmth level, or tunes Rani's emotional voice tone",
                parametersHint = "action (sense/set_emotion/status), value"
            ),
            RaniToolDefinition(
                name = "proactive_engine_pulse",
                displayName = "Proactive Anticipation Radar",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Evaluates battery, unread alerts, driving trip, checklists & mood to surface proactive next actions",
                parametersHint = "action (evaluate/toggle_auto/status), enabled"
            ),
            RaniToolDefinition(
                name = "auto_builder_generate",
                displayName = "Auto Builder Engine",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Autonomously architects and generates full Compose feature specs, workflows, APIs, or creator launch packs",
                parametersHint = "goal, target_kind (android_feature/automation_blueprint/api_backend/creator_launch_pack)"
            ),
            RaniToolDefinition(
                name = "code_agent_execute",
                displayName = "Code Agent Engineer",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Writes code, finds & fixes bugs, refactors, explains architecture, or generates unit tests via Gemini",
                parametersHint = "mode (generate/review_fix/refactor/write_tests/explain), language, prompt, code_snippet"
            ),
            RaniToolDefinition(
                name = "morning_brief_run",
                displayName = "Morning Brief",
                category = RaniToolCategory.AI_SEARCH,
                description = "Speaks weather, route traffic, important messages & today's tasks",
                parametersHint = "route",
                enabled = false
            ),
            RaniToolDefinition(
                name = "reply_draft_style",
                displayName = "Reply Drafts (User Style)",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Writes message replies in sir's own style & asks before sending",
                parametersHint = "recipient, incoming_message, draft_hint",
                requiresSafeModeCheck = true,
                enabled = false
            ),
            RaniToolDefinition(
                name = "followup_reminder_manage",
                displayName = "Follow-Up Reminders",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Tracks promises made to people & reminds sir on time",
                parametersHint = "action (add/list/complete), person, promise, hours",
                enabled = false
            ),
            RaniToolDefinition(
                name = "driving_mode_voice",
                displayName = "Driving Mode Voice",
                category = RaniToolCategory.DRIVING,
                description = "Announces callers/messages calmly while driving & sends short voice replies",
                parametersHint = "action (on/off/announce/reply/status), sender, text",
                enabled = false
            ),
            RaniToolDefinition(
                name = "call_screening_manage",
                displayName = "Call Screening",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Screens unknown callers, extracts who & why, and informs sir calmly",
                parametersHint = "action (screen/list), caller, reason",
                enabled = false
            ),
            RaniToolDefinition(
                name = "live_translation_speech",
                displayName = "Live Speech Translation (HI/UR/EN)",
                category = RaniToolCategory.AI_SEARCH,
                description = "Live speech translation across Hindi, Urdu, and English",
                parametersHint = "text, target_language (Hindi/Urdu/English)",
                enabled = false
            ),
            RaniToolDefinition(
                name = "calendar_reminder_manage",
                displayName = "Calendar & Reminders",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Adds & manages voice calendar events and timed reminders",
                parametersHint = "title, minutes_or_time",
                enabled = false
            ),
            RaniToolDefinition(
                name = "trip_log_maintenance",
                displayName = "Trip Log & Maintenance",
                category = RaniToolCategory.DRIVING,
                description = "Logs vehicle trips and reminds sir about oil/service maintenance",
                parametersHint = "action (log/add_reminder/check_due/report), vehicle, task, interval_km",
                enabled = false
            ),
            RaniToolDefinition(
                name = "voice_notes_accounts",
                displayName = "Voice Notes & Daily Accounts",
                category = RaniToolCategory.AI_SEARCH,
                description = "Records voice notes & tracks daily income/expense accounts",
                parametersHint = "mode (note/income/expense/summary), title, amount, details",
                enabled = false
            ),
            RaniToolDefinition(
                name = "get_live_weather",
                displayName = "Free Live Weather (Open-Meteo)",
                category = RaniToolCategory.AI_SEARCH,
                description = "Live temperature, humidity, wind & rain chance with no API key",
                parametersHint = "city",
                enabled = false
            ),
            RaniToolDefinition(
                name = "get_free_news_headlines",
                displayName = "Free News Headlines (RSS)",
                category = RaniToolCategory.AI_SEARCH,
                description = "Latest free public news headlines in EN/UR/HI",
                parametersHint = "topic, country (PK/IN/US), language (en/ur/hi)",
                enabled = false
            ),
            RaniToolDefinition(
                name = "search_wikipedia_free",
                displayName = "Free Wikipedia Search",
                category = RaniToolCategory.AI_SEARCH,
                description = "Fast encyclopedic summaries in EN/UR/HI with zero API cost",
                parametersHint = "query, language (en/ur/hi)",
                enabled = false
            ),
            RaniToolDefinition(
                name = "free_map_geocode_and_distance",
                displayName = "Free Maps & Distance (OSM/OSRM)",
                category = RaniToolCategory.DRIVING,
                description = "Free place coordinates, driving distance & ETA via OpenStreetMap",
                parametersHint = "origin, destination (optional)",
                enabled = false
            ),
            RaniToolDefinition(
                name = "convert_currency_free",
                displayName = "Free Currency Converter",
                category = RaniToolCategory.AI_SEARCH,
                description = "Free live exchange rates including PKR, INR, USD, SAR, AED, EUR",
                parametersHint = "amount, from, to",
                enabled = false
            ),
            RaniToolDefinition(
                name = "get_prayer_times_free",
                displayName = "Free Prayer Times (Aladhan)",
                category = RaniToolCategory.PHONE_SYSTEM,
                description = "Daily Fajr, Dhuhr, Asr, Maghrib & Isha times for any city",
                parametersHint = "city, country",
                enabled = false
            ),
            RaniToolDefinition(
                name = "lookup_dictionary_free",
                displayName = "Free English Dictionary",
                category = RaniToolCategory.AI_SEARCH,
                description = "Free word meaning, pronunciation & example sentence",
                parametersHint = "word",
                enabled = false
            ),
            RaniToolDefinition(
                name = "check_free_server_dns_uptime",
                displayName = "Free DNS & Uptime Monitor",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Cloudflare DoH DNS lookup + public HTTPS status/latency check",
                parametersHint = "host_or_url",
                enabled = false
            ),
            RaniToolDefinition(
                name = "search_free_wikimedia_image",
                displayName = "Free Public Image Search",
                category = RaniToolCategory.MEDIA_DOCS,
                description = "Searches free Creative Commons / public-domain Wikimedia images",
                parametersHint = "query",
                enabled = false
            ),
            RaniToolDefinition(
                name = "security_guard_check",
                displayName = "Security Guard & Voice Lock",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Owner-only voice lock, 2-step login, injection guard, intrusion alerts & auto lockdown",
                parametersHint = "action, server_id, input",
                enabled = false
            ),
            RaniToolDefinition(
                name = "customer_finder_scan",
                displayName = "Customer-Finding Engine",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Finds groups, communities & platforms for the live audio-video app (separate from 6 creators)",
                parametersHint = "query, platform",
                enabled = false
            ),
            RaniToolDefinition(
                name = "customer_dealing_handle",
                displayName = "Customer-Dealing Engine",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Explains app, coin & reseller benefits strictly inside sir's rules; escalates anything beyond",
                parametersHint = "customer, message",
                enabled = false
            ),
            RaniToolDefinition(
                name = "room_voices_floor",
                displayName = "Room Voices Engine (50 users)",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "Manages speaking turns & calls overlapping speakers by name, ID & mic number",
                parametersHint = "room_id, speakers",
                enabled = false
            ),
            RaniToolDefinition(
                name = "room_admin_manage",
                displayName = "Room Admin & 24/7 Support",
                category = RaniToolCategory.ENGINES_AGENTS,
                description = "24/7 room admin (UR/EN/AR/ZH/FIL + Urdu translation), agency rules & complaint escalation",
                parametersHint = "room_id_or_link, language, message",
                enabled = false
            )
        )
    }
}
