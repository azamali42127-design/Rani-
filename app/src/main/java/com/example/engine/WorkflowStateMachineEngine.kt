package com.example.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Formal workflow lifecycle stage emitted on every transition.
 */
enum class WorkflowStage(val label: String, val urduLabel: String, val defaultPct: Int) {
    IDLE("idle", "تیار", 0),
    INPUT_PARSING("input parsing", "ان پٹ تجزیہ", 15),
    VERIFICATION("verification", "تصدیق", 35),
    EXECUTION("execution", "عمل درآمد", 65),
    RESPONSE("response", "نتیجہ تیاری", 90),
    COMPLETED("completed", "مکمل", 100),
    FAILED("failed", "ناکام", 100)
}

enum class WorkerStatus(val label: String) {
    QUEUED("Queued"),
    RUNNING("Running"),
    RETRYING("Retrying"),
    FALLBACK("Fallback"),
    DONE("Done"),
    FAILED("Failed")
}

data class WorkflowWorkerNode(
    val id: String,
    val workerName: String,
    val subTaskTitle: String,
    val stage: WorkflowStage,
    val status: WorkerStatus = WorkerStatus.QUEUED,
    val attempt: Int = 0,
    val routeUsed: String = "",
    val note: String = ""
)

data class WorkflowSnapshot(
    val taskId: String = "",
    val promptPreview: String = "",
    val selectedEngine: String = "",
    val currentStage: WorkflowStage = WorkflowStage.IDLE,
    val completionPercent: Int = 0,
    val activeErrorOrWarning: String? = null,
    val isRetrying: Boolean = false,
    val retryAttempt: Int = 0,
    val maxRetries: Int = 2,
    val fallbackActive: Boolean = false,
    val activeRouteLabel: String = "",
    val needsImageGeneration: Boolean = false,
    val workers: List<WorkflowWorkerNode> = emptyList(),
    val eventHistory: List<String> = emptyList(),
    val updatedAtMs: Long = 0L
) {
    val isActive: Boolean
        get() = currentStage != WorkflowStage.IDLE &&
            currentStage != WorkflowStage.COMPLETED &&
            currentStage != WorkflowStage.FAILED
}

data class WorkflowExecutionOutcome<T>(
    val value: T?,
    val succeeded: Boolean,
    val routeUsed: String,
    val attemptsUsed: Int,
    val usedFallback: Boolean,
    val errorSummary: String? = null
)

/**
 * Multi-engine Workflow Orchestration State Machine with:
 * 1. Structured stages (input parsing -> verification -> execution -> response -> completed/failed)
 *    carrying current stage, completion percentage, and active error/warning.
 * 2. Auto-Retry with backoff + automatic Fallback route switching.
 * 3. Worker Pool Routing splitting tasks into modular sub-task workers.
 * 4. Real-time StateFlow snapshot for visible UI monitoring.
 * 5. Automatic built-in image generation module detection (Pollinations -> AI Horde).
 */
class WorkflowStateMachineEngine {

    private val _activeWorkflow = MutableStateFlow(WorkflowSnapshot())
    val activeWorkflow: StateFlow<WorkflowSnapshot> = _activeWorkflow.asStateFlow()

    private val _recentWorkflows = MutableStateFlow<List<WorkflowSnapshot>>(emptyList())
    val recentWorkflows: StateFlow<List<WorkflowSnapshot>> = _recentWorkflows.asStateFlow()

    private val _isBannerDismissed = MutableStateFlow(false)
    val isBannerDismissed: StateFlow<Boolean> = _isBannerDismissed.asStateFlow()

    /**
     * Detects whether a prompt requires the built-in free image generation module
     * (even when embedded inside a larger multi-step task).
     */
    fun requiresImageModule(prompt: String, selectedEngine: String): Boolean {
        if (selectedEngine == "image_studio") return true
        val q = prompt.lowercase()
        val imageWords = listOf(
            "image", "photo", "tasveer", "tasvir", "picture", "poster",
            "thumbnail", "logo", "wallpaper", "illustration", "draw", "artwork",
            "تصویر", "فوٹو", "پوسٹر", "لوگو", "तस्वीर", "फ़ोटो", "इमेज"
        )
        return imageWords.any { it in q }
    }

