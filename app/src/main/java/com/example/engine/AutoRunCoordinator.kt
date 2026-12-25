package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class AutoRunEngineRole(val displayName: String) {
    PLAN_DESIGN("Plan & Design Engine"),
    CODE_GENERATE("Generate Code Engine"),
    IMAGE_DESIGN("Image Engine"),
    CODE_REVIEW("Code Agent Check")
}

enum class AutoRunStepStatus(val label: String) {
    SLEEPING("Sleeping"),
    RUNNING("Running"),
    DONE("Done"),
    FIXED_ON_RETRY("Self-Fixed"),
    FAILED("Failed")
}

data class AutoRunStepSpec(
    val role: AutoRunEngineRole,
    val title: String,
    val instruction: String
)

data class AutoRunStepState(
    val role: AutoRunEngineRole,
    val title: String,
    val status: AutoRunStepStatus = AutoRunStepStatus.SLEEPING,
    val attempts: Int = 0,
    val outputPreview: String = "",
    val failureReason: String? = null
)

data class AutoRunStepOutput(
    val text: String,
    val imageLabel: String? = null,
    val imagePrompt: String? = null
)

data class AutoRunState(
    val isRunning: Boolean = false,
    val command: String = "",
    val awaitingBigActionConfirmation: Boolean = false,
    val pendingBigActionCommand: String? = null,
    val pendingBigActionReason: String? = null,
    val engineAwakeMap: Map<AutoRunEngineRole, Boolean> = AutoRunEngineRole.entries.associateWith { false },
    val steps: List<AutoRunStepState> = emptyList(),
    val planText: String = "",
    val codeText: String = "",
    val reviewText: String = "",
    val imageLabel: String = "",
    val imagePrompt: String = "",
    val imageError: String? = null,
    val summaryText: String = "",
    val fullCopyText: String = "",
    val failedSteps: List<String> = emptyList(),
    val hasCompletedRun: Boolean = false,
    val liveCallPreserved: Boolean = true,
    val lastUpdatedMs: Long = 0L
)

/**
 * Coordinates Rani's one-command Auto Run workflow across existing engines without
 * modifying those engines.
 *
 * Rules enforced:
 * 1. Master picks the required engines automatically (for "make a login page":
 *    Plan & Design -> Generate Code -> Image Design -> Code Agent Check).
 * 2. Each step passes its output to the next step.
 * 3. On failure, retries once with a self-fix prompt; if it still fails, records a
 *    simple plain-language reason and continues remaining steps.
 * 4. All engines sleep during plain chat; only needed engines wake for their step
 *    and go back to sleep immediately after finishing.
 * 5. Asks confirmation ONLY for big actions (sending money, deleting, posting publicly).
 * 6. Live call and mic keep running; results stay in one unified card on the same screen.
 */
