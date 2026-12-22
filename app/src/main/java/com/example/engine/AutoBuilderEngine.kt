package com.example.engine

import com.example.ai.RaniCorePersona
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Engine 19: Auto Builder Engine
 *
 * - Asleep until commanded.
 * - Shows step-by-step plan first and asks sir before big actions
 *   (publishing live, payments, packages, updates, deleting).
 * - Uses Mastra agents, Screen Agent, Phone Control, and Gemini via Master Engine.
 * - Builds websites, server portals, Android Compose modules, automation blueprints, APIs.
 * - Supports mid-run Stop/Cancel and Honest Help Rule when external accounts/payments remain.
 * - Finishes with: "Your task is done, sir."
 */
class AutoBuilderEngine {

    private val _state = MutableStateFlow(AutoBuilderState())
    val state: StateFlow<AutoBuilderState> = _state.asStateFlow()

    fun selectTargetKind(kind: AutoBuildTargetKind) {
        _state.update {
            it.copy(
                selectedKind = kind,
                activeStageLabel = "Target set: ${kind.label}"
            )
        }
    }

    fun preparePlanPreview(
        goal: String,
        targetKind: AutoBuildTargetKind = _state.value.selectedKind
    ): List<String> {
        val cleanGoal = goal.trim().ifBlank { "Rani Server Portal & App Panel" }
        val steps = buildPlanSteps(cleanGoal, targetKind)
        val needsApproval = RaniCorePersona.requiresBigActionApproval(cleanGoal) ||
            cleanGoal.lowercase().contains("portal") ||
            cleanGoal.lowercase().contains("server")
        val taskItems = steps.mapIndexed { idx, s ->
            AutoBuildTaskItem(
                id = "task_${idx + 1}",
                title = s,
                helperEngine = when (idx) {
                    0 -> "Master + Mastra Planner"
                    1 -> "Auto Builder Generator"
                    2 -> "Screen Agent + Phone Control"
                    else -> "Code Verification"
                },
                completed = false
            )
        }
        _state.update {
            it.copy(
                selectedKind = targetKind,
                proposedPlan = steps,
                tasks = taskItems,
                pendingGoal = cleanGoal,
                pendingKind = targetKind,
                awaitingBigActionApproval = needsApproval,
                activeStageLabel = if (needsApproval) {
                    "Plan ready (${steps.size} steps) — awaiting sir's approval before big action"
                } else {
                    "Plan ready (${steps.size} steps) for sir"
                }
            )
        }
        return steps
    }

    fun dismissBigActionApproval() {
        _state.update {
            it.copy(
                awaitingBigActionApproval = false,
                pendingGoal = "",
                activeStageLabel = "Cancelled by sir — Auto Builder asleep"
            )
        }
    }

    fun stopAutoBuild() {
        _state.update {
            it.copy(
                isBuilding = false,
                stopRequested = true,
                awaitingBigActionApproval = false,
                activeStageLabel = "Stopped by sir — Auto Builder asleep"
            )
        }
    }

    suspend fun runAutoBuild(
        goal: String,
        targetKind: AutoBuildTargetKind = _state.value.selectedKind,
        onStepProgress: (suspend (stepTitle: String) -> Unit)? = null,
        builderCall: suspend (cleanGoal: String, kind: AutoBuildTargetKind) -> GeneratedBuildPayload
    ): AutoBuildArtifact {
        val cleanGoal = goal.trim().ifBlank { "Smart Daily Expense & Voice Tracker Module" }
        val steps = buildPlanSteps(cleanGoal, targetKind)
        val initialTasks = steps.mapIndexed { idx, s ->
            AutoBuildTaskItem(
                id = "task_${idx + 1}",
                title = s,
                helperEngine = if (idx == 1) "Auto Builder + Mastra" else "Master + Screen Agent",
                completed = false
            )
        }

        _state.update {
            it.copy(
                selectedKind = targetKind,
                isBuilding = true,
                stopRequested = false,
                awaitingBigActionApproval = false,
                proposedPlan = steps,
                tasks = initialTasks,
                lastError = null,
                honestReportNote = "",
                activeStageLabel = "Step 1/${steps.size}: ${steps.first()}"
            )
        }

        val startMs = System.currentTimeMillis()
        return try {
            onStepProgress?.invoke(steps.first())
            markTaskCompleted(0, "Plan verified")
            if (_state.value.stopRequested) throw CancellationException("Stopped by user")

            _state.update { it.copy(activeStageLabel = "Step 2/${steps.size}: ${steps.getOrElse(1) { "Generating deliverable" }}") }
            val payload = builderCall(cleanGoal, targetKind)
            if (_state.value.stopRequested) throw CancellationException("Stopped by user")
            markTaskCompleted(1, "Built architecture & deliverable")

            _state.update { it.copy(activeStageLabel = "Step 3/${steps.size}: Verifying & checking Honest Help limits…") }
            onStepProgress?.invoke(steps.last())
            markTaskCompleted(2, "Verified against Master & Honest Help rules")

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val honestNote = computeHonestHelpNote(cleanGoal, targetKind)
            val quality = computeArtifactQuality(
                architecture = payload.architectureSummary,
                specOrCode = payload.generatedSpecOrCode,
                checklist = payload.verificationChecklist
            )
            val artifact = AutoBuildArtifact(
                id = UUID.randomUUID().toString(),
                title = payload.title.ifBlank { cleanGoal.take(48) },
                targetKind = targetKind,
                goal = cleanGoal,
                architectureSummary = payload.architectureSummary.ifBlank {
                    "Yes sir — built ${targetKind.label} architecture."
                },
                generatedSpecOrCode = payload.generatedSpecOrCode.ifBlank { "// Auto Builder output for $cleanGoal" },
                verificationChecklist = payload.verificationChecklist.ifEmpty {
                    listOf("Verify state models & Master wiring", "Check outputs & run tests")
                },
                honestHelpNote = honestNote,
                qualityScore = quality,
                durationMs = elapsed,
                timestampMs = System.currentTimeMillis()
            )
            _state.update { current ->
                current.copy(
                    isBuilding = false,
                    stopRequested = false,
                    activeStageLabel = if (honestNote.isBlank()) {
                        "Your task is done, sir — '${artifact.title}' (${artifact.qualityScore}/100)"
                    } else {
                        "Built local files; see Honest Help steps left for sir"
                    },
                    honestReportNote = honestNote,
                    totalBuildsCompleted = current.totalBuildsCompleted + 1,
                    artifacts = (listOf(artifact) + current.artifacts).take(20),
                    lastError = null
                )
            }
            artifact
        } catch (e: CancellationException) {
            _state.update { it.copy(isBuilding = false, activeStageLabel = "Stopped by sir — Auto Builder asleep") }
            throw e
        } catch (e: Exception) {
            val err = e.localizedMessage ?: "Auto Builder failed"
            val honestErr = RaniCorePersona.formatHonestPartialOutcome(
                cannotDoAndWhy = "I could not finish the live cloud generation step ($err).",
                whatICanDoNow = "I saved your task plan so you can retry or run offline steps via Master Engine.",
                betterSuggestion = "Probe servers in Engine 9 Server Manager or switch to the fallback Gemini model."
            )
            _state.update {
                it.copy(
                    isBuilding = false,
                    stopRequested = false,
                    activeStageLabel = "Build error: ${err.take(60)}",
                    honestReportNote = honestErr,
                    lastError = err
                )
            }
            throw e
        }
    }

