package com.example.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Runtime performance telemetry tracked per engine so the Master Team Engine
 * automatically picks the fastest, healthiest engine without asking the user.
 */
data class EnginePerfStats(
    val engineId: String,
    val runs: Int = 0,
    val successes: Int = 0,
    val failures: Int = 0,
    val timeouts: Int = 0,
    val consecutiveFailures: Int = 0,
    val avgLatencyMs: Double = 350.0,
    val lastError: String = "",
    val lastUpdatedMs: Long = 0L
) {
    /**
     * Higher score = better runtime choice.
     * - Healthy new engine starts around 88.
     * - Success rate dominates (0..70 pts).
     * - Low latency bonus (0..30 pts).
     * - Consecutive failures strongly penalize stalled/broken engines so traffic auto-routes away.
     */
    val performanceScore: Double
        get() {
            val successRate = if (runs == 0) 0.90 else successes.toDouble() / runs.toDouble()
            val latencyScore = (30.0 - (avgLatencyMs / 250.0)).coerceIn(0.0, 30.0)
            val failurePenalty = (consecutiveFailures * 28.0).coerceAtMost(84.0)
            return (successRate * 70.0 + latencyScore - failurePenalty).coerceAtLeast(0.0)
        }
}

enum class TeamSubTaskStatus {
    QUEUED,
    RUNNING,
    SWITCHED_FALLBACK,
    DONE,
    FAILED
}

data class TeamSubTaskSpec(
    val id: String,
    val title: String,
    val subPrompt: String,
    val preferredEngine: String,
    val backupEngines: List<String>,
    val timeoutMs: Long = 18_000L
)

data class TeamSubTaskResult(
    val id: String,
    val title: String,
    val subPrompt: String,
    val selectedEngine: String,
    val engineUsed: String,
    val attemptedEngines: List<String>,
    val status: TeamSubTaskStatus,
    val outputText: String,
    val errorNote: String = "",
    val switchoverNote: String = "",
    val durationMs: Long = 0L,
    val usedFailover: Boolean = false
)