class AutoRunCoordinator(
    private val onSpeakSummary: (String) -> Unit = {},
    private val onStatusBanner: (String) -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _state = MutableStateFlow(AutoRunState())
    val state: StateFlow<AutoRunState> = _state.asStateFlow()

    /**
     * Runs the full Auto Run pipeline for [rawCommand] with zero intermediate taps.
     * Big actions pause cleanly and request confirmation before waking any engine.
     */
    suspend fun executeAutoRun(
        rawCommand: String,
        ownerConfirmedBigAction: Boolean = false,
        stepRunner: suspend (
            spec: AutoRunStepSpec,
            previousInput: String,
            retryHint: String?
        ) -> AutoRunStepOutput
    ): AutoRunState {
        val clean = rawCommand.trim()
        if (clean.isBlank()) {
            val msg = "Please type or speak a command for Auto Run first."
            onStatusBanner(msg)
            return _state.value
        }

        // Plain chat leaves every engine asleep.
        if (isPlainChat(clean)) {
            sleepAllEngines()
            return _state.value
        }

        // Gate big actions (money transfer, delete, public posting, server shutdown).
        val bigActionReason = detectBigActionReason(clean)
        if (bigActionReason != null && !ownerConfirmedBigAction) {
            val ask = "Please confirm first before I run this big action ($bigActionReason): \"$clean\""
            _state.update {
                it.copy(
                    isRunning = false,
                    command = clean,
                    awaitingBigActionConfirmation = true,
                    pendingBigActionCommand = clean,
                    pendingBigActionReason = bigActionReason,
                    summaryText = ask,
                    liveCallPreserved = true
                )
            }
            sleepAllEngines()
            onStatusBanner(ask)
            onSpeakSummary(ask)
            return _state.value
        }

        val pipeline = selectPipeline(clean)
        val initialSteps = pipeline.map {
            AutoRunStepState(
                role = it.role,
                title = it.title,
                status = AutoRunStepStatus.SLEEPING
            )
        }

        _state.value = AutoRunState(
            isRunning = true,
            command = clean,
            awaitingBigActionConfirmation = false,
            pendingBigActionCommand = null,
            pendingBigActionReason = null,
            engineAwakeMap = AutoRunEngineRole.entries.associateWith { false },
            steps = initialSteps,
            liveCallPreserved = true,
            lastUpdatedMs = clockMs()
        )
        onStatusBanner("Auto Run started (${pipeline.size} steps) — live call & mic keep running.")

        var planResult = ""
        var codeResult = ""
        var reviewResult = ""
        var imageLabelResult = ""
        var imagePromptResult = ""
        var imageErrorResult: String? = null
        val failures = mutableListOf<String>()
        val updatedSteps = initialSteps.toMutableList()

        for (index in pipeline.indices) {
            val spec = pipeline[index]
            // Pass the relevant previous step's result forward into this step.
            val previousInput = when (spec.role) {
                AutoRunEngineRole.PLAN_DESIGN -> clean
                AutoRunEngineRole.CODE_GENERATE -> planResult.ifBlank { clean }
                AutoRunEngineRole.IMAGE_DESIGN -> planResult.ifBlank { clean }
                AutoRunEngineRole.CODE_REVIEW -> codeResult.ifBlank { planResult.ifBlank { clean } }
            }

            // Wake ONLY this engine for its step.
            setEngineAwake(spec.role, awake = true)
            updatedSteps[index] = updatedSteps[index].copy(
                status = AutoRunStepStatus.RUNNING,
                attempts = 1
            )
            _state.update { it.copy(steps = updatedSteps.toList()) }

            try {
                val (output, usedRetry, lastError) = runStepWithOneSelfFixRetry(
                    spec = spec,
                    previousInput = previousInput,
                    stepRunner = stepRunner
                )

                if (output != null) {
                    when (spec.role) {
                        AutoRunEngineRole.PLAN_DESIGN -> planResult = output.text.trim()
                        AutoRunEngineRole.CODE_GENERATE -> codeResult = output.text.trim()
                        AutoRunEngineRole.IMAGE_DESIGN -> {
                            imageLabelResult = output.imageLabel ?: output.text.trim()
                            imagePromptResult = output.imagePrompt ?: previousInput.take(200)
                        }
                        AutoRunEngineRole.CODE_REVIEW -> reviewResult = output.text.trim()
                    }
                    updatedSteps[index] = updatedSteps[index].copy(
                        status = if (usedRetry) AutoRunStepStatus.FIXED_ON_RETRY else AutoRunStepStatus.DONE,
                        attempts = if (usedRetry) 2 else 1,
                        outputPreview = output.text.trim().take(240),
                        failureReason = null
                    )
                } else {
                    val simpleWhy = simplifyErrorMessage(lastError)
                    val failureLine = "${spec.title} failed: $simpleWhy"
                    failures.add(failureLine)
                    if (spec.role == AutoRunEngineRole.IMAGE_DESIGN) {
                        imageErrorResult = simpleWhy
                    }
                    updatedSteps[index] = updatedSteps[index].copy(
                        status = AutoRunStepStatus.FAILED,
                        attempts = 2,
                        failureReason = simpleWhy
                    )
                }
            } finally {
                // Put this engine straight back to sleep once its work is done.
                setEngineAwake(spec.role, awake = false)
                _state.update { it.copy(steps = updatedSteps.toList()) }
            }
        }

        val combinedCode = buildString {
            if (codeResult.isNotBlank()) append(codeResult)
            if (reviewResult.isNotBlank()) {
                if (isNotEmpty()) append("\n\n// --- Code Agent Check ---\n")
                append(reviewResult)
            }
        }.trim()

        val summary = buildSummary(
            command = clean,
            stepCount = pipeline.size,
            failures = failures,
            hasPlan = planResult.isNotBlank(),
            hasCode = codeResult.isNotBlank(),
            hasImage = imageLabelResult.isNotBlank()
        )
        val fullCopy = buildFullCopyText(
            command = clean,
            planText = planResult,
            codeText = combinedCode,
            imageLabel = imageLabelResult,
            imagePrompt = imagePromptResult,
            imageError = imageErrorResult,
            failures = failures
        )

        val finalState = AutoRunState(
            isRunning = false,
            command = clean,
            awaitingBigActionConfirmation = false,
            pendingBigActionCommand = null,
            pendingBigActionReason = null,
            engineAwakeMap = AutoRunEngineRole.entries.associateWith { false },
            steps = updatedSteps.toList(),
            planText = planResult,
            codeText = combinedCode,
            reviewText = reviewResult,
            imageLabel = imageLabelResult,
            imagePrompt = imagePromptResult,
            imageError = imageErrorResult,
            summaryText = summary,
            fullCopyText = fullCopy,
            failedSteps = failures,
            hasCompletedRun = true,
            liveCallPreserved = true,
            lastUpdatedMs = clockMs()
        )
        _state.value = finalState
        onStatusBanner(summary)
        onSpeakSummary(summary)
        return finalState
    }

    private suspend fun runStepWithOneSelfFixRetry(
        spec: AutoRunStepSpec,
        previousInput: String,
        stepRunner: suspend (AutoRunStepSpec, String, String?) -> AutoRunStepOutput
    ): Triple<AutoRunStepOutput?, Boolean, Throwable?> {
        var firstError: Throwable? = null
        try {
            val out = stepRunner(spec, previousInput, null)
            if (isUsableOutput(spec.role, out)) {
                return Triple(out, false, null)
            }
            firstError = IllegalStateException("Empty result returned")
        } catch (e: Exception) {
            firstError = e
        }

        // Self-fix retry ONCE with a clear recovery hint.
        val retryHint = "Previous attempt failed (${simplifyErrorMessage(firstError)}). Fix the problem and produce a clean, complete result."
        return try {
            val retried = stepRunner(spec, previousInput, retryHint)
            if (isUsableOutput(spec.role, retried)) {
                Triple(retried, true, null)
            } else {
                Triple(null, true, IllegalStateException("Retry returned an empty result"))
            }
        } catch (e: Exception) {
            Triple(null, true, e)
        }
    }

    private fun isUsableOutput(role: AutoRunEngineRole, out: AutoRunStepOutput): Boolean =
        when (role) {
            AutoRunEngineRole.IMAGE_DESIGN ->
                out.imageLabel?.isNotBlank() == true || out.text.isNotBlank()
            else -> out.text.isNotBlank()
        }

    fun cancelPendingBigAction() {
        _state.update {
            it.copy(
                awaitingBigActionConfirmation = false,
                pendingBigActionCommand = null,
                pendingBigActionReason = null,
                summaryText = "Big action cancelled. All engines remain asleep."
            )
        }
        sleepAllEngines()
        onStatusBanner("Auto Run big action cancelled.")
    }

    fun clearResult() {
        _state.value = AutoRunState()
    }

    private fun setEngineAwake(role: AutoRunEngineRole, awake: Boolean) {
        _state.update { cur ->
            val map = cur.engineAwakeMap.toMutableMap()
            map[role] = awake
            cur.copy(engineAwakeMap = map)
        }
    }

    private fun sleepAllEngines() {
        _state.update { cur ->
            cur.copy(engineAwakeMap = AutoRunEngineRole.entries.associateWith { false })
        }
    }

    private fun simplifyErrorMessage(err: Throwable?): String {
        val raw = err?.message?.trim().orEmpty()
        if (raw.isBlank()) return "The engine did not respond properly."
        val lower = raw.lowercase(Locale.US)
        return when {
            "429" in lower || "quota" in lower -> "API quota limit reached. Please wait a moment and try again."
            "timeout" in lower || "timed out" in lower -> "Connection timed out while waiting for a response."
            "network" in lower || "unknownhost" in lower -> "Internet connection was unavailable."
            else -> raw.take(140)
        }
    }

    private fun buildSummary(
        command: String,
        stepCount: Int,
        failures: List<String>,
        hasPlan: Boolean,
        hasCode: Boolean,
        hasImage: Boolean
    ): String {
        if (failures.isEmpty()) {
            val parts = buildList {
                if (hasPlan) add("plan")
                if (hasCode) add("code and check")
                if (hasImage) add("sample picture")
            }.joinToString(", ")
            return "Auto Run finished for \"$command\". All $stepCount steps passed ($parts). Everything is in one card on screen."
        }
        val firstFail = failures.first()
        return "Auto Run finished with ${failures.size} failed step(s) for \"$command\". $firstFail"
    }

    private fun buildFullCopyText(
        command: String,
        planText: String,
        codeText: String,
        imageLabel: String,
        imagePrompt: String,
        imageError: String?,
        failures: List<String>
    ): String = buildString {
        appendLine("AUTO RUN RESULT: $command")
        appendLine()
        appendLine("=== PLAN ===")
        appendLine(planText.ifBlank { "(No plan generated)" })
        appendLine()
        appendLine("=== CODE & CHECK ===")
        appendLine(codeText.ifBlank { "(No code generated)" })
        appendLine()
        appendLine("=== SAMPLE PICTURE ===")
        when {
            imageLabel.isNotBlank() -> appendLine("$imageLabel (Prompt: $imagePrompt)")
            imageError != null -> appendLine("Picture failed: $imageError")
            else -> appendLine("(No picture needed for this task)")
        }
        if (failures.isNotEmpty()) {
            appendLine()
            appendLine("=== FAILED STEPS ===")
            failures.forEach { appendLine("- $it") }
        }
    }.trim()

    companion object {
        /**
         * Master engine selects which engines to run automatically from the user's command.
         */
        fun selectPipeline(rawCommand: String): List<AutoRunStepSpec> {
            val clean = rawCommand.trim()
            val q = clean.lowercase(Locale.US)
            val wantsImageOnly = (q.contains("draw ") || q.contains("generate image") ||
                q.contains("make picture") || q.contains("make an image") || q.contains("logo")) &&
                !q.contains("page") && !q.contains("screen") && !q.contains("app") && !q.contains("code")
            val wantsCodeOnly = (q.contains("function") || q.contains("algorithm") ||
                q.contains("script") || q.contains("unit test") || q.contains("fix bug")) &&
                !q.contains("page") && !q.contains("screen") && !q.contains("design") && !q.contains("ui")

            return when {
                wantsImageOnly -> listOf(
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.IMAGE_DESIGN,
                        title = "Image Engine",
                        instruction = "Create a clean sample design image for: $clean"
                    )
                )
                wantsCodeOnly -> listOf(
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.PLAN_DESIGN,
                        title = "Plan & Design Engine",
                        instruction = "Outline the requirements and steps for: $clean"
                    ),
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.CODE_GENERATE,
                        title = "Generate Code Engine",
                        instruction = "Write clean Kotlin code following the plan for: $clean"
                    ),
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.CODE_REVIEW,
                        title = "Code Agent Check",
                        instruction = "Check the Kotlin code for mistakes and return brief fix notes."
                    )
                )
                else -> listOf(
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.PLAN_DESIGN,
                        title = "Plan & Design Engine",
                        instruction = "Decide what this page/feature needs, layout sections, inputs, validation, and user flow for: $clean"
                    ),
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.CODE_GENERATE,
                        title = "Generate Code Engine",
                        instruction = "Write clean Jetpack Compose Kotlin code directly from the plan above for: $clean"
                    ),
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.IMAGE_DESIGN,
                        title = "Image Engine",
                        instruction = "Create a modern mobile UI mockup sample picture matching the design plan for: $clean"
                    ),
                    AutoRunStepSpec(
                        role = AutoRunEngineRole.CODE_REVIEW,
                        title = "Code Agent Check",
                        instruction = "Check the generated Kotlin code for syntax mistakes, missing imports, accessibility, and safety bugs."
                    )
                )
            }
        }

        /**
         * Returns true when the text is plain conversation — all engines stay asleep.
         */
        fun isPlainChat(rawCommand: String): Boolean {
            val q = rawCommand.trim().lowercase(Locale.US)
            if (q.isBlank()) return true
            val actionWords = listOf(
                "auto run", "make a", "make an", "build a", "build an",
                "create a", "create an", "design a", "design an",
                "generate ", "write code", "login page", "signup page", "profile page",
                "dashboard", "calculator", "website", "app screen", "fix bug"
            )
            if (actionWords.any { q.contains(it) }) return false
            val greetings = listOf("hi", "hello", "hey", "salam", "assalam", "how are you", "kaise ho", "thanks", "thank you", "ok", "okay", "good morning", "good night")
            return greetings.any { q == it || q.startsWith("$it ") } || q.split(" ").size <= 4
        }

        /**
         * Returns true when a voice or text command should automatically launch Auto Run.
         */
        fun shouldTriggerAutoRun(rawCommand: String): Boolean {
            val q = rawCommand.trim().lowercase(Locale.US)
            if (q.isBlank() || isPlainChat(q)) return false
            val triggers = listOf(
                "auto run", "autorun",
                "make a ", "make an ", "build a ", "build an ",
                "create a ", "create an ", "design a ", "design an ",
                "login page", "signup page", "register page", "profile page"
            )
            return triggers.any { q.contains(it) }
        }

        /**
         * Returns a short plain-language reason if the command is a big action that needs confirmation first.
         * Everything else runs automatically.
         */
        fun detectBigActionReason(rawCommand: String): String? {
            val q = rawCommand.trim().lowercase(Locale.US)
            return when {
                listOf("send money", "transfer money", "pay ", "payment", "paise bhej", "paisa bhej", "bank transfer", "upi", "easypaisa", "jazzcash").any { q.contains(it) } ->
                    "sending money or payment"
                listOf("delete ", "remove all", "wipe ", "drop table", "clear database", "delete account", "delete file").any { q.contains(it) } ->
                    "deleting data or files"
                listOf("post publicly", "publish ", "tweet ", "post on facebook", "post on instagram", "post on youtube", "upload publicly", "send to everyone").any { q.contains(it) } ->
                    "posting publicly"
                listOf("shutdown server", "shut down server", "kill server", "stop server").any { q.contains(it) } ->
                    "shutting down a server"
                else -> null
            }
        }
    }
}