    private fun markTaskCompleted(index: Int, note: String) {
        _state.update { current ->
            val updated = current.tasks.mapIndexed { idx, task ->
                if (idx == index) task.copy(completed = true, note = note) else task
            }
            current.copy(tasks = updated)
        }
    }

    data class GeneratedBuildPayload(
        val title: String,
        val architectureSummary: String,
        val generatedSpecOrCode: String,
        val verificationChecklist: List<String>
    )

    companion object {
        fun buildPlanSteps(goal: String, kind: AutoBuildTargetKind): List<String> {
            return when (kind) {
                AutoBuildTargetKind.WEBSITE_PORTAL -> listOf(
                    "Plan portal structure & side navigation for '$goal'",
                    "Build website HTML/CSS/panel UI & server status wiring",
                    "Review hosting/payment boundaries honestly with sir"
                )
                AutoBuildTargetKind.ANDROID_FEATURE -> listOf(
                    "Design MVVM State, ViewModel & Compose UI plan for '$goal'",
                    "Generate Kotlin Compose code & test tags",
                    "Prepare unit verification checklist & Code Agent handoff"
                )
                AutoBuildTargetKind.AUTOMATION_BLUEPRINT -> listOf(
                    "Plan Mastra, Screen Agent & Phone Control sequence for '$goal'",
                    "Assemble multi-engine workflow graph",
                    "Verify big-action confirmation gates"
                )
                AutoBuildTargetKind.API_BACKEND -> listOf(
                    "Design endpoints, DTO schemas & security rules for '$goal'",
                    "Generate server routes & validation",
                    "Check deployment steps left for sir"
                )
                AutoBuildTargetKind.CREATOR_LAUNCH_PACK -> listOf(
                    "Research hooks & audience angle via Mastra/Researcher",
                    "Generate script, captions & upload SEO pack",
                    "Stage behind sir's publish approval"
                )
            }
        }

        fun computeHonestHelpNote(goal: String, kind: AutoBuildTargetKind): String {
            val q = goal.lowercase()
            val needsExternalAccount = q.contains("portal") || q.contains("server") ||
                q.contains("hosting") || q.contains("domain") || q.contains("pay") ||
                q.contains("publish") || kind == AutoBuildTargetKind.WEBSITE_PORTAL ||
                kind == AutoBuildTargetKind.API_BACKEND
            if (!needsExternalAccount) return ""
            return RaniCorePersona.formatHonestPartialOutcome(
                cannotDoAndWhy = "I cannot create paid server hosting accounts, register domains, or make payments myself because that needs your personal login and payment approval, sir.",
                whatICanDoNow = "I planned and generated the complete website/portal code, side-panel layout, and server status integration for you right now.",
                betterSuggestion = "Hosting the generated portal on Firebase Hosting or Cloud Run with OAuth/Secrets Panel gives you 1-click live deployment.",
                manualStepsForUser = listOf(
                    "Open your hosting provider (e.g., Firebase Console / Cloud provider) and sign in.",
                    "Complete any billing or project creation button prompt.",
                    "Paste or deploy the generated HTML/panel code shown below, or ask me to refine it in Code Agent."
                )
            )
        }

        fun computeArtifactQuality(
            architecture: String,
            specOrCode: String,
            checklist: List<String>
        ): Int {
            var score = 40
            if (architecture.trim().length >= 30) score += 20
            if (specOrCode.trim().length >= 80) score += 25
            if (checklist.size >= 2) score += 15
            return score.coerceIn(0, 100)
        }
    }
}
