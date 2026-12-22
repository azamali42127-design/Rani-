package com.example.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Engine 16: Mastra Workflow & Memory Network Engine
 *
 * Implements Mastra-style declarative multi-step stateful workflows,
 * persistent semantic memory threads, and quality evaluation (evals) scoring
 * across Rani AI's agents and tools.
 */
class MastraWorkflowEngine {

    private val _state = MutableStateFlow(
        MastraWorkflowState(
            workflows = defaultWorkflows(),
            lastRunSummary = "4 Mastra declarative workflow graphs ready"
        )
    )
    val state: StateFlow<MastraWorkflowState> = _state.asStateFlow()

    fun updateMemoryThreadStats(memoriesCount: Int) {
        _state.update { it.copy(activeThreadMemoryCount = memoriesCount.coerceAtLeast(0)) }
    }

    suspend fun runWorkflow(
        workflowId: String,
        topicOrInput: String,
        stepExecutor: suspend (step: MastraWorkflowStep, priorOutput: String, userInput: String) -> String
    ): MastraExecutionTrace {
        val cleanInput = topicOrInput.trim().ifBlank { "General intelligent run" }
        val target = _state.value.workflows.firstOrNull {
            it.id.equals(workflowId, ignoreCase = true) ||
                it.name.contains(workflowId, ignoreCase = true)
        } ?: _state.value.workflows.first()

        // Reset step states to IDLE before running
        _state.update { current ->
            current.copy(
                isExecuting = true,
                activeWorkflowId = target.id,
                lastRunSummary = "Running Mastra graph '${target.name}'…",
                workflows = current.workflows.map { wf ->
                    if (wf.id == target.id) {
                        wf.copy(steps = wf.steps.map { it.copy(state = MastraStepState.IDLE, outputPreview = "") })
                    } else {
                        wf
                    }
                }
            )
        }

        val startMs = System.currentTimeMillis()
        var priorOutput = ""
        var completedCount = 0
        var failed = false
        var failMessage = ""

        for (step in target.steps) {
            updateStepState(target.id, step.id, MastraStepState.RUNNING, "Executing…")
            try {
                val out = stepExecutor(step, priorOutput, cleanInput).trim().ifBlank { "Step completed" }
                priorOutput = out
                completedCount += 1
                updateStepState(target.id, step.id, MastraStepState.COMPLETED, out.take(120))
            } catch (e: CancellationException) {
                _state.update { it.copy(isExecuting = false, activeWorkflowId = null) }
                throw e
            } catch (e: Exception) {
                failed = true
                failMessage = e.localizedMessage ?: "Step execution failed"
                updateStepState(target.id, step.id, MastraStepState.FAILED, failMessage.take(120))
                break
            }
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val total = target.steps.size.coerceAtLeast(1)
        val evalScore = computeEvalScore(completedCount, total, priorOutput, !failed)
        val summary = if (!failed) {
            "${target.name}: $completedCount/$total steps passed (Eval $evalScore/100) — ${priorOutput.take(130)}"
        } else {
            "${target.name}: failed at step ${completedCount + 1}/$total — $failMessage"
        }

        val trace = MastraExecutionTrace(
            id = UUID.randomUUID().toString(),
            workflowName = target.name,
            memoryThreadId = target.memoryThreadId,
            evalScore = evalScore,
            totalSteps = total,
            completedSteps = completedCount,
            summary = summary,
            succeeded = !failed,
            durationMs = elapsed,
            timestampMs = System.currentTimeMillis()
        )

        _state.update { current ->
            val newTraces = (listOf(trace) + current.traces).take(25)
            val avgEval = if (newTraces.isNotEmpty()) {
                newTraces.map { it.evalScore }.average().toInt()
            } else {
                100
            }
            current.copy(
                isExecuting = false,
                activeWorkflowId = null,
                totalRuns = current.totalRuns + 1,
                avgEvalScore = avgEval,
                lastRunSummary = summary,
                workflows = current.workflows.map { wf ->
                    if (wf.id == target.id) {
                        wf.copy(evalScore = evalScore, lastRunMs = trace.timestampMs)
                    } else {
                        wf
                    }
                },
                traces = newTraces
            )
        }
        return trace
    }

    private fun updateStepState(
        workflowId: String,
        stepId: String,
        nextState: MastraStepState,
        preview: String
    ) {
        _state.update { current ->
            current.copy(
                workflows = current.workflows.map { wf ->
                    if (wf.id == workflowId) {
                        wf.copy(
                            steps = wf.steps.map { st ->
                                if (st.id == stepId) st.copy(state = nextState, outputPreview = preview) else st
                            }
                        )
                    } else {
                        wf
                    }
                }
            )
        }
    }

    companion object {
        fun computeEvalScore(
            completedSteps: Int,
            totalSteps: Int,
            finalOutput: String,
            succeeded: Boolean
        ): Int {
            if (totalSteps <= 0) return 0
            val ratioScore = ((completedSteps.toDouble() / totalSteps.toDouble()) * 75.0).toInt()
            val richnessBonus = if (finalOutput.length >= 25) 15 else if (finalOutput.isNotBlank()) 8 else 0
            val statusBonus = if (succeeded) 10 else 0
            return (ratioScore + richnessBonus + statusBonus).coerceIn(0, 100)
        }

        fun defaultWorkflows(): List<MastraWorkflowDefinition> = listOf(
            MastraWorkflowDefinition(
                id = "mastra_voice_action",
                name = "Voice-to-Tool Mastra Graph",
                description = "Memory Hydrate -> Gemini Tool Orchestrate -> Audit Eval",
                memoryThreadId = "thread_voice_primary",
                steps = listOf(
                    MastraWorkflowStep("hydrate_mem", "Hydrate Semantic Memory", "memory_recall"),
                    MastraWorkflowStep("gemini_tools", "Gemini Tool Execution", "gemini_tool_loop"),
                    MastraWorkflowStep("save_thread", "Persist Outcome to Memory", "memory_save")
                )
            ),
            MastraWorkflowDefinition(
                id = "mastra_vision_research",
                name = "Vision Research & Summary",
                description = "Live Frame Inspect -> Web Verify -> Step Output",
                memoryThreadId = "thread_vision_copilot",
                steps = listOf(
                    MastraWorkflowStep("vision_scan", "Inspect Live Visual / Context", "vision_inspect"),
                    MastraWorkflowStep("search_ground", "Verify with Live Search", "google_search"),
                    MastraWorkflowStep("synthesize", "Build Actionable Report", "gemini_tool_loop")
                )
            ),
            MastraWorkflowDefinition(
                id = "mastra_daily_brief",
                name = "Morning Executive Brief",
                description = "Diagnostics Sweep -> Weather/News -> Memory Sync",
                memoryThreadId = "thread_daily_brief",
                steps = listOf(
                    MastraWorkflowStep("sys_health", "System & Network Health", "system_health"),
                    MastraWorkflowStep("news_weather", "Fetch Live Weather & Top News", "google_search"),
                    MastraWorkflowStep("save_brief", "Archive Brief to Memory", "memory_save")
                )
            ),
            MastraWorkflowDefinition(
                id = "mastra_bike_telemetry",
                name = "Bike Ride Telemetry Graph",
                description = "On-Demand Ride Lock -> Distance/Fuel Check -> Voice Brief",
                memoryThreadId = "thread_bike_ride",
                steps = listOf(
                    MastraWorkflowStep("ride_mode", "Lock Bike On-Demand Auto", "bike_mode_lock"),
                    MastraWorkflowStep("trip_report", "Compute Distance & Mileage", "driving_report"),
                    MastraWorkflowStep("save_trip_log", "Log Trip Context in Memory", "memory_save")
                )
            )
        )
    }
}
