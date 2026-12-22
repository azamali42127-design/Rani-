package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Calendar
import java.util.UUID

/**
 * Engine 18: Proactive Anticipation Engine
 *
 * - Asleep by default (autoProactiveEnabled = false), EXCEPT urgent triggers
 *   (server crash, hack attempt / security alert) which stay on auto.
 * - Supports quiet hours window & max proactive spoken messages per hour.
 * - Urgent alerts initiate voice call & retry until acknowledged; normal alerts
 *   speak only when user is not already on a call.
 * - Keeps a daily log of everything Rani spoke on her own today.
 */
class ProactiveEngine {

    private val _state = MutableStateFlow(ProactiveEngineState())
    val state: StateFlow<ProactiveEngineState> = _state.asStateFlow()

    private val spokenTimestampsMs = mutableListOf<Long>()

    data class ProactiveContextSignals(
        val hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        val batteryPercent: Int = 100,
        val isCharging: Boolean = false,
        val internetConnected: Boolean = true,
        val serverCrashedOrUnreachable: Boolean = false,
        val freeMinutesRunningLow: Boolean = false,
        val coinSellerSuspiciousActivity: Boolean = false,
        val securityAlertMessage: String = "",
        val unreadWhatsAppCount: Int = 0,
        val missedCallsCount: Int = 0,
        val pendingChecklistCount: Int = 0,
        val dueFollowUpCount: Int = 0,
        val isDrivingTripActive: Boolean = false,
        val drivingSilenceMinutes: Int = 0,
        val isCurrentlyOnCall: Boolean = false,
        val userEmotion: RaniEmotionState = RaniEmotionState.CARING,
        val memoriesCount: Int = 0
    )

    data class EvaluationDispatchResult(
        val suggestions: List<ProactiveSuggestion>,
        val urgentCallToInitiate: String? = null,
        val normalSpokenMessage: String? = null
    )

