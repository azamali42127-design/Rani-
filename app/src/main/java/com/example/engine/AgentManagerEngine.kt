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

/**
 * Engine 11: Agent Manager Engine
 *
 * Manages lifecycle, concurrency limits, priority levels, pause/resume controls,
 * live status synchronization, and task dispatch across all 12 Rani AI Agents
 * (6 Creator Studio Agents + 6 Assistant & Telemetry Agents).
 */
class AgentManagerEngine(
    private val onBanner: (String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(
        recomputeSummary(
            AgentManagerState(
                agents = defaultManagedAgents(),
                maxConcurrentAgents = 4,
                lastPolicyNote = "19 Agents registered • Concurrency cap 4"
            )
        )
    )
    val state: StateFlow<AgentManagerState> = _state.asStateFlow()

    fun setMaxConcurrency(limit: Int) {
        val clamped = limit.coerceIn(1, 8)
        _state.update { current ->
            recomputeSummary(
                current.copy(
                    maxConcurrentAgents = clamped,
                    lastPolicyNote = "Max concurrent agents set to $clamped"
                )
            )
        }
    }

    fun toggleAgentEnabled(agentId: String, enabled: Boolean) {
        _state.update { current ->
            val updatedAgents = current.agents.map { agent ->
                if (agent.id == agentId) {
                    val nextStatus = if (!enabled) {
                        ManagedAgentStatus.PAUSED
                    } else if (agent.status == ManagedAgentStatus.PAUSED) {
                        ManagedAgentStatus.IDLE
                    } else {
                        agent.status
                    }
                    agent.copy(
                        enabled = enabled,
                        status = nextStatus,
                        lastRunSummary = if (enabled) "Enabled" else "Paused by Agent Manager"
                    )
                } else {
                    agent
                }
            }
            recomputeSummary(
                current.copy(
                    agents = updatedAgents,
                    lastPolicyNote = "Updated agent '$agentId' -> ${if (enabled) "Enabled" else "Paused"}"
                )
            )
        }
    }

    fun setAgentPriority(agentId: String, priority: ManagedAgentPriority) {
        _state.update { current ->
            val updatedAgents = current.agents.map { agent ->
                if (agent.id == agentId) agent.copy(priority = priority) else agent
            }
            recomputeSummary(
                current.copy(
                    agents = updatedAgents,
                    lastPolicyNote = "Priority for '$agentId' set to ${priority.label}"
                )
            )
        }
    }

    fun restartAgent(agentId: String) {
        _state.update { current ->
            val updatedAgents = current.agents.map { agent ->
                if (agent.id == agentId) {
                    agent.copy(
                        enabled = true,
                        status = ManagedAgentStatus.IDLE,
                        lastRunSummary = "Restarted cleanly",
                        lastActiveMs = System.currentTimeMillis()
                    )
                } else {
                    agent
                }
            }
            recomputeSummary(
                current.copy(
                    agents = updatedAgents,
                    lastPolicyNote = "Restarted agent '$agentId'"
                )
            )
        }
    }

    fun pauseAllAgents(reason: String = "All agents paused by policy") {
        _state.update { current ->
            val updated = current.agents.map { agent ->
                agent.copy(
                    enabled = false,
                    status = ManagedAgentStatus.PAUSED,
                    lastRunSummary = reason
                )
            }
            recomputeSummary(current.copy(agents = updated, activeAgentId = null, lastPolicyNote = reason))
        }
    }

    fun resumeAllAgents(reason: String = "All agents resumed") {
        _state.update { current ->
            val updated = current.agents.map { agent ->
                agent.copy(
                    enabled = true,
                    status = if (agent.status == ManagedAgentStatus.PAUSED) ManagedAgentStatus.IDLE else agent.status,
                    lastRunSummary = "Ready"
                )
            }
            recomputeSummary(current.copy(agents = updated, lastPolicyNote = reason))
        }
    }

    fun setAutoOnDemandIsolation(enabled: Boolean) {
        _state.update { current ->
            val updated = if (enabled) {
                current.agents.map { agent ->
                    if (agent.status == ManagedAgentStatus.RUNNING) {
                        agent
                    } else {
                        agent.copy(
                            enabled = false,
                            status = ManagedAgentStatus.PAUSED,
                            lastRunSummary = "Auto-standby (wakes only when called)"
                        )
                    }
                }
            } else {
                current.agents.map { agent ->
                    agent.copy(
                        enabled = true,
                        status = if (agent.status == ManagedAgentStatus.PAUSED) ManagedAgentStatus.IDLE else agent.status,
                        lastRunSummary = "Ready"
                    )
                }
            }
            recomputeSummary(
                current.copy(
                    agents = updated,
                    autoOnDemandIsolation = enabled,
                    lastPolicyNote = if (enabled) {
                        "On-Demand Isolation ON — only active agent runs, rest paused"
                    } else {
                        "All managed agents online"
                    }
                )
            )
        }
    }

    fun pauseLowPriorityAgents() {
        _state.update { current ->
            val updated = current.agents.map { agent ->
                if (agent.priority == ManagedAgentPriority.LOW) {
                    agent.copy(
                        enabled = false,
                        status = ManagedAgentStatus.PAUSED,
                        lastRunSummary = "Eco standby pause"
                    )
                } else {
                    agent
                }
            }
            recomputeSummary(
                current.copy(
                    agents = updated,
                    lastPolicyNote = "Paused low-priority agents for Eco Standby"
                )
            )
        }
    }

    fun syncCreatorAgentStatuses(
        items: List<CreatorAgentStatusItem>,
        isPipelineRunning: Boolean
    ) {
        val now = System.currentTimeMillis()
        _state.update { current ->
            val mapByRole = items.associateBy { creatorIdFor(it.role) }
            val updated = current.agents.map { agent ->
                val synced = mapByRole[agent.id] ?: return@map agent
                val nextStatus = when {
                    !agent.enabled -> ManagedAgentStatus.PAUSED
                    synced.isRunning -> ManagedAgentStatus.RUNNING
                    synced.statusLabel.contains("Fail", ignoreCase = true) ||
                        synced.statusLabel.contains("Error", ignoreCase = true) -> ManagedAgentStatus.ERROR
                    else -> ManagedAgentStatus.IDLE
                }
                agent.copy(
                    status = nextStatus,
                    lastRunSummary = if (synced.detail.isNotBlank()) synced.detail else synced.statusLabel,
                    lastActiveMs = if (synced.isRunning) now else agent.lastActiveMs
                )
            }
            recomputeSummary(
                current.copy(
                    agents = updated,
                    isDispatching = isPipelineRunning || updated.any { it.status == ManagedAgentStatus.RUNNING }
                )
            )
        }
    }

    fun findAgentByQuery(query: String): ManagedAgentProfile? {
        val q = query.trim().lowercase()
        if (q.isBlank()) return _state.value.agents.firstOrNull { it.enabled }
        return _state.value.agents.firstOrNull { agent ->
            agent.id.lowercase() == q ||
                agent.name.lowercase().contains(q) ||
                agent.roleTitle.lowercase().contains(q)
        }
    }

    suspend fun dispatchTask(
        agentId: String,
        taskPrompt: String,
        guardCheck: () -> String? = { null },
        runner: suspend (String) -> String
    ): AgentDispatchLog {
        val cleanPrompt = taskPrompt.trim().ifBlank { "Standard agent task" }
        val now = System.currentTimeMillis()
        val snapshot = _state.value
        val target = snapshot.agents.firstOrNull { it.id == agentId }

        if (target == null) {
            return recordBlockedLog(agentId, agentId, cleanPrompt, "Unknown agent '$agentId'", now)
        }

        val guardError = guardCheck()
        if (guardError != null) {
            return recordBlockedLog(target.id, target.name, cleanPrompt, guardError, now)
        }

        val isolated = snapshot.autoOnDemandIsolation
        if (!isolated && (!target.enabled || target.status == ManagedAgentStatus.PAUSED)) {
            return recordBlockedLog(
                target.id,
                target.name,
                cleanPrompt,
                "${target.name} is paused. Enable or resume it first.",
                now
            )
        }

        val runningNow = snapshot.agents.count { it.status == ManagedAgentStatus.RUNNING }
        if (runningNow >= snapshot.maxConcurrentAgents) {
            return recordBlockedLog(
                target.id,
                target.name,
                cleanPrompt,
                "Concurrency cap reached ($runningNow/${snapshot.maxConcurrentAgents} running).",
                now
            )
        }

        _state.update { current ->
            val marked = current.agents.map {
                when {
                    it.id == agentId -> it.copy(
                        enabled = true,
                        status = ManagedAgentStatus.RUNNING,
                        lastRunSummary = "Running: ${cleanPrompt.take(48)}",
                        lastActiveMs = now
                    )
                    isolated -> it.copy(
                        enabled = false,
                        status = ManagedAgentStatus.PAUSED,
                        lastRunSummary = "Paused while ${target.name} runs"
                    )
                    else -> it
                }
            }
            recomputeSummary(
                current.copy(
                    agents = marked,
                    activeAgentId = agentId,
                    isDispatching = true
                )
            )
        }

        val startMs = System.currentTimeMillis()
        return try {
            val outcome = runner(cleanPrompt).trim().ifBlank { "${target.name} completed task." }
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val log = AgentDispatchLog(
                id = UUID.randomUUID().toString(),
                agentId = target.id,
                agentName = target.name,
                taskPrompt = cleanPrompt,
                outcome = outcome,
                succeeded = true,
                durationMs = elapsed,
                timestampMs = System.currentTimeMillis()
            )
            _state.update { current ->
                val stayIsolated = current.autoOnDemandIsolation
                val finished = current.agents.map {
                    if (it.id == agentId) {
                        it.copy(
                            enabled = !stayIsolated && it.enabled,
                            status = if (stayIsolated || !it.enabled) ManagedAgentStatus.PAUSED else ManagedAgentStatus.IDLE,
                            tasksCompleted = it.tasksCompleted + 1,
                            lastRunSummary = outcome.take(70),
                            lastActiveMs = System.currentTimeMillis()
                        )
                    } else it
                }
                recomputeSummary(
                    current.copy(
                        agents = finished,
                        activeAgentId = null,
                        totalDispatched = current.totalDispatched + 1,
                        totalSucceeded = current.totalSucceeded + 1,
                        lastPolicyNote = if (stayIsolated) {
                            "✓ ${target.name} finished (${elapsed}ms) & auto-paused"
                        } else {
                            "✓ ${target.name} finished in ${elapsed}ms"
                        },
                        logs = (listOf(log) + current.logs).take(30)
                    )
                )
            }
            onBanner("✓ ${target.name}: ${outcome.take(60)}")
            log
        } catch (e: CancellationException) {
            _state.update { current ->
                val stayIsolated = current.autoOnDemandIsolation
                val reset = current.agents.map {
                    if (it.id == agentId) {
                        it.copy(
                            enabled = !stayIsolated && it.enabled,
                            status = if (stayIsolated) ManagedAgentStatus.PAUSED else ManagedAgentStatus.IDLE
                        )
                    } else it
                }
                recomputeSummary(current.copy(agents = reset, activeAgentId = null))
            }
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val errMsg = e.localizedMessage ?: "Agent execution error"
            val log = AgentDispatchLog(
                id = UUID.randomUUID().toString(),
                agentId = target.id,
                agentName = target.name,
                taskPrompt = cleanPrompt,
                outcome = errMsg,
                succeeded = false,
                durationMs = elapsed,
                timestampMs = System.currentTimeMillis()
            )
            _state.update { current ->
                val stayIsolated = current.autoOnDemandIsolation
                val errored = current.agents.map {
                    if (it.id == agentId) {
                        it.copy(
                            enabled = !stayIsolated && it.enabled,
                            status = if (stayIsolated) ManagedAgentStatus.PAUSED else ManagedAgentStatus.ERROR,
                            tasksFailed = it.tasksFailed + 1,
                            lastRunSummary = "Failed: ${errMsg.take(60)}",
                            lastActiveMs = System.currentTimeMillis()
                        )
                    } else it
                }
                recomputeSummary(
                    current.copy(
                        agents = errored,
                        activeAgentId = null,
                        totalDispatched = current.totalDispatched + 1,
                        totalFailed = current.totalFailed + 1,
                        lastPolicyNote = "⚠ ${target.name} failed: ${errMsg.take(50)}",
                        logs = (listOf(log) + current.logs).take(30)
                    )
                )
            }
            log
        }
    }

    private fun recordBlockedLog(
        agentId: String,
        agentName: String,
        taskPrompt: String,
        reason: String,
        timestampMs: Long
    ): AgentDispatchLog {
        val log = AgentDispatchLog(
            id = UUID.randomUUID().toString(),
            agentId = agentId,
            agentName = agentName,
            taskPrompt = taskPrompt,
            outcome = reason,
            succeeded = false,
            durationMs = 0L,
            timestampMs = timestampMs
        )
        _state.update { current ->
            recomputeSummary(
                current.copy(
                    totalDispatched = current.totalDispatched + 1,
                    totalFailed = current.totalFailed + 1,
                    lastPolicyNote = "Blocked: $reason",
                    logs = (listOf(log) + current.logs).take(30)
                )
            )
        }
        return log
    }

    fun release() {
        scope.cancel()
    }

    companion object {
        fun creatorIdFor(role: CreatorAgentRole): String = when (role) {
            CreatorAgentRole.RESEARCHER -> "creator_researcher"
            CreatorAgentRole.COMPETITOR -> "creator_competitor"
            CreatorAgentRole.VIDEO_MAKER -> "creator_video_maker"
            CreatorAgentRole.VIDEO_EDITING -> "creator_video_editor"
            CreatorAgentRole.APPROVAL -> "creator_approval"
            CreatorAgentRole.AUTO_UPLOAD -> "creator_auto_upload"
        }

        private fun recomputeSummary(state: AgentManagerState): AgentManagerState {
            val active = state.agents.count { it.enabled && it.status != ManagedAgentStatus.PAUSED }
            val paused = state.agents.count { !it.enabled || it.status == ManagedAgentStatus.PAUSED }
            val running = state.agents.any { it.status == ManagedAgentStatus.RUNNING }
            return state.copy(
                activeCount = active,
                pausedCount = paused,
                isDispatching = running
            )
        }

        fun defaultManagedAgents(): List<ManagedAgentProfile> = listOf(
            ManagedAgentProfile(
                id = "creator_researcher",
                name = "Researcher Agent",
                roleTitle = "Viral Topics & Trend Discovery",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "creator_competitor",
                name = "Competitor Agent",
                roleTitle = "Daily Competitor Intel",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "creator_video_maker",
                name = "Video Maker Agent",
                roleTitle = "Hindi/Urdu Avatar & Script",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "creator_video_editor",
                name = "Video Editing Agent",
                roleTitle = "Music, SFX & Captions",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "creator_approval",
                name = "Approval Gate Agent",
                roleTitle = "Human/Auto Quality Review",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "creator_auto_upload",
                name = "Auto Upload Agent",
                roleTitle = "SEO Titles, Tags & Share",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.LOW
            ),
            ManagedAgentProfile(
                id = "agent_automation",
                name = "Automation Planner",
                roleTitle = "Multi-Step Goal & Schedule Execution",
                category = ManagedAgentCategory.AUTOMATION,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "agent_monitor",
                name = "System Monitor Agent",
                roleTitle = "Network, Server & RAM Health Sweeps",
                category = ManagedAgentCategory.TELEMETRY,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "agent_memory",
                name = "Memory Extractor",
                roleTitle = "Semantic Fact Indexing & Recall",
                category = ManagedAgentCategory.ASSISTANT,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "agent_voice_intel",
                name = "Voice & Bilingual Agent",
                roleTitle = "Urdu/English/Hindi Voice & Transcripts",
                category = ManagedAgentCategory.ASSISTANT,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "agent_mobile",
                name = "Mobile Action Agent",
                roleTitle = "Calls, WhatsApp, Alarms & Hardware",
                category = ManagedAgentCategory.AUTOMATION,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "agent_driving",
                name = "Driving Telemetry Agent",
                roleTitle = "GPS Trips, Fuel & Expense Reports",
                category = ManagedAgentCategory.TELEMETRY,
                priority = ManagedAgentPriority.LOW
            ),
            ManagedAgentProfile(
                id = "agent_writing",
                name = "Writing Agent",
                roleTitle = "Text, Messages & Document Drafting (Sleeps Until Needed)",
                category = ManagedAgentCategory.ASSISTANT,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "agent_document",
                name = "Document Agent",
                roleTitle = "Reads & Summarizes Docs/PDFs via DOCS_COACH",
                category = ManagedAgentCategory.ASSISTANT,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "agent_image",
                name = "Image Agent",
                roleTitle = "Image Generation & Editing via IMAGE_STUDIO",
                category = ManagedAgentCategory.CREATOR,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "agent_reminder",
                name = "Reminder Agent",
                roleTitle = "Alarms, Follow-Ups & Timed Reminders",
                category = ManagedAgentCategory.AUTOMATION,
                priority = ManagedAgentPriority.NORMAL
            ),
            ManagedAgentProfile(
                id = "agent_email",
                name = "Email Agent",
                roleTitle = "Gmail Compose Intent (Asks Before Sending)",
                category = ManagedAgentCategory.AUTOMATION,
                priority = ManagedAgentPriority.LOW
            ),
            ManagedAgentProfile(
                id = "agent_seeing",
                name = "Seeing Agent",
                roleTitle = "Bridge to VisionAgentsEngine (Camera & Screen)",
                category = ManagedAgentCategory.ASSISTANT,
                priority = ManagedAgentPriority.HIGH
            ),
            ManagedAgentProfile(
                id = "agent_doing",
                name = "Doing Agent",
                roleTitle = "Bridge to MobileAutomationEngine & ToolCallingEngine",
                category = ManagedAgentCategory.AUTOMATION,
                priority = ManagedAgentPriority.HIGH
            )
        )
    }
}