    /**
     * Splits a task into modular sub-tasks assigned to dedicated worker slots.
     */
    fun buildWorkerPool(
        prompt: String,
        selectedEngine: String,
        includeImageWorker: Boolean
    ): List<WorkflowWorkerNode> {
        val workers = mutableListOf(
            WorkflowWorkerNode(
                id = "w_parse_${UUID.randomUUID().toString().take(6)}",
                workerName = "ParserWorker",
                subTaskTitle = "Analyze prompt & classify intent",
                stage = WorkflowStage.INPUT_PARSING
            ),
            WorkflowWorkerNode(
                id = "w_verify_${UUID.randomUUID().toString().take(6)}",
                workerName = "VerifierWorker",
                subTaskTitle = "Check permissions, auth & safety",
                stage = WorkflowStage.VERIFICATION
            ),
            WorkflowWorkerNode(
                id = "w_exec_${UUID.randomUUID().toString().take(6)}",
                workerName = when (selectedEngine) {
                    "google_search" -> "SearchWorker"
                    "image_studio" -> "ImageGenWorker"
                    "video_generator" -> "VideoPipelineWorker"
                    "docs_coach" -> "DocsWorker"
                    "code_agent" -> "CodeWorker"
                    else -> "ServerEngineWorker"
                },
                subTaskTitle = when (selectedEngine) {
                    "google_search" -> "Run grounded search + fallback"
                    "image_studio" -> "Pollinations → API → AI Horde"
                    else -> "Execute $selectedEngine (retry + failover)"
                },
                stage = WorkflowStage.EXECUTION
            )
        )

        if (includeImageWorker && selectedEngine != "image_studio") {
            workers.add(
                WorkflowWorkerNode(
                    id = "w_media_${UUID.randomUUID().toString().take(6)}",
                    workerName = "ImageGenWorker",
                    subTaskTitle = "Auto-generate visual asset (Pollinations → AI Horde)",
                    stage = WorkflowStage.EXECUTION
                )
            )
        }

        workers.add(
            WorkflowWorkerNode(
                id = "w_resp_${UUID.randomUUID().toString().take(6)}",
                workerName = "ResponseWorker",
                subTaskTitle = "Format output & persist to rani_tasks",
                stage = WorkflowStage.RESPONSE
            )
        )
        return workers
    }

    fun startWorkflow(
        taskId: String,
        prompt: String,
        selectedEngine: String,
        maxRetries: Int = 2
    ): WorkflowSnapshot {
        val needsImage = requiresImageModule(prompt, selectedEngine)
        val pool = buildWorkerPool(prompt, selectedEngine, needsImage)
        val now = System.currentTimeMillis()
        val snap = WorkflowSnapshot(
            taskId = taskId,
            promptPreview = prompt.trim().take(80),
            selectedEngine = selectedEngine,
            currentStage = WorkflowStage.INPUT_PARSING,
            completionPercent = WorkflowStage.INPUT_PARSING.defaultPct,
            activeErrorOrWarning = null,
            isRetrying = false,
            retryAttempt = 0,
            maxRetries = maxRetries,
            fallbackActive = false,
            activeRouteLabel = "Input Parser",
            needsImageGeneration = needsImage,
            workers = pool,
            eventHistory = listOf("[15%] input parsing started • $selectedEngine"),
            updatedAtMs = now
        )
        _isBannerDismissed.value = false
        _activeWorkflow.value = snap
        updateWorkerStatus(stage = WorkflowStage.INPUT_PARSING, status = WorkerStatus.RUNNING, note = "Parsing request")
        return snap
    }