    fun setAutoProactiveEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                autoProactiveEnabled = enabled,
                contextSummary = if (enabled) {
                    "Proactive Radar ON • Quiet ${formatHour(it.quietStartHour)}–${formatHour(it.quietEndHour)} • Max ${it.maxPerHour}/hr"
                } else {
                    "Asleep (server crash & security alerts stay auto)"
                }
            )
        }
    }

    fun updatePolicySettings(quietStartHour: Int, quietEndHour: Int, maxPerHour: Int) {
        val qs = quietStartHour.coerceIn(0, 23)
        val qe = quietEndHour.coerceIn(0, 23)
        val maxHr = maxPerHour.coerceIn(1, 20)
        _state.update {
            it.copy(
                quietStartHour = qs,
                quietEndHour = qe,
                maxPerHour = maxHr,
                contextSummary = if (it.autoProactiveEnabled) {
                    "Proactive Radar ON • Quiet ${formatHour(qs)}–${formatHour(qe)} • Max $maxHr/hr"
                } else {
                    "Asleep • Quiet ${formatHour(qs)}–${formatHour(qe)} • Max $maxHr/hr"
                }
            )
        }
    }

    fun acknowledgeUrgentCall() {
        _state.update {
            it.copy(
                urgentCallPending = false,
                urgentCallReason = "",
                urgentRetryAttempts = 0
            )
        }
    }

    fun incrementUrgentRetry() {
        _state.update {
            if (!it.urgentCallPending) it else it.copy(urgentRetryAttempts = it.urgentRetryAttempts + 1)
        }
    }

    fun evaluateContext(signals: ProactiveContextSignals): List<ProactiveSuggestion> {
        return evaluateAndDispatch(signals, nowMs = System.currentTimeMillis()).suggestions
    }

    fun evaluateAndDispatch(
        signals: ProactiveContextSignals,
        nowMs: Long = System.currentTimeMillis()
    ): EvaluationDispatchResult {
        _state.update { it.copy(isEvaluating = true) }
        val generated = buildSuggestions(signals, nowMs)
        val currentState = _state.value

        pruneOldHourlyTimestamps(nowMs)
        val quietNow = isWithinQuietHours(signals.hourOfDay, currentState.quietStartHour, currentState.quietEndHour)
        val withinCap = spokenTimestampsMs.size < currentState.maxPerHour

        var urgentCallText: String? = null
        var normalSpokenText: String? = null
        val newSpokenRecords = mutableListOf<ProactiveSpokenRecord>()

        val urgentCandidate = generated.firstOrNull { it.requiresUrgentCall }
        if (urgentCandidate != null) {
            urgentCallText = "Yes sir, urgent alert: ${urgentCandidate.title}. ${urgentCandidate.rationale}"
            newSpokenRecords += ProactiveSpokenRecord(
                id = UUID.randomUUID().toString(),
                title = urgentCandidate.title,
                spokenText = urgentCallText,
                urgentCall = true,
                timestampMs = nowMs
            )
        } else if (currentState.autoProactiveEnabled && !quietNow && withinCap && !signals.isCurrentlyOnCall) {
            val normalCandidate = generated.firstOrNull { !it.requiresUrgentCall }
            if (normalCandidate != null) {
                normalSpokenText = "Yes sir, ${normalCandidate.title}. ${normalCandidate.rationale}"
                spokenTimestampsMs += nowMs
                newSpokenRecords += ProactiveSpokenRecord(
                    id = UUID.randomUUID().toString(),
                    title = normalCandidate.title,
                    spokenText = normalSpokenText,
                    urgentCall = false,
                    timestampMs = nowMs
                )
            }
        }

        _state.update { current ->
            val keptHandled = current.suggestions.filter { it.status != "Pending" }.take(6)
            val merged = (generated + keptHandled).distinctBy { it.actionTargetTool + ":" + it.title }.take(12)
            current.copy(
                isEvaluating = false,
                spokenThisHour = spokenTimestampsMs.size,
                urgentCallPending = urgentCallText != null || current.urgentCallPending,
                urgentCallReason = urgentCallText ?: current.urgentCallReason,
                urgentRetryAttempts = if (urgentCallText != null) current.urgentRetryAttempts + 1 else current.urgentRetryAttempts,
                contextSummary = buildString {
                    append(if (current.autoProactiveEnabled) "Radar ON" else "Asleep")
                    if (quietNow) append(" (Quiet Hours)")
                    append(" • ${spokenTimestampsMs.size}/${current.maxPerHour} this hr")
                    append(" • ${signals.unreadWhatsAppCount} msgs • ${signals.dueFollowUpCount} follow-ups")
                },
                suggestions = merged,
                spokenTodayLogs = (newSpokenRecords + current.spokenTodayLogs).take(30),
                totalTriggered = current.totalTriggered + generated.size,
                lastEvaluatedAtMs = nowMs
            )
        }

        return EvaluationDispatchResult(
            suggestions = generated,
            urgentCallToInitiate = urgentCallText,
            normalSpokenMessage = normalSpokenText
        )
    }

    fun recordAutonomousSpeech(title: String, spokenText: String, urgentCall: Boolean = false) {
        val now = System.currentTimeMillis()
        pruneOldHourlyTimestamps(now)
        if (!urgentCall) {
            spokenTimestampsMs += now
        }
        val rec = ProactiveSpokenRecord(
            id = UUID.randomUUID().toString(),
            title = title,
            spokenText = spokenText,
            urgentCall = urgentCall,
            timestampMs = now
        )
        _state.update {
            it.copy(
                spokenThisHour = spokenTimestampsMs.size,
                spokenTodayLogs = (listOf(rec) + it.spokenTodayLogs).take(30)
            )
        }
    }

    fun markSuggestionExecuted(suggestionId: String) {
        _state.update { current ->
            current.copy(
                totalAccepted = current.totalAccepted + 1,
                suggestions = current.suggestions.map { s ->
                    if (s.id == suggestionId) s.copy(status = "Executed") else s
                }
            )
        }
    }

    fun dismissSuggestion(suggestionId: String) {
        _state.update { current ->
            current.copy(
                suggestions = current.suggestions.map { s ->
                    if (s.id == suggestionId) s.copy(status = "Dismissed") else s
                }
            )
        }
    }

    private fun pruneOldHourlyTimestamps(nowMs: Long) {
        val oneHourAgo = nowMs - 3_600_000L
        spokenTimestampsMs.removeAll { it < oneHourAgo }
    }

    companion object {
        fun isWithinQuietHours(hourOfDay: Int, quietStartHour: Int, quietEndHour: Int): Boolean {
            val h = hourOfDay.coerceIn(0, 23)
            val s = quietStartHour.coerceIn(0, 23)
            val e = quietEndHour.coerceIn(0, 23)
            if (s == e) return false
            return if (s < e) {
                h in s until e
            } else {
                h >= s || h < e
            }
        }

        fun formatHour(hour: Int): String = "${hour.coerceIn(0, 23).toString().padStart(2, '0')}:00"

        fun buildSuggestions(
            signals: ProactiveContextSignals,
            now: Long = System.currentTimeMillis()
        ): List<ProactiveSuggestion> {
            val out = mutableListOf<ProactiveSuggestion>()

            if (signals.serverCrashedOrUnreachable) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "URGENT: AI Server Crash / Down Detected",
                    rationale = "Auto self-recovery triggered and calling sir until answered.",
                    suggestedActionLabel = "Auto Heal Server",
                    actionTargetTool = "run_self_recovery",
                    actionPayload = "server_crash_auto",
                    priority = ProactivePriority.HIGH,
                    requiresUrgentCall = true,
                    bypassesQuietHours = true,
                    createdAtMs = now
                )
            }

            if (signals.coinSellerSuspiciousActivity || signals.securityAlertMessage.isNotBlank()) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "URGENT: Security / Coin Portal Alert",
                    rationale = signals.securityAlertMessage.ifBlank {
                        "Suspicious activity detected on the coin seller portal — automatic security lockdown active."
                    },
                    suggestedActionLabel = "Lockdown & Check",
                    actionTargetTool = "run_self_recovery",
                    actionPayload = "security_lockdown",
                    priority = ProactivePriority.HIGH,
                    requiresUrgentCall = true,
                    bypassesQuietHours = true,
                    createdAtMs = now
                )
            }

            if (signals.freeMinutesRunningLow) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "Free Live Minutes Running Low",
                    rationale = "Switching idle tools to On-Demand standby to preserve remaining minutes.",
                    suggestedActionLabel = "Enable On-Demand",
                    actionTargetTool = "set_on_demand_auto_mode",
                    actionPayload = "true",
                    priority = ProactivePriority.HIGH,
                    createdAtMs = now
                )
            }

            if (!signals.isCharging && signals.batteryPercent <= 25) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "Low Battery (${signals.batteryPercent}%) — Switch to On-Demand Auto",
                    rationale = "Conserve power by keeping all background tools asleep.",
                    suggestedActionLabel = "Enable On-Demand",
                    actionTargetTool = "set_on_demand_auto_mode",
                    actionPayload = "true",
                    priority = ProactivePriority.HIGH,
                    createdAtMs = now
                )
            }

            if (signals.unreadWhatsAppCount > 0 || signals.missedCallsCount > 0) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "${signals.unreadWhatsAppCount} Unread Msg(s) • ${signals.missedCallsCount} Missed Call(s)",
                    rationale = "Rani can read important messages or draft replies in your style, sir.",
                    suggestedActionLabel = "Read Alerts",
                    actionTargetTool = "read_whatsapp_and_alerts",
                    actionPayload = "5",
                    priority = ProactivePriority.HIGH,
                    createdAtMs = now
                )
            }

            if (signals.dueFollowUpCount > 0) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "${signals.dueFollowUpCount} Promised Follow-Up Reminder(s) Due",
                    rationale = "You promised to follow up with someone today, sir.",
                    suggestedActionLabel = "Review Follow-Ups",
                    actionTargetTool = "followup_reminder_manage",
                    actionPayload = "list",
                    priority = ProactivePriority.MEDIUM,
                    createdAtMs = now
                )
            }

            if (signals.isDrivingTripActive && signals.drivingSilenceMinutes >= 8) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "Long Silence While Driving (${signals.drivingSilenceMinutes} min)",
                    rationale = "Everything calm on the road, sir? Tap for quick telemetry or stay hands-free.",
                    suggestedActionLabel = "Driving Check",
                    actionTargetTool = "driving_mode_voice",
                    actionPayload = "status",
                    priority = ProactivePriority.MEDIUM,
                    createdAtMs = now
                )
            } else if (signals.isDrivingTripActive) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "Active Ride / Drive Trip Detected",
                    rationale = "View live distance, speed, fuel & toll expense summary.",
                    suggestedActionLabel = "Driving Report",
                    actionTargetTool = "get_driving_report",
                    actionPayload = "",
                    priority = ProactivePriority.HIGH,
                    createdAtMs = now
                )
            }

            if (signals.pendingChecklistCount > 0) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "${signals.pendingChecklistCount} Pending Task(s) on Checklist",
                    rationale = "Run Morning Brief or organize today's tasks, sir.",
                    suggestedActionLabel = "Morning Brief",
                    actionTargetTool = "morning_brief_run",
                    actionPayload = "",
                    priority = ProactivePriority.MEDIUM,
                    createdAtMs = now
                )
            }

            if (signals.hourOfDay in 6..10 && out.none { it.actionTargetTool == "morning_brief_run" }) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "Morning Brief Ready, sir",
                    rationale = "Speak weather, route traffic, important messages, and today's tasks.",
                    suggestedActionLabel = "Speak Morning Brief",
                    actionTargetTool = "morning_brief_run",
                    actionPayload = "",
                    priority = ProactivePriority.LOW,
                    createdAtMs = now
                )
            }

            if (!signals.internetConnected) {
                out += ProactiveSuggestion(
                    id = UUID.randomUUID().toString(),
                    title = "Network Disconnected — Reconnect Live Stream",
                    rationale = "Probe endpoints and restore Rani's cloud session when signal returns.",
                    suggestedActionLabel = "Probe Servers",
                    actionTargetTool = "server_management_control",
                    actionPayload = "probe_all",
                    priority = ProactivePriority.HIGH,
                    createdAtMs = now
                )
            }

            return out
        }
    }
}