data class TeamRunSnapshot(
    val runId: String = "",
    val rootPrompt: String = "",
    val isRunning: Boolean = false,
    val coreModel: String = "models/gemini-3.5-flash-lite",
    val completionPercent: Int = 0,
    val subTasksTotal: Int = 0,
    val subTasksDone: Int = 0,
    val subTasksFailed: Int = 0,
    val failoverCount: Int = 0,
    val results: List<TeamSubTaskResult> = emptyList(),
    val errorLines: List<String> = emptyList(),
    val switchoverNotes: List<String> = emptyList(),
    val combinedSummary: String = "",
    val spokenSummary: String = "",
    val totalDurationMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * Result returned by an individual engine executor plugged into the Team Orchestrator.
 */
data class TeamWorkerOutput(
    val text: String,
    val routeLabel: String = "",
    val url: String? = null,
    val extraImagePath: String? = null
)

/**
 * Parallel Multi-Engine Team Orchestrator:
 * - Breaks incoming prompts into 1..4 modular sub-tasks automatically.
 * - Scores every engine on real latency, success rate, and consecutive failures.
 * - Selects the best-performing engine automatically without asking the user.
 * - Runs all sub-tasks concurrently in the background via coroutines.
 * - On timeout/stall or error, automatically switches to the next healthiest backup engine.
 * - Emits live progress, exact errors, and switchover reasons to StateFlow for clear screen display
 *   plus a concise spoken summary for automatic TTS announcement.
 */
class TeamOrchestratorEngine(
    val coreModelName: String = "models/gemini-3.5-flash-lite"
) {
    private val statsMap = ConcurrentHashMap<String, EnginePerfStats>()
    private val _snapshot = MutableStateFlow(TeamRunSnapshot(coreModel = coreModelName))
    val snapshot: StateFlow<TeamRunSnapshot> = _snapshot.asStateFlow()

    /**
     * Ordered backup candidates used when an engine stalls or throws an error.
     */
    private val backupMatrix: Map<String, List<String>> = mapOf(
        "google_search" to listOf("server_search_backup", "local_gemini_fallback"),
        "image_studio" to listOf("pollinations_fallback", "ai_horde_fallback"),
        "customer_finder" to listOf("google_search", "local_gemini_fallback"),
        "customer_dealing" to listOf("local_gemini_fallback", "server_management"),
        "security_guard" to listOf("local_gemini_fallback"),
        "room_voices" to listOf("local_gemini_fallback"),
        "room_admin" to listOf("translation", "local_gemini_fallback"),
        "code_agent" to listOf("server_engine_backup", "local_gemini_fallback"),
        "docs_coach" to listOf("server_engine_backup", "local_gemini_fallback"),
        "translation" to listOf("local_gemini_fallback"),
        "video_generator" to listOf("creator_agents", "server_engine_backup", "local_gemini_fallback"),
        "automation" to listOf("server_engine_backup", "local_gemini_fallback"),
        "server_management" to listOf("server_engine_backup", "local_gemini_fallback"),
        "master_controller" to listOf("server_engine_backup", "local_gemini_fallback")
    )

    fun getEngineStatsSnapshot(): List<EnginePerfStats> =
        statsMap.values.sortedByDescending { it.performanceScore }

    fun getStats(engineId: String): EnginePerfStats =
        statsMap[engineId] ?: EnginePerfStats(engineId = engineId)

    fun recordOutcome(
        engineId: String,
        succeeded: Boolean,
        latencyMs: Long,
        timedOut: Boolean = false,
        errorMessage: String = ""
    ) {
        statsMap.compute(engineId) { _, existing ->
            val cur = existing ?: EnginePerfStats(engineId = engineId)
            val safeLatency = latencyMs.coerceAtLeast(1L).toDouble()
            val newAvg = if (cur.runs == 0) safeLatency else (cur.avgLatencyMs * 0.65) + (safeLatency * 0.35)
            cur.copy(
                runs = cur.runs + 1,
                successes = cur.successes + if (succeeded) 1 else 0,
                failures = cur.failures + if (succeeded) 0 else 1,
                timeouts = cur.timeouts + if (timedOut) 1 else 0,
                consecutiveFailures = if (succeeded) 0 else cur.consecutiveFailures + 1,
                avgLatencyMs = newAvg,
                lastError = if (succeeded) "" else errorMessage.take(140),
                lastUpdatedMs = System.currentTimeMillis()
            )
        }
    }

    /**
     * Auto-selects the highest-scoring engine from the primary choice and its healthy backups.
     * Never asks the user which engine to run.
     */
    fun selectBestEngine(preferredEngine: String, extraBackups: List<String> = emptyList()): List<String> {
        val candidates = (listOf(preferredEngine) + extraBackups + backupMatrix[preferredEngine].orEmpty() + listOf("local_gemini_fallback"))
            .filter { it.isNotBlank() }
            .distinct()
        return candidates.sortedWith(
            compareByDescending<String> { engineId ->
                val st = getStats(engineId)
                // Give preferred engine a small affinity boost only when healthy (0 consecutive failures).
                val affinity = if (engineId == preferredEngine && st.consecutiveFailures == 0) 6.0 else 0.0
                st.performanceScore + affinity
            }.thenBy { if (it == preferredEngine) 0 else 1 }
        )
    }

    /**
     * Automatically splits a user prompt into specialized sub-tasks for parallel team execution.
     */
    fun planSubTasks(prompt: String, primaryHint: String = ""): List<TeamSubTaskSpec> {
        val clean = prompt.trim()
        if (clean.isBlank()) return emptyList()

        // Split multi-part instructions on Urdu/English conjunctions and punctuation.
        val rawSegments = clean
            .split(Regex("""(?i)(?:\n+|;|(?:\s+(?:aur|and|phir|then|also|plus)\s+)|(?:،|۔|\s+اور\s+|\s+پھر\s+|\s+بھی\s+))"""))
            .map { it.trim() }
            .filter { it.length >= 4 }

        val candidates = if (rawSegments.size in 2..4) {
            rawSegments
        } else {
            detectImplicitDomains(clean, primaryHint)
        }

        val usedEngines = mutableSetOf<String>()
        return candidates.take(4).mapIndexed { index, part ->
            val engine = matchEngineForSubTask(part, primaryHint.takeIf { index == 0 } ?: "")
            val id = "sub_${index + 1}_${UUID.randomUUID().toString().take(4)}"
            val title = buildSubTaskTitle(engine, part, index + 1)
            val backups = backupMatrix[engine].orEmpty().ifEmpty { listOf("local_gemini_fallback") }
            usedEngines += engine
            TeamSubTaskSpec(
                id = id,
                title = title,
                subPrompt = part,
                preferredEngine = engine,
                backupEngines = backups,
                timeoutMs = when (engine) {
                    "image_studio" -> 45_000L
                    "google_search", "customer_finder" -> 22_000L
                    else -> 18_000L
                }
            )
        }
    }

    private fun detectImplicitDomains(cleanPrompt: String, primaryHint: String): List<String> {
        val q = cleanPrompt.lowercase()
        val matched = mutableListOf<String>()
        val domainChecks = listOf(
            "google_search" to listOf("search", "news", "weather", "rate", "gold", "latest", "today", "price", "سرچ", "خبر", "موسم", "تازہ"),
            "image_studio" to listOf("image", "photo", "poster", "thumbnail", "logo", "tasveer", "draw", "تصویر", "فوٹو", "پوسٹر", "لوگو"),
            "customer_finder" to listOf("find customer", "leads", "communities", "groups", "customer find", "گاہک ڈھونڈ"),
            "customer_dealing" to listOf("deal", "coin rate", "reseller", "bonus", "closing", "ڈیل", "کوائن", "ری سیلر"),
            "code_agent" to listOf("code", "bug", "error", "fix", "patch", "deploy", "api", "کوڈ", "بگ", "ایرر"),
            "docs_coach" to listOf("summary", "document", "pdf", "report", "checklist", "خلاصہ", "رپورٹ", "دستاویز"),
            "translation" to listOf("translate", "urdu mein", "english mein", "tarjuma", "ترجمہ"),
            "security_guard" to listOf("security", "hack", "lockdown", "injection", "unknown voice", "سیکیورٹی", "ہیک", "لاک ڈاؤن"),
            "room_admin" to listOf("room admin", "complaint", "agency role", "روم ایڈمن", "شکایت"),
            "room_voices" to listOf("mic number", "whose turn", "50 users", "مائیک نمبر", "باری")
        )
        for ((_, keywords) in domainChecks) {
            if (keywords.any { it in q }) {
                matched += keywords.first { it in q }
            }
        }
        // Only split implicitly when 2+ genuinely distinct engine domains appear in a single prompt.
        return if (matched.size >= 2) {
            val parts = mutableListOf<String>()
            for ((engine, keywords) in domainChecks) {
                if (keywords.any { it in q } && parts.size < 3) {
                    parts += "$cleanPrompt [focus: $engine]"
                }
            }
            parts
        } else {
            listOf(cleanPrompt)
        }
    }

    fun matchEngineForSubTask(text: String, hint: String = ""): String {
        val q = text.lowercase()
        val focusMatch = Regex("""\[focus:\s*([a-z_]+)]""").find(q)?.groupValues?.get(1)
        if (!focusMatch.isNullOrBlank()) return focusMatch

        return when {
            containsAny(q, "security", "hack", "lockdown", "injection", "intruder", "unknown voice", "سیکیورٹی", "ہیک", "لاک ڈاؤن") -> "security_guard"
            containsAny(q, "find customer", "customer find", "leads", "communities", "outreach", "groups", "گاہک ڈھونڈ") -> "customer_finder"
            containsAny(q, "customer deal", "coin rate", "reseller", "bonus per coin", "close deal", "ڈیل", "کوائن", "ری سیلر") -> "customer_dealing"
            containsAny(q, "room voices", "mic number", "whose turn", "50 users", "overlapping voice", "مائیک نمبر", "باری") -> "room_voices"
            containsAny(q, "room admin", "agency role", "complaint", "24 hour support", "روم ایڈمن", "شکایت") -> "room_admin"
            containsAny(q, "image", "photo", "poster", "thumbnail", "logo", "tasveer", "draw", "wallpaper", "تصویر", "فوٹو", "پوسٹر", "لوگو") -> "image_studio"
            containsAny(q, "search", "weather", "news", "price", "rate", "latest", "today", "score", "سرچ", "موسم", "خبر", "ریٹ") -> "google_search"
            containsAny(q, "code", "bug", "fix", "patch", "script", "deploy", "api", "kotlin", "node", "کوڈ", "بگ", "ڈپلائے") -> "code_agent"
            containsAny(q, "translate", "tarjuma", "urdu mein", "english mein", "ترجمہ") -> "translation"
            containsAny(q, "doc", "pdf", "summary", "report", "checklist", "note", "خلاصہ", "رپورٹ", "دستاویز") -> "docs_coach"
            containsAny(q, "video", "youtube", "reel", "short", "ویڈیو") -> "video_generator"
            containsAny(q, "server", "railway", "fly.io", "health", "backup", "failover", "سرور") -> "server_management"
            containsAny(q, "automate", "schedule", "routine", "آٹومیشن") -> "automation"
            hint.isNotBlank() -> hint
            else -> "master_controller"
        }
    }

    private fun buildSubTaskTitle(engine: String, part: String, index: Int): String {
        val label = engine.replace("_", " ").replaceFirstChar { it.uppercase() }
        val snippet = part.replace(Regex("""\[focus:\s*[a-z_]+]"""), "").trim().take(42)
        return "Team #$index • $label: $snippet"
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { it in text }

    /**
     * Executes all planned sub-tasks in parallel with per-subtask timeout and automatic
     * failover to the next best healthy backup engine when any engine stalls or throws.
     */
    suspend fun runTeamTask(
        rootPrompt: String,
        primaryHint: String = "",
        explicitSubTasks: List<TeamSubTaskSpec>? = null,
        onProgress: ((TeamRunSnapshot) -> Unit)? = null,
        executeOnEngine: suspend (engineId: String, spec: TeamSubTaskSpec) -> TeamWorkerOutput
    ): TeamRunSnapshot = coroutineScope {
        val runId = "team_${UUID.randomUUID().toString().take(8)}"
        val startedAtMs = System.currentTimeMillis()
        val tasks = explicitSubTasks ?: planSubTasks(rootPrompt, primaryHint)
        if (tasks.isEmpty()) {
            val emptySnap = TeamRunSnapshot(
                runId = runId,
                rootPrompt = rootPrompt,
                isRunning = false,
                coreModel = coreModelName,
                completionPercent = 100,
                combinedSummary = "Koi task text nahi mila.",
                spokenSummary = "Sir, koi task nahi mila.",
                updatedAtMs = System.currentTimeMillis()
            )
            _snapshot.value = emptySnap
            onProgress?.invoke(emptySnap)
            return@coroutineScope emptySnap
        }

        val initialResults = tasks.map { spec ->
            val ordered = selectBestEngine(spec.preferredEngine, spec.backupEngines)
            val chosen = ordered.first()
            TeamSubTaskResult(
                id = spec.id,
                title = spec.title,
                subPrompt = spec.subPrompt,
                selectedEngine = chosen,
                engineUsed = chosen,
                attemptedEngines = emptyList(),
                status = TeamSubTaskStatus.QUEUED,
                outputText = ""
            )
        }

        val progressResults = ConcurrentHashMap<String, TeamSubTaskResult>()
        initialResults.forEach { progressResults[it.id] = it }
        val completedCount = AtomicInteger(0)

        fun publishProgress(isRunning: Boolean) {
            val orderedList = tasks.mapNotNull { progressResults[it.id] }
            val doneCount = orderedList.count { it.status == TeamSubTaskStatus.DONE || it.status == TeamSubTaskStatus.SWITCHED_FALLBACK }
            val failCount = orderedList.count { it.status == TeamSubTaskStatus.FAILED }
            val failovers = orderedList.count { it.usedFailover }
            val pct = if (!isRunning) 100 else ((doneCount + failCount) * 80 / tasks.size.coerceAtLeast(1) + 15).coerceIn(15, 95)
            val errors = orderedList.mapNotNull { it.errorNote.takeIf(String::isNotBlank) }
            val switches = orderedList.mapNotNull { it.switchoverNote.takeIf(String::isNotBlank) }
            val snap = TeamRunSnapshot(
                runId = runId,
                rootPrompt = rootPrompt.trim(),
                isRunning = isRunning,
                coreModel = coreModelName,
                completionPercent = pct,
                subTasksTotal = tasks.size,
                subTasksDone = doneCount,
                subTasksFailed = failCount,
                failoverCount = failovers,
                results = orderedList,
                errorLines = errors,
                switchoverNotes = switches,
                totalDurationMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L),
                updatedAtMs = System.currentTimeMillis()
            )
            _snapshot.value = snap
            onProgress?.invoke(snap)
        }

        publishProgress(isRunning = true)

        val finished = tasks.map { spec ->
            async {
                val orderedCandidates = selectBestEngine(spec.preferredEngine, spec.backupEngines)
                val firstChoice = orderedCandidates.first()
                progressResults[spec.id] = progressResults[spec.id]!!.copy(
                    status = TeamSubTaskStatus.RUNNING,
                    selectedEngine = firstChoice,
                    engineUsed = firstChoice
                )
                publishProgress(isRunning = true)

                val attempted = mutableListOf<String>()
                val errorParts = mutableListOf<String>()
                var switchNote = ""
                var winnerEngine = firstChoice
                var winnerOutput: TeamWorkerOutput? = null
                var subStartMs = System.currentTimeMillis()
                var usedFailover = false

                for ((attemptIdx, candidateEngine) in orderedCandidates.withIndex()) {
                    attempted += candidateEngine
                    val attemptStart = System.currentTimeMillis()
                    try {
                        val workerOut = withTimeout(spec.timeoutMs) {
                            executeOnEngine(candidateEngine, spec)
                        }
                        val elapsed = (System.currentTimeMillis() - attemptStart).coerceAtLeast(1L)
                        recordOutcome(candidateEngine, succeeded = true, latencyMs = elapsed)
                        winnerEngine = workerOut.routeLabel.ifBlank { candidateEngine }
                        winnerOutput = workerOut
                        if (attemptIdx > 0) {
                            usedFailover = true
                            switchNote = "$firstChoice fail/stall hua → automatically $candidateEngine par switch kiya."
                        }
                        break
                    } catch (ce: CancellationException) {
                        if (ce is TimeoutCancellationException) {
                            val elapsed = (System.currentTimeMillis() - attemptStart).coerceAtLeast(1L)
                            val msg = "$candidateEngine timeout (${spec.timeoutMs}ms)"
                            recordOutcome(candidateEngine, succeeded = false, latencyMs = elapsed, timedOut = true, errorMessage = msg)
                            errorParts += msg
                        } else {
                            // Propagate real coroutine cancellation cleanly.
                            throw ce
                        }
                    } catch (e: Exception) {
                        val elapsed = (System.currentTimeMillis() - attemptStart).coerceAtLeast(1L)
                        val reason = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                        recordOutcome(candidateEngine, succeeded = false, latencyMs = elapsed, errorMessage = reason)
                        errorParts += "$candidateEngine error: ${reason.take(120)}"
                    }
                }

                val subDuration = (System.currentTimeMillis() - subStartMs).coerceAtLeast(1L)
                val result = if (winnerOutput != null) {
                    TeamSubTaskResult(
                        id = spec.id,
                        title = spec.title,
                        subPrompt = spec.subPrompt,
                        selectedEngine = firstChoice,
                        engineUsed = winnerEngine,
                        attemptedEngines = attempted.toList(),
                        status = if (usedFailover) TeamSubTaskStatus.SWITCHED_FALLBACK else TeamSubTaskStatus.DONE,
                        outputText = winnerOutput.text.trim(),
                        errorNote = if (errorParts.isNotEmpty()) errorParts.joinToString(" | ") else "",
                        switchoverNote = switchNote,
                        durationMs = subDuration,
                        usedFailover = usedFailover
                    )
                } else {
                    TeamSubTaskResult(
                        id = spec.id,
                        title = spec.title,
                        subPrompt = spec.subPrompt,
                        selectedEngine = firstChoice,
                        engineUsed = attempted.lastOrNull() ?: firstChoice,
                        attemptedEngines = attempted.toList(),
                        status = TeamSubTaskStatus.FAILED,
                        outputText = "",
                        errorNote = errorParts.joinToString(" | ").ifBlank { "All team engines failed." },
                        switchoverNote = if (attempted.size > 1) "Tamam backup engines try kiye gaye: ${attempted.joinToString(" → ")}" else "",
                        durationMs = subDuration,
                        usedFailover = attempted.size > 1
                    )
                }

                progressResults[spec.id] = result
                completedCount.incrementAndGet()
                publishProgress(isRunning = true)
                result
            }
        }.awaitAll()

        val doneCount = finished.count { it.status == TeamSubTaskStatus.DONE || it.status == TeamSubTaskStatus.SWITCHED_FALLBACK }
        val failCount = finished.count { it.status == TeamSubTaskStatus.FAILED }
        val failovers = finished.count { it.usedFailover }
        val errors = finished.mapNotNull { it.errorNote.takeIf(String::isNotBlank) }
        val switches = finished.mapNotNull { it.switchoverNote.takeIf(String::isNotBlank) }
        val totalDuration = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)

        val combinedText = formatCombinedReport(finished, coreModelName, totalDuration)
        val spokenText = formatSpokenSummary(doneCount, failCount, failovers, errors, finished)

        val finalSnap = TeamRunSnapshot(
            runId = runId,
            rootPrompt = rootPrompt.trim(),
            isRunning = false,
            coreModel = coreModelName,
            completionPercent = 100,
            subTasksTotal = finished.size,
            subTasksDone = doneCount,
            subTasksFailed = failCount,
            failoverCount = failovers,
            results = finished,
            errorLines = errors,
            switchoverNotes = switches,
            combinedSummary = combinedText,
            spokenSummary = spokenText,
            totalDurationMs = totalDuration,
            updatedAtMs = System.currentTimeMillis()
        )
        _snapshot.value = finalSnap
        onProgress?.invoke(finalSnap)
        finalSnap
    }

    private fun formatCombinedReport(
        results: List<TeamSubTaskResult>,
        modelName: String,
        totalDurationMs: Long
    ): String = buildString {
        if (results.size == 1) {
            val single = results.first()
            if (single.status == TeamSubTaskStatus.FAILED) {
                append("Team Engine Error (${single.engineUsed}): ${single.errorNote}")
            } else {
                append(single.outputText)
                if (single.usedFailover && single.switchoverNote.isNotBlank()) {
                    append("\n\n[Auto-Switch]: ${single.switchoverNote}")
                }
            }
            return@buildString
        }

        appendLine("Team Report (${results.size} parallel parts • $modelName • ${totalDurationMs}ms):")
        results.forEachIndexed { idx, res ->
            val icon = when (res.status) {
                TeamSubTaskStatus.DONE -> "✓"
                TeamSubTaskStatus.SWITCHED_FALLBACK -> "⇄"
                TeamSubTaskStatus.FAILED -> "✕"
                else -> "•"
            }
            appendLine()
            appendLine("$icon Part ${idx + 1} [${res.engineUsed}]: ${res.subPrompt.replace(Regex("""\[focus:\s*[a-z_]+]"""), "").trim()}")
            if (res.outputText.isNotBlank()) {
                appendLine(res.outputText.take(1200))
            }
            if (res.switchoverNote.isNotBlank()) {
                appendLine("Auto-Switch: ${res.switchoverNote}")
            }
            if (res.errorNote.isNotBlank() && res.status == TeamSubTaskStatus.FAILED) {
                appendLine("Error: ${res.errorNote}")
            }
        }
    }.trim()

    private fun formatSpokenSummary(
        doneCount: Int,
        failCount: Int,
        failovers: Int,
        errors: List<String>,
        results: List<TeamSubTaskResult>
    ): String = buildString {
        when {
            doneCount > 0 && failCount == 0 -> {
                if (results.size == 1) {
                    append("Sir, kaam mukammal ho gaya")
                    if (failovers > 0) append(" backup engine par auto-switch karke")
                    append(". ${results.first().outputText.take(140)}")
                } else {
                    append("Sir, team ke tamam $doneCount hissay aik saath mukammal ho gaye")
                    if (failovers > 0) append(" aur $failovers dafa auto-switch hua")
                    append(". Natija screen par dikha diya hai.")
                }
            }
            doneCount > 0 && failCount > 0 -> {
                append("Sir, team ke $doneCount hissay mukammal hue aur $failCount mein error aaya. Wajah: ${errors.firstOrNull()?.take(90) ?: "unknown error"}. Screen par tafseel dikha di hai.")
            }
            else -> {
                append("Sir, kaam fail ho gaya. Wajah: ${errors.firstOrNull()?.take(110) ?: "tamam engines ne error diya"}.")
            }
        }
    }
}