    fun transitionStage(
        stage: WorkflowStage,
        completionPercent: Int = stage.defaultPct,
        routeLabel: String? = null,
        warningOrError: String? = null,
        isRetrying: Boolean = false,
        retryAttempt: Int = _activeWorkflow.value.retryAttempt,
        fallbackActive: Boolean = _activeWorkflow.value.fallbackActive
    ) {
        val cur = _activeWorkflow.value
        val clampedPct = completionPercent.coerceIn(0, 100)
        val eventLine = buildString {
            append("[$clampedPct%] ${stage.label}")
            if (!routeLabel.isNullOrBlank()) append(" • $routeLabel")
            if (isRetrying) append(" (retry $retryAttempt/${cur.maxRetries})")
            if (fallbackActive && !isRetrying) append(" [fallback]")
            if (!warningOrError.isNullOrBlank()) append(" — $warningOrError")
        }
        val updated = cur.copy(
            currentStage = stage,
            completionPercent = clampedPct,
            activeErrorOrWarning = warningOrError,
            isRetrying = isRetrying,
            retryAttempt = retryAttempt,
            fallbackActive = fallbackActive,
            activeRouteLabel = routeLabel ?: cur.activeRouteLabel,
            eventHistory = (cur.eventHistory + eventLine).takeLast(16),
            updatedAtMs = System.currentTimeMillis()
        )
        _activeWorkflow.value = updated
        if (stage == WorkflowStage.COMPLETED || stage == WorkflowStage.FAILED) {
            _recentWorkflows.value = (listOf(updated) + _recentWorkflows.value.filterNot { it.taskId == updated.taskId }).take(10)
        }
    }

