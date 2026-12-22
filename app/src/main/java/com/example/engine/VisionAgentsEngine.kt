package com.example.engine

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Engine 15: Vision Agents Engine
 *
 * Manages real-time multimodal visual agents for Camera Scene Watching,
 * Object/Product Inspection, Live Screen Copilot, and Visual Document Coaching.
 * Works on-demand: wakes the targeted Vision Agent when triggered or when
 * proactive vision is enabled, then returns to standby cleanly.
 */
class VisionAgentsEngine {

    private val _state = MutableStateFlow(
        VisionAgentsState(
            agents = defaultVisionAgents(),
            lastVisionSummary = "4 Vision Agents ready (On-Demand standby)"
        )
    )
    val state: StateFlow<VisionAgentsState> = _state.asStateFlow()

    fun syncStreamStatus(
        cameraOnline: Boolean,
        screenOnline: Boolean,
        proactiveWatching: Boolean
    ) {
        _state.update {
            it.copy(
                cameraStreamOnline = cameraOnline,
                screenShareOnline = screenOnline,
                proactiveWatching = proactiveWatching
            )
        }
    }

    fun toggleVisionAgent(agentId: String, enabled: Boolean) {
        _state.update { current ->
            val updated = current.agents.map { ag ->
                if (ag.id == agentId) {
                    ag.copy(
                        enabled = enabled,
                        lastInsight = if (enabled) "Armed & waiting for frame" else "Standby (On-Demand)"
                    )
                } else {
                    ag
                }
            }
            current.copy(
                agents = updated,
                lastVisionSummary = "Vision Agent '$agentId' ${if (enabled) "armed" else "set to standby"}"
            )
        }
    }

    suspend fun inspectFrameWithAgent(
        agentId: String,
        frame: Bitmap?,
        sourceLabel: String,
        prompt: String,
        analyzer: suspend (Bitmap, String) -> String
    ): VisionObservationLog {
        val cleanPrompt = prompt.trim()
        val now = System.currentTimeMillis()
        val target = _state.value.agents.firstOrNull { it.id == agentId } ?: _state.value.agents.first()

        if (frame == null) {
            val missing = VisionObservationLog(
                id = UUID.randomUUID().toString(),
                agentTitle = target.role.title,
                sourceLabel = sourceLabel,
                insight = "No active $sourceLabel frame — enable Camera Share, Screen Share, or pick an image first.",
                latencyMs = 0L,
                timestampMs = now
            )
            _state.update { current ->
                current.copy(
                    lastVisionSummary = missing.insight,
                    observations = (listOf(missing) + current.observations).take(25)
                )
            }
            return missing
        }

        _state.update { current ->
            current.copy(
                isInspecting = true,
                activeAgentId = target.id,
                agents = current.agents.map { ag ->
                    if (ag.id == target.id) {
                        ag.copy(enabled = true, activeNow = true, lastInsight = "Inspecting $sourceLabel…")
                    } else {
                        ag
                    }
                },
                lastVisionSummary = "${target.role.title} inspecting $sourceLabel…"
            )
        }

        val focusedInstruction = buildString {
            appendLine("[Vision Agent: ${target.role.title} — ${target.role.subtitle}]")
            when (target.role) {
                VisionAgentRole.SCENE_WATCHER ->
                    appendLine("Describe surroundings, obstacles, lighting, movement hazards, and key scene context.")
                VisionAgentRole.OBJECT_INSPECTOR ->
                    appendLine("Identify primary objects, product names, visible text/prices/QR hints, and practical details.")
                VisionAgentRole.SCREEN_COPILOT ->
                    appendLine("Read the shared app screen UI, spot any errors or important controls, and give the clearest next tap.")
                VisionAgentRole.DOC_VISUAL_COACH ->
                    appendLine("Summarize the document/page content shown and list 2-3 clear step-by-step actions.")
            }
            if (cleanPrompt.isNotBlank()) {
                appendLine("User request: $cleanPrompt")
            }
        }.trim()

        val startMs = System.currentTimeMillis()
        return try {
            val insight = analyzer(frame, focusedInstruction).trim().ifBlank { "Frame analyzed." }
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val obs = VisionObservationLog(
                id = UUID.randomUUID().toString(),
                agentTitle = target.role.title,
                sourceLabel = sourceLabel,
                insight = insight,
                latencyMs = elapsed,
                timestampMs = System.currentTimeMillis()
            )
            _state.update { current ->
                current.copy(
                    isInspecting = false,
                    activeAgentId = null,
                    totalInspections = current.totalInspections + 1,
                    lastVisionSummary = "${target.role.title}: ${insight.take(120)}",
                    agents = current.agents.map { ag ->
                        if (ag.id == target.id) {
                            ag.copy(
                                activeNow = false,
                                enabled = current.proactiveWatching,
                                inspectionsCount = ag.inspectionsCount + 1,
                                lastInsight = insight.take(90),
                                lastUpdatedMs = obs.timestampMs
                            )
                        } else {
                            ag
                        }
                    },
                    observations = (listOf(obs) + current.observations).take(25)
                )
            }
            obs
        } catch (e: CancellationException) {
            _state.update { current ->
                current.copy(
                    isInspecting = false,
                    activeAgentId = null,
                    agents = current.agents.map { it.copy(activeNow = false) }
                )
            }
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val errMsg = e.localizedMessage ?: "Vision inspection failed"
            val obs = VisionObservationLog(
                id = UUID.randomUUID().toString(),
                agentTitle = target.role.title,
                sourceLabel = sourceLabel,
                insight = "Error: $errMsg",
                latencyMs = elapsed,
                timestampMs = System.currentTimeMillis()
            )
            _state.update { current ->
                current.copy(
                    isInspecting = false,
                    activeAgentId = null,
                    lastVisionSummary = obs.insight,
                    agents = current.agents.map { it.copy(activeNow = false) },
                    observations = (listOf(obs) + current.observations).take(25)
                )
            }
            obs
        }
    }

    fun resolveAgentId(query: String): String {
        val q = query.trim().lowercase()
        return when {
            q.contains("object") || q.contains("product") || q.contains("label") -> "vision_object_inspector"
            q.contains("screen") || q.contains("ui") || q.contains("copilot") -> "vision_screen_copilot"
            q.contains("doc") || q.contains("pdf") || q.contains("coach") -> "vision_doc_coach"
            else -> "vision_scene_watcher"
        }
    }

    companion object {
        fun defaultVisionAgents(): List<VisionAgentProfile> = listOf(
            VisionAgentProfile(
                id = "vision_scene_watcher",
                role = VisionAgentRole.SCENE_WATCHER,
                lastInsight = "Standby (On-Demand)"
            ),
            VisionAgentProfile(
                id = "vision_object_inspector",
                role = VisionAgentRole.OBJECT_INSPECTOR,
                lastInsight = "Standby (On-Demand)"
            ),
            VisionAgentProfile(
                id = "vision_screen_copilot",
                role = VisionAgentRole.SCREEN_COPILOT,
                lastInsight = "Standby (On-Demand)"
            ),
            VisionAgentProfile(
                id = "vision_doc_coach",
                role = VisionAgentRole.DOC_VISUAL_COACH,
                lastInsight = "Standby (On-Demand)"
            )
        )
    }
}
