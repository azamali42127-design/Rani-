package com.example.engine

import android.util.Log
import com.example.ai.QuotaErrorParser
import com.example.ai.RaniGeminiRepository
import com.example.data.AutomationStepEntity
import com.example.data.AutomationTaskEntity
import com.example.data.RaniLanguage
import com.example.data.RaniRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

private const val TAG = "AutonomousAutomation"

/**
 * Engine 2: Autonomous Automation Engine
 * - Starts autonomous multi-step tasks from natural language or presets
 * - Executes multi-step workflows by delegating across Rani's specialized engines
 * - Manages reminders & delayed/recurring schedules
 * - Retries failed steps automatically with exponential backoff
 * - Generates clear execution reports saved to DB and surfaced in chat/UI
 */
class AutonomousAutomationEngine(
    private val repository: RaniRepository,
    private val gemini: RaniGeminiRepository,
    private val orchestrator: RaniOrchestratorEngine,
    private val executeEngineStep: suspend (step: AutomationStepEntity, priorOutputs: String) -> String,
    private val onTaskReport: suspend (title: String, report: String, succeeded: Boolean) -> Unit,
    private val onFailureAlert: suspend (title: String, details: String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val tasksWithSteps: StateFlow<List<AutomationTaskWithSteps>> = combine(
        repository.automationTasks,
        repository.automationSteps
    ) { tasks, steps ->
        val grouped = steps.groupBy { it.taskId }
        tasks.map { task ->
            AutomationTaskWithSteps(
                task = task,
                steps = grouped[task.id].orEmpty().sortedBy { it.stepIndex }
            )
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isPlanning = MutableStateFlow(false)
    val isPlanning: StateFlow<Boolean> = _isPlanning.asStateFlow()

    private val _activeTaskId = MutableStateFlow<Long?>(null)
    val activeTaskId: StateFlow<Long?> = _activeTaskId.asStateFlow()

    private val _schedulerEnabled = MutableStateFlow(true)
    val schedulerEnabled: StateFlow<Boolean> = _schedulerEnabled.asStateFlow()

    private var schedulerJob: Job? = null

    fun startScheduler(
        languageProvider: () -> RaniLanguage,
        memoryContextProvider: () -> String
    ) {
        if (schedulerJob?.isActive == true) return
        schedulerJob = scope.launch {
            while (isActive) {
                if (_schedulerEnabled.value && _activeTaskId.value == null) {
                    try {
                        val due = repository.getDueScheduledAutomationTasks(System.currentTimeMillis())
                        for (task in due) {
                            if (!isActive || !_schedulerEnabled.value) break
                            runTaskInternal(task.id, languageProvider(), memoryContextProvider())
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Scheduler tick warning", e)
                    }
                }
                delay(15_000L)
            }
        }
    }

    fun setSchedulerEnabled(enabled: Boolean) {
        _schedulerEnabled.value = enabled
    }

    fun createAndStartTask(
        goalPrompt: String,
        scheduleIntervalMinutes: Long = 0L,
        initialDelayMinutes: Long = 0L,
        runNow: Boolean = true,
        languageProvider: () -> RaniLanguage,
        memoryContextProvider: () -> String
    ) {
        val cleanGoal = goalPrompt.trim()
        if (cleanGoal.isBlank()) return

        scope.launch {
            _isPlanning.value = true
            val lang = languageProvider()
            val memoryContext = memoryContextProvider()
            val workflow = try {
                gemini.planAutomationWorkflow(
                    goalPrompt = cleanGoal,
                    memoryContextPacket = memoryContext,
                    language = lang
                )
            } catch (e: CancellationException) {
                _isPlanning.value = false
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Workflow planning fallback used", e)
                buildFallbackWorkflow(cleanGoal)
            }

            val now = System.currentTimeMillis()
            val nextRun = when {
                !runNow && initialDelayMinutes > 0L -> now + initialDelayMinutes * 60_000L
                scheduleIntervalMinutes > 0L && !runNow -> now + scheduleIntervalMinutes * 60_000L
                else -> 0L
            }
            val initialStatus = if (runNow) {
                AutomationTaskStatus.PENDING.name
            } else {
                AutomationTaskStatus.SCHEDULED.name
            }

            val taskId = repository.insertAutomationTask(
                AutomationTaskEntity(
                    title = workflow.title,
                    goalPrompt = cleanGoal,
                    status = initialStatus,
                    scheduleIntervalMinutes = scheduleIntervalMinutes.coerceAtLeast(0L),
                    nextRunAtEpochMs = nextRun,
                    totalSteps = workflow.steps.size,
                    maxRetries = 3,
                    reportSummary = if (runNow) {
                        "Queued ${workflow.steps.size} multi-engine steps…"
                    } else {
                        val mins = if (initialDelayMinutes > 0L) initialDelayMinutes else scheduleIntervalMinutes
                        "Scheduled to run in $mins min (${workflow.steps.size} steps)."
                    }
                )
            )

            val stepEntities = workflow.steps.mapIndexed { idx, step ->
                AutomationStepEntity(
                    taskId = taskId,
                    stepIndex = idx,
                    title = step.title,
                    targetEngine = step.targetEngine.name,
                    actionPayload = step.actionPayload,
                    status = AutomationStepStatus.PENDING.name
                )
            }
            repository.insertAutomationSteps(stepEntities)
            _isPlanning.value = false

            if (runNow) {
                runTaskInternal(taskId, lang, memoryContext)
            }
        }
    }

    fun runOrRetryTask(
        taskId: Long,
        languageProvider: () -> RaniLanguage,
        memoryContextProvider: () -> String
    ) {
        scope.launch {
            runTaskInternal(taskId, languageProvider(), memoryContextProvider())
        }
    }

    fun deleteTask(taskId: Long) {
        scope.launch {
            repository.deleteAutomationTask(taskId)
        }
    }

    private suspend fun runTaskInternal(
        taskId: Long,
        language: RaniLanguage,
        memoryContext: String
    ) {
        val task = repository.getAutomationTask(taskId) ?: return
        val steps = repository.getStepsForAutomationTask(taskId).sortedBy { it.stepIndex }
        if (steps.isEmpty()) return

        _activeTaskId.value = taskId
        val startMs = System.currentTimeMillis()
        repository.updateAutomationTask(
            task.copy(
                status = AutomationTaskStatus.RUNNING.name,
                currentStepIndex = 0,
                lastRunAtEpochMs = startMs,
                reportSummary = "Running step 1 of ${steps.size}…"
            )
        )

        var taskRetryCount = task.retryCount
        val outputLog = StringBuilder()
        var allSucceeded = true

        try {
            for ((idx, initialStep) in steps.withIndex()) {
                var currentTask = repository.getAutomationTask(taskId) ?: task
                repository.updateAutomationTask(
                    currentTask.copy(
                        currentStepIndex = idx,
                        reportSummary = "Executing Step ${idx + 1}/${steps.size}: ${initialStep.title}"
                    )
                )

                var step = initialStep.copy(
                    status = AutomationStepStatus.RUNNING.name,
                    errorMessage = ""
                )
                repository.updateAutomationStep(step)

                var stepSucceeded = false
                var attempt = 0
                var lastErr = ""

                while (attempt <= task.maxRetries && !stepSucceeded) {
                    attempt += 1
                    step = step.copy(
                        attemptCount = step.attemptCount + 1,
                        status = if (attempt == 1) AutomationStepStatus.RUNNING.name else AutomationStepStatus.RETRYING.name
                    )
                    repository.updateAutomationStep(step)

                    try {
                        val stepResult = executeEngineStep(step, outputLog.toString())
                        stepSucceeded = true
                        step = step.copy(
                            status = AutomationStepStatus.COMPLETED.name,
                            resultOutput = stepResult.take(1500),
                            errorMessage = ""
                        )
                        repository.updateAutomationStep(step)

                        val engineEnum = RaniEngineId.entries.firstOrNull { it.name == step.targetEngine }
                            ?: RaniEngineId.ORCHESTRATOR
                        orchestrator.recordDelegation(
                            targetEngine = engineEnum,
                            instruction = "${step.title}: ${step.actionPayload}",
                            outcomeSummary = stepResult.take(160),
                            succeeded = true
                        )

                        outputLog.appendLine("Step ${idx + 1} [${engineEnum.displayName}] ${step.title}: $stepResult")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastErr = e.localizedMessage ?: "Step execution error"
                        val quota = QuotaErrorParser.parse(e)
                        if (quota.isQuotaError || attempt > task.maxRetries) {
                            break
                        }
                        taskRetryCount += 1
                        val waitMs = computeRetryBackoffMs(attempt)
                        step = step.copy(
                            status = AutomationStepStatus.RETRYING.name,
                            errorMessage = "Retry $attempt/${task.maxRetries} after ${waitMs}ms: $lastErr"
                        )
                        repository.updateAutomationStep(step)
                        repository.updateAutomationTask(
                            currentTask.copy(retryCount = taskRetryCount)
                        )
                        delay(waitMs)
                    }
                }

                if (!stepSucceeded) {
                    allSucceeded = false
                    step = step.copy(
                        status = AutomationStepStatus.FAILED.name,
                        errorMessage = lastErr.ifBlank { "Step failed after retries" }
                    )
                    repository.updateAutomationStep(step)
                    val engineEnum = RaniEngineId.entries.firstOrNull { it.name == step.targetEngine }
                        ?: RaniEngineId.ORCHESTRATOR
                    orchestrator.recordDelegation(
                        targetEngine = engineEnum,
                        instruction = "${step.title}: ${step.actionPayload}",
                        outcomeSummary = "Failed: $lastErr",
                        succeeded = false
                    )
                    onFailureAlert(
                        "Automation Step Failed (${task.title})",
                        "${step.title}: $lastErr"
                    )
                    outputLog.appendLine("Step ${idx + 1} FAILED (${step.title}): $lastErr")
                    break
                }
            }

            val finalReport = try {
                if (outputLog.isNotBlank()) {
                    gemini.synthesizeAutomationReport(
                        goalTitle = task.title,
                        stepOutputsSummary = outputLog.toString(),
                        memoryContextPacket = memoryContext,
                        language = language
                    )
                } else {
                    "Workflow finished with no output."
                }
            } catch (_: Exception) {
                outputLog.toString().trim().ifBlank { "Completed ${steps.size} steps." }
            }

            val latestTask = repository.getAutomationTask(taskId) ?: task
            val now = System.currentTimeMillis()
            val isRecurring = latestTask.scheduleIntervalMinutes > 0L
            val nextStatus = when {
                isRecurring -> AutomationTaskStatus.SCHEDULED.name
                allSucceeded -> AutomationTaskStatus.COMPLETED.name
                else -> AutomationTaskStatus.FAILED.name
            }
            val nextRunAt = if (isRecurring) {
                now + latestTask.scheduleIntervalMinutes * 60_000L
            } else {
                0L
            }

            repository.updateAutomationTask(
                latestTask.copy(
                    status = nextStatus,
                    nextRunAtEpochMs = nextRunAt,
                    lastRunAtEpochMs = now,
                    currentStepIndex = if (allSucceeded) steps.size else latestTask.currentStepIndex,
                    retryCount = taskRetryCount,
                    reportSummary = finalReport
                )
            )
            onTaskReport(task.title, finalReport, allSucceeded)
        } finally {
            if (_activeTaskId.value == taskId) {
                _activeTaskId.value = null
            }
        }
    }

    /**
     * Scans automation tasks for entries left stuck in PENDING or RUNNING beyond [maxAgeMs]
     * (for example after an unexpected app kill or dropped connection) and marks them FAILED
     * with a clear recovery message so the user can retry safely without duplicate runs.
     */
    suspend fun resolveStuckPendingTasks(maxAgeMs: Long = DEFAULT_STUCK_TASK_AGE_MS): Int {
        val now = System.currentTimeMillis()
        val stuck = findStuckTasks(
            tasks = tasksWithSteps.value.map { it.task },
            activeTaskId = _activeTaskId.value,
            nowMs = now,
            maxAgeMs = maxAgeMs
        )
        stuck.forEach { task ->
            repository.updateAutomationTask(
                task.copy(
                    status = AutomationTaskStatus.FAILED.name,
                    reportSummary = "Recovered from stuck ${task.status} state after timeout. Safe to retry.",
                    updatedAt = now
                )
            )
        }
        return stuck.size
    }

    fun release() {
        schedulerJob?.cancel()
        scope.cancel()
    }

    companion object {
        const val DEFAULT_STUCK_TASK_AGE_MS = 10 * 60_000L

        fun findStuckTasks(
            tasks: List<AutomationTaskEntity>,
            activeTaskId: Long?,
            nowMs: Long,
            maxAgeMs: Long = DEFAULT_STUCK_TASK_AGE_MS
        ): List<AutomationTaskEntity> {
            return tasks.filter { task ->
                val isPendingOrRunning = task.status == AutomationTaskStatus.PENDING.name ||
                    task.status == AutomationTaskStatus.RUNNING.name
                val notActive = activeTaskId == null || task.id != activeTaskId
                val refTime = maxOf(task.updatedAt, task.lastRunAtEpochMs, task.createdAt)
                isPendingOrRunning && notActive && (nowMs - refTime) >= maxAgeMs
            }
        }

        fun computeRetryBackoffMs(attempt: Int): Long {
            val safe = attempt.coerceIn(1, 5)
            val base = 1500L shl (safe - 1)
            return min(base, 12_000L)
        }

        fun buildFallbackWorkflow(goalPrompt: String): PlannedAutomationWorkflow {
            return PlannedAutomationWorkflow(
                title = goalPrompt.take(48),
                steps = listOf(
                    PlannedAutomationStep(
                        title = "Live Web Research",
                        targetEngine = RaniEngineId.GOOGLE_SEARCH,
                        actionPayload = goalPrompt
                    ),
                    PlannedAutomationStep(
                        title = "Check System & Network Readiness",
                        targetEngine = RaniEngineId.BACKGROUND_MONITOR,
                        actionPayload = "health_check"
                    ),
                    PlannedAutomationStep(
                        title = "Synthesize & Save to Memory",
                        targetEngine = RaniEngineId.ORCHESTRATOR,
                        actionPayload = "memory:${goalPrompt.take(30)}|$goalPrompt"
                    )
                )
            )
        }
    }
}
