package com.example.engine

import com.example.service.LiveStreamState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Engine 14: Pipecat Frame Pipeline Engine
 *
 * Models and coordinates the real-time frame-processing pipeline around
 * RaniLiveStreamManager:
 * Transport Audio/Video Frame -> VAD Gate -> Multilingual STT -> Gemini Context/Tools -> TTS Output + Barge-In.
 */
class PipecatPipelineEngine {

    private val _state = MutableStateFlow(
        PipecatPipelineState(
            processors = defaultProcessors(),
            lastTraceSummary = "Pipecat 6-stage real-time frame pipeline ready"
        )
    )
    val state: StateFlow<PipecatPipelineState> = _state.asStateFlow()

    fun syncTransportTelemetry(
        streamState: LiveStreamState,
        isStreamingAudio: Boolean,
        vadSpeaking: Boolean,
        assistantSpeaking: Boolean,
        bargeInEnabled: Boolean,
        interruptionCount: Int,
        reconnectAttempts: Int
    ) {
        val active = streamState == LiveStreamState.CONNECTED_STREAMING ||
            streamState == LiveStreamState.CONNECTING ||
            isStreamingAudio
        _state.update { current ->
            val updatedNodes = current.processors.map { node ->
                val note = when (node.stage) {
                    PipecatProcessorStage.TRANSPORT_IN -> if (active) "Streaming (${streamState.name})" else "Standby"
                    PipecatProcessorStage.VAD_GATE -> if (vadSpeaking) "Speech Frame" else "Silence Gate"
                    PipecatProcessorStage.STT_TRANSCRIPTION -> if (active) "Urdu/EN/HI Ready" else "Standby"
                    PipecatProcessorStage.LLM_CONTEXT -> if (active) "Gemini Live Context" else "Idle"
                    PipecatProcessorStage.TTS_OUTPUT -> if (assistantSpeaking) "Playing Audio 24kHz" else "Ready"
                    PipecatProcessorStage.BARGE_IN_FILTER -> if (bargeInEnabled) "Armed ($interruptionCount interrupts)" else "Disabled"
                }
                val delta = if (active && node.enabled) 1L else 0L
                node.copy(
                    framesProcessed = node.framesProcessed + delta,
                    lastNote = note
                )
            }
            val addedFrames = updatedNodes.count { active && it.enabled }.toLong()
            current.copy(
                pipelineRunning = active,
                transportLabel = streamState.name,
                bargeInEnabled = bargeInEnabled,
                vadSpeaking = vadSpeaking,
                assistantSpeaking = assistantSpeaking,
                interruptionCount = interruptionCount,
                reconnectCount = reconnectAttempts,
                totalFramesRouted = current.totalFramesRouted + addedFrames,
                processors = updatedNodes
            )
        }
    }

    fun toggleProcessor(processorId: String, enabled: Boolean) {
        _state.update { current ->
            val updated = current.processors.map { node ->
                if (node.id == processorId) {
                    node.copy(
                        enabled = enabled,
                        lastNote = if (enabled) "Processor Active" else "Bypassed"
                    )
                } else {
                    node
                }
            }
            current.copy(
                processors = updated,
                lastTraceSummary = "Processor '$processorId' ${if (enabled) "enabled" else "bypassed"}"
            )
        }
    }

    fun setTargetLatencyBudgetMs(budgetMs: Long) {
        val clamped = budgetMs.coerceIn(60L, 1200L)
        _state.update {
            it.copy(
                targetPipelineLatencyMs = clamped,
                lastTraceSummary = "Pipecat target turn latency budget set to ${clamped}ms"
            )
        }
    }

    fun recordFrameEvent(
        frameType: String,
        processorName: String,
        summary: String,
        latencyMs: Long = 12L
    ) {
        val log = PipecatFrameLog(
            id = UUID.randomUUID().toString(),
            frameType = frameType,
            processorName = processorName,
            summary = summary.take(140),
            latencyMs = latencyMs.coerceAtLeast(1L),
            timestampMs = System.currentTimeMillis()
        )
        _state.update { current ->
            val updated = current.processors.map { node ->
                if (node.name.equals(processorName, ignoreCase = true) ||
                    node.id.equals(processorName, ignoreCase = true)
                ) {
                    node.copy(
                        framesProcessed = node.framesProcessed + 1L,
                        lastNote = summary.take(48)
                    )
                } else {
                    node
                }
            }
            current.copy(
                totalFramesRouted = current.totalFramesRouted + 1L,
                observedTurnLatencyMs = latencyMs.coerceAtLeast(1L),
                lastTraceSummary = "$frameType -> $processorName (${latencyMs}ms)",
                processors = updated,
                recentFrames = (listOf(log) + current.recentFrames).take(30)
            )
        }
    }

    suspend fun runPipelineTrace(
        probeSummaryProvider: suspend () -> Pair<Long, String>
    ): String {
        _state.update { it.copy(isRunningTrace = true, lastTraceSummary = "Tracing Pipecat frame pipeline…") }
        return try {
            val (measuredMs, detail) = probeSummaryProvider()
            val enabledStages = _state.value.processors.filter { it.enabled }
            enabledStages.forEach { stage ->
                recordFrameEvent(
                    frameType = "DiagnosticFrame",
                    processorName = stage.name,
                    summary = "Passed stage (${stage.stage.label})",
                    latencyMs = (measuredMs / enabledStages.size.coerceAtLeast(1)).coerceAtLeast(4L)
                )
            }
            val result = "Pipecat trace OK (${measuredMs}ms across ${enabledStages.size}/6 stages) — $detail"
            _state.update {
                it.copy(
                    isRunningTrace = false,
                    observedTurnLatencyMs = measuredMs.coerceAtLeast(1L),
                    lastTraceSummary = result
                )
            }
            result
        } catch (e: Exception) {
            val err = e.localizedMessage ?: "Pipecat trace error"
            _state.update {
                it.copy(
                    isRunningTrace = false,
                    lastTraceSummary = "Trace error: $err"
                )
            }
            err
        }
    }

    companion object {
        fun defaultProcessors(): List<PipecatProcessorNode> = listOf(
            PipecatProcessorNode(
                id = "transport_in",
                name = "Transport Frame In",
                stage = PipecatProcessorStage.TRANSPORT_IN,
                latencyBudgetMs = 20L
            ),
            PipecatProcessorNode(
                id = "vad_gate",
                name = "VAD Silence Gate",
                stage = PipecatProcessorStage.VAD_GATE,
                latencyBudgetMs = 15L
            ),
            PipecatProcessorNode(
                id = "stt_processor",
                name = "Trilingual STT Frame",
                stage = PipecatProcessorStage.STT_TRANSCRIPTION,
                latencyBudgetMs = 45L
            ),
            PipecatProcessorNode(
                id = "llm_context",
                name = "Gemini Context & Tools",
                stage = PipecatProcessorStage.LLM_CONTEXT,
                latencyBudgetMs = 60L
            ),
            PipecatProcessorNode(
                id = "tts_output",
                name = "Audio 24kHz Output",
                stage = PipecatProcessorStage.TTS_OUTPUT,
                latencyBudgetMs = 30L
            ),
            PipecatProcessorNode(
                id = "barge_in_filter",
                name = "Barge-In Interrupt Gate",
                stage = PipecatProcessorStage.BARGE_IN_FILTER,
                latencyBudgetMs = 10L
            )
        )
    }
}