    fun updateWorkerStatus(
        stage: WorkflowStage,
        status: WorkerStatus,
        workerName: String? = null,
        attempt: Int = 0,
        routeUsed: String = "",
        note: String = ""
    ) {
        val cur = _activeWorkflow.value
        val nextWorkers = cur.workers.map { node ->
            val match = if (workerName != null) {
                node.workerName == workerName
            } else {
                node.stage == stage
            }
            if (match) {
                node.copy(
                    status = status,
                    attempt = if (attempt > 0) attempt else node.attempt,
                    routeUsed = routeUsed.ifBlank { node.routeUsed },
                    note = note.ifBlank { node.note }
                )
            } else {
                node
            }
        }
        _activeWorkflow.value = cur.copy(
            workers = nextWorkers,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun updateWorkersList(workers: List<WorkflowWorkerNode>) {
        val cur = _activeWorkflow.value
        _activeWorkflow.value = cur.copy(
            workers = workers,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun dismissBanner() {
        _isBannerDismissed.value = true
    }

    fun clearIfIdleOrFailed() {
        if (!_activeWorkflow.value.isActive) {
            _activeWorkflow.value = WorkflowSnapshot()
            _isBannerDismissed.value = false
        }
    }

    /**
     * Executes a step with automatic retry attempts and exponential backoff before
     * automatically shifting to the fallback route if primary attempts are exhausted.
     */
    suspend fun <T> executeWithRetryAndFallback(
        stage: WorkflowStage,
        workerName: String,
        primaryRouteName: String,
        fallbackRouteName: String? = null,
        maxRetries: Int = 2,
        initialBackoffMs: Long = 500L,
        baseProgressPct: Int = 50,
        primaryAction: suspend (attempt: Int) -> T,
        fallbackAction: (suspend () -> T)? = null
    ): WorkflowExecutionOutcome<T> {
        var lastError: Throwable? = null
        val totalPrimaryAttempts = (maxRetries.coerceAtLeast(0)) + 1

        for (attempt in 1..totalPrimaryAttempts) {
            val isRetry = attempt > 1
            val progressPct = (baseProgressPct + ((attempt - 1) * 8)).coerceAtMost(82)
            updateWorkerStatus(
                stage = stage,
                workerName = workerName,
                status = if (isRetry) WorkerStatus.RETRYING else WorkerStatus.RUNNING,
                attempt = attempt,
                routeUsed = primaryRouteName,
                note = if (isRetry) "Auto-retry $attempt/$totalPrimaryAttempts" else "Running on $primaryRouteName"
            )
            transitionStage(
                stage = stage,
                completionPercent = progressPct,
                routeLabel = primaryRouteName,
                warningOrError = if (isRetry) "Retry $attempt/$totalPrimaryAttempts: ${lastError?.localizedMessage?.take(90) ?: "previous attempt failed"}" else null,
                isRetrying = isRetry,
                retryAttempt = (attempt - 1).coerceAtLeast(0),
                fallbackActive = false
            )

            try {
                val result = primaryAction(attempt)
                updateWorkerStatus(
                    stage = stage,
                    workerName = workerName,
                    status = WorkerStatus.DONE,
                    attempt = attempt,
                    routeUsed = primaryRouteName,
                    note = "Completed on $primaryRouteName"
                )
                return WorkflowExecutionOutcome(
                    value = result,
                    succeeded = true,
                    routeUsed = primaryRouteName,
                    attemptsUsed = attempt,
                    usedFallback = false
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                if (attempt < totalPrimaryAttempts && initialBackoffMs > 0L) {
                    val waitMs = initialBackoffMs * (1L shl (attempt - 1))
                    transitionStage(
                        stage = stage,
                        completionPercent = progressPct,
                        routeLabel = primaryRouteName,
                        warningOrError = "Error on $primaryRouteName (${e.localizedMessage?.take(80) ?: e.javaClass.simpleName}) — retrying in ${waitMs}ms",
                        isRetrying = true,
                        retryAttempt = attempt,
                        fallbackActive = false
                    )
                    delay(waitMs)
                }
            }
        }

        // Primary exhausted -> automatically shift to Fallback route if available
        if (fallbackAction != null && !fallbackRouteName.isNullOrBlank()) {
            val primaryErr = lastError?.localizedMessage?.take(100) ?: lastError?.javaClass?.simpleName ?: "Primary error"
            updateWorkerStatus(
                stage = stage,
                workerName = workerName,
                status = WorkerStatus.FALLBACK,
                attempt = totalPrimaryAttempts + 1,
                routeUsed = fallbackRouteName,
                note = "Primary failed -> Fallback: $fallbackRouteName"
            )
            transitionStage(
                stage = stage,
                completionPercent = 78,
                routeLabel = fallbackRouteName,
                warningOrError = "Primary ($primaryRouteName) failed: $primaryErr — switching to fallback $fallbackRouteName",
                isRetrying = false,
                retryAttempt = maxRetries,
                fallbackActive = true
            )
            try {
                val fallbackResult = fallbackAction()
                updateWorkerStatus(
                    stage = stage,
                    workerName = workerName,
                    status = WorkerStatus.DONE,
                    attempt = totalPrimaryAttempts + 1,
                    routeUsed = fallbackRouteName,
                    note = "Completed via fallback $fallbackRouteName"
                )
                return WorkflowExecutionOutcome(
                    value = fallbackResult,
                    succeeded = true,
                    routeUsed = fallbackRouteName,
                    attemptsUsed = totalPrimaryAttempts + 1,
                    usedFallback = true
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (fe: Exception) {
                val combinedErr = "Primary ($primaryRouteName): $primaryErr | Fallback ($fallbackRouteName): ${fe.localizedMessage ?: fe.javaClass.simpleName}"
                updateWorkerStatus(
                    stage = stage,
                    workerName = workerName,
                    status = WorkerStatus.FAILED,
                    attempt = totalPrimaryAttempts + 1,
                    routeUsed = fallbackRouteName,
                    note = combinedErr.take(120)
                )
                return WorkflowExecutionOutcome(
                    value = null,
                    succeeded = false,
                    routeUsed = fallbackRouteName,
                    attemptsUsed = totalPrimaryAttempts + 1,
                    usedFallback = true,
                    errorSummary = combinedErr
                )
            }
        }

        val finalErr = lastError?.localizedMessage ?: lastError?.javaClass?.simpleName ?: "Unknown execution failure"
        updateWorkerStatus(
            stage = stage,
            workerName = workerName,
            status = WorkerStatus.FAILED,
            attempt = totalPrimaryAttempts,
            routeUsed = primaryRouteName,
            note = finalErr.take(120)
        )
        return WorkflowExecutionOutcome(
            value = null,
            succeeded = false,
            routeUsed = primaryRouteName,
            attemptsUsed = totalPrimaryAttempts,
            usedFallback = false,
            errorSummary = finalErr
        )
    }
}
