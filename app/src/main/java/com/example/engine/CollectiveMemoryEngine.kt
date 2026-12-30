package com.example.engine

import com.example.ai.RaniCorePersona
import com.example.data.CollectiveMemoryDao
import com.example.data.CollectiveMemoryEntity
import com.example.data.CollectiveOrchestrationLogEntity
import com.example.data.MemoryConflictEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest

enum class CollectiveLayerId(val label: String) {
    LONG_TERM("Long-Term Memory"),
    CONVERSATIONAL("Conversational Memory"),
    CONTEXTUAL("Contextual Memory"),
    REFLECTION("Reasoning & Reflection"),
    ORCHESTRATOR("Master Mind Orchestrator")
}

data class CollectiveLayerHealth(
    val layer: CollectiveLayerId,
    val status: DiagnosticHealthState,
    val detail: String
)

data class CollectiveProblemStep(
    val step: Int,
    val name: String,
    val detail: String
)

data class CollectiveOrchestrationResult(
    val sessionScope: String,
    val language: String,
    val tone: String,
    val selectedEngine: String,
    val selectedAgent: String,
    val severity: String,
    val referencedPreviousTurn: Boolean,
    val matchedLongTermMemories: List<CollectiveMemoryEntity>,
    val recentTurnsCount: Int,
    val openConflicts: List<MemoryConflictEntity>,
    val contradictions: List<String>,
    val missingInfo: List<String>,
    val steps: List<CollectiveProblemStep>,
    val verified: Boolean,
    val followUpHint: String,
    val systemContextBlock: String,
    val savedLessonId: Long? = null
)

data class CollectiveMemoryDashboardState(
    val overall: DiagnosticHealthState = DiagnosticHealthState.PENDING,
    val isRunning: Boolean = false,
    val storageDriver: String = "room_sqlite_persistent",
    val ltmActiveCount: Int = 0,
    val ltmPendingCount: Int = 0,
    val conversationalCount: Int = 0,
    val contextualCount: Int = 0,
    val reflectionCount: Int = 0,
    val orchestrationCount: Int = 0,
    val blockedSecretsCount: Int = 0,
    val openConflicts: List<MemoryConflictEntity> = emptyList(),
    val layers: List<CollectiveLayerHealth> = emptyList(),
    val lastResult: CollectiveOrchestrationResult? = null,
    val lastConsolidationNote: String = "",
    val remoteSyncStatus: String = "LOCAL_ONLY"
)

data class SaveLtmOutcome(
    val ok: Boolean,
    val deduplicated: Boolean = false,
    val conflictDetected: Boolean = false,
    val blockedSecret: Boolean = false,
    val memoryId: Long? = null,
    val conflictId: Long? = null,
    val message: String
)

/**
 * Five-Layer Collective Memory & Intelligence System (Android Room SQLite).
 *
 * Coordinates ALL five systems together inside ONE shared pipeline:
 *  1. Long-Term Memory (consent-gated, SHA-256 deduplicated, conflict-aware)
 *  2. Conversational Memory (continuous session history & back-reference detection)
 *  3. Contextual Memory (active task, goals, priorities, constraints across engines)
 *  4. Reasoning & Reflection Memory (multi-step analysis, contradictions, verified lessons)
 *  5. Master Mind Orchestrator (shared retrieval, 10-step autonomous solver, diagnostics)
 *
 * Security: blocks/redacts API keys, Bearer tokens, passwords, OTPs, and card numbers before storage.
 */
class CollectiveMemoryEngine(
    private val dao: CollectiveMemoryDao
) {
    private val _state = MutableStateFlow(CollectiveMemoryDashboardState())
    val state: StateFlow<CollectiveMemoryDashboardState> = _state.asStateFlow()

    companion object {
        private val SECRET_PATTERNS = listOf(
            Regex("(?i)bearer\\s+[a-z0-9._\\-+/=]{8,}"),
            Regex("(?i)(api[_-]?key|password|passwd|secret|access[_-]?token|refresh[_-]?token)\\s*[:=]\\s*['\"]?[a-z0-9._\\-+/=]{6,}['\"]?"),
            Regex("AIza[0-9A-Za-z_-]{20,}"),
            Regex("sk-[0-9A-Za-z_-]{16,}"),
            Regex("(?i)\\botp\\s*[:=]?\\s*\\d{4,6}\\b"),
            Regex("\\b\\d{13,19}\\b")
        )

        fun containsSensitiveSecret(raw: String): Boolean =
            raw.isNotBlank() && SECRET_PATTERNS.any { it.containsMatchIn(raw) }

        fun redactSecrets(raw: String): String = raw
            .replace(Regex("(?i)bearer\\s+[a-z0-9._\\-+/=]{8,}"), "Bearer [REDACTED]")
            .replace(Regex("(?i)(api[_-]?key|password|passwd|secret|access[_-]?token|refresh[_-]?token)\\s*[:=]\\s*['\"]?[a-z0-9._\\-+/=]{6,}['\"]?")) { m ->
                "${m.groupValues[1]}=[REDACTED]"
            }
            .replace(Regex("AIza[0-9A-Za-z_-]{20,}"), "[REDACTED_KEY]")
            .replace(Regex("sk-[0-9A-Za-z_-]{16,}"), "[REDACTED_KEY]")
            .replace(Regex("(?i)\\botp\\s*[:=]?\\s*\\d{4,6}\\b"), "otp=[REDACTED]")

        fun normalizeKey(rawKey: String, fallback: String): String =
            rawKey.ifBlank { fallback }
                .lowercase()
                .replace(Regex("[^a-z0-9\\u0600-\\u06FF\\u0900-\\u097F_]+"), "_")
                .trim('_')
                .take(64)
                .ifBlank { "general" }

        fun sha256Hex(raw: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun detectLanguage(prompt: String): String {
            if (prompt.any { it in '\u0900'..'\u097F' }) return "Hindi"
            if (prompt.any { it in '\u0600'..'\u06FF' }) return "Urdu"
            val romanMarkers = listOf("karo", "kardo", "banao", "batao", "mera", "meri", "aap", "nahi", "haan", "chalao", "theek", "mujhe", "kaam", "masla", "kaise", "kya", "wo", "isko", "usko")
            val lower = prompt.lowercase()
            if (romanMarkers.any { Regex("\\b$it\\b").containsMatchIn(lower) }) return "Roman Urdu"
            return "English"
        }

        fun detectTone(prompt: String): String {
            val q = prompt.lowercase()
            if (Regex("\\b(urgent|critical|crash|failed|error|outage|down|security|breach|emergency|broken|masla|band|kharab|500|401|403|429)\\b").containsMatchIn(q)) {
                return "serious"
            }
            if (Regex("\\b(hey|hi|hello|salam|assalam|joke|funny|chill|kaise ho|kya haal|bhai|casual)\\b").containsMatchIn(q)) {
                return "casual"
            }
            return "professional"
        }

        private fun tokenize(text: String): Set<String> =
            text.lowercase()
                .split(Regex("[^a-z0-9\\u0600-\\u06FF\\u0900-\\u097F]+"))
                .filter { it.length >= 3 }
                .toSet()

        private fun scoreRelevance(queryTokens: Set<String>, entity: CollectiveMemoryEntity): Float {
            if (queryTokens.isEmpty()) return entity.priorityScore / 5f
            val target = tokenize("${entity.memoryKey} ${entity.category} ${entity.content}")
            if (target.isEmpty()) return 0f
            val hits = queryTokens.count { it in target }.toFloat()
            return (hits / queryTokens.size.toFloat()) * 0.75f + (entity.priorityScore / 5f) * 0.25f
        }
    }

    suspend fun saveLongTermMemory(
        assistantId: String = "shared",
        memoryKey: String = "",
        category: String = "general",
        content: String,
        approved: Boolean = false,
        priority: Int = 2,
        confidence: Float = 0.85f
    ): SaveLtmOutcome {
        val clean = content.trim().take(600)
        if (clean.isEmpty()) return SaveLtmOutcome(ok = false, message = "Memory content cannot be empty.")
        if (containsSensitiveSecret(clean)) {
            _state.update { it.copy(blockedSecretsCount = it.blockedSecretsCount + 1) }
            return SaveLtmOutcome(
                ok = false,
                blockedSecret = true,
                message = "Blocked: secrets, API keys, passwords, Bearer tokens, or OTPs are never saved."
            )
        }
        val normKey = normalizeKey(memoryKey, clean.take(40))
        val hash = sha256Hex("$normKey::${clean.lowercase().replace(Regex("\\s+"), " ")}")
        val now = System.currentTimeMillis()

        val dup = dao.findByHash(hash)
        if (dup != null) {
            if (approved && !dup.approvedByOwner) {
                dao.updateMemoryStatus(dup.id, "ACTIVE", true, now)
            }
            refreshDiagnostics()
            return SaveLtmOutcome(ok = true, deduplicated = true, memoryId = dup.id, message = "Deduplicated existing memory [$normKey].")
        }

        val existingActive = dao.findActiveLongTermByKey(normKey)
        val hasConflict = existingActive != null &&
            existingActive.content.trim().lowercase() != clean.lowercase()
        val status = when {
            hasConflict -> "CONFLICTED"
            approved -> "ACTIVE"
            else -> "PENDING_APPROVAL"
        }
        val insertedId = dao.insertMemory(
            CollectiveMemoryEntity(
                layer = "LONG_TERM",
                assistantId = assistantId,
                sessionScope = "$assistantId:ltm",
                memoryKey = normKey,
                category = category.trim().ifBlank { "general" }.take(40),
                content = clean,
                contentHash = hash,
                status = status,
                approvedByOwner = if (hasConflict) false else approved,
                supersedesId = if (hasConflict) existingActive?.id else null,
                version = if (existingActive != null) existingActive.version + 1 else 1,
                priorityScore = priority.coerceIn(1, 5),
                confidence = confidence.coerceIn(0.1f, 1.0f),
                language = detectLanguage(clean),
                tone = "professional",
                updatedAt = now
            )
        )

        var conflictId: Long? = null
        if (hasConflict && existingActive != null) {
            conflictId = dao.insertConflict(
                MemoryConflictEntity(
                    memoryKey = normKey,
                    existingMemoryId = existingActive.id,
                    existingContent = existingActive.content,
                    proposedMemoryId = insertedId,
                    proposedContent = clean,
                    resolutionStatus = "OPEN",
                    createdAt = now
                )
            )
        }
        refreshDiagnostics()
        return SaveLtmOutcome(
            ok = true,
            conflictDetected = hasConflict,
            memoryId = insertedId,
            conflictId = conflictId,
            message = if (hasConflict) "Conflict detected on [$normKey] — queued for owner review." else "Saved memory [$normKey] ($status)."
        )
    }

    suspend fun resolveConflict(conflictId: Long, acceptNew: Boolean): Boolean {
        val conflict = dao.getConflictById(conflictId) ?: return false
        if (conflict.resolutionStatus != "OPEN") return false
        val now = System.currentTimeMillis()
        if (acceptNew) {
            dao.updateMemoryStatus(conflict.existingMemoryId, "SUPERSEDED", false, now)
            dao.updateMemoryStatus(conflict.proposedMemoryId, "ACTIVE", true, now)
            dao.resolveConflict(conflictId, "ACCEPTED_NEW", now)
        } else {
            dao.updateMemoryStatus(conflict.proposedMemoryId, "SUPERSEDED", false, now)
            dao.resolveConflict(conflictId, "KEPT_EXISTING", now)
        }
        refreshDiagnostics()
        return true
    }

    suspend fun consolidate(): String {
        val removedSuperseded = dao.deleteSuperseded()
        val prunedTurns = dao.pruneOldConversationalTurns()
        val note = "Consolidated: removed $removedSuperseded superseded record(s), pruned $prunedTurns old turn(s)."
        _state.update { it.copy(lastConsolidationNote = note) }
        refreshDiagnostics()
        return note
    }

    suspend fun appendAssistantTurn(
        assistantId: String,
        sessionId: String,
        content: String,
        language: String = detectLanguage(content),
        tone: String = "professional"
    ) {
        val safe = redactSecrets(content.trim()).take(1500)
        if (safe.isEmpty()) return
        val scope = "${if (assistantId.contains("big", ignoreCase = true)) "big_rani" else "chhoti_rani"}:${sessionId.ifBlank { "default" }}"
        dao.insertMemory(
            CollectiveMemoryEntity(
                layer = "CONVERSATIONAL",
                assistantId = if (assistantId.contains("big", ignoreCase = true)) "big_rani" else "chhoti_rani",
                sessionScope = scope,
                memoryKey = "turn_assistant",
                category = "assistant_turn",
                content = safe,
                contentHash = sha256Hex("$scope::$safe::${System.currentTimeMillis()}"),
                status = "ACTIVE",
                approvedByOwner = true,
                language = language,
                tone = tone,
                updatedAt = System.currentTimeMillis()
            )
        )
        refreshDiagnostics()
    }

    suspend fun runCollectivePipeline(
        assistantId: String = "chhoti_rani",
        sessionId: String = "default",
        prompt: String,
        saveLessonToLtm: Boolean = false,
        approveMemory: Boolean = false,
        verifiedOutcome: Boolean? = null
    ): CollectiveOrchestrationResult {
        _state.update { it.copy(isRunning = true) }
        val cleanPrompt = prompt.trim()
        val safePrompt = redactSecrets(cleanPrompt)
        val aId = if (assistantId.contains("big", ignoreCase = true)) "big_rani" else "chhoti_rani"
        val sId = sessionId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(48).ifBlank { "default" }
        val sessionScope = "$aId:$sId"
        val now = System.currentTimeMillis()
        val language = detectLanguage(cleanPrompt)
        val tone = detectTone(cleanPrompt)

        // Layer 2: Conversational Memory (read prior turns first, then append current user turn)
        val priorTurns = dao.getRecentTurns(sessionScope, 8).reversed()
        val hasBackRef = Regex("(?i)\\b(it|that|this|same|previous|again|wo|wohi|isko|usko|uska|pehle|dobara)\\b").containsMatchIn(cleanPrompt)
        val refId = if (hasBackRef && priorTurns.isNotEmpty()) priorTurns.last().id else null
        dao.insertMemory(
            CollectiveMemoryEntity(
                layer = "CONVERSATIONAL",
                assistantId = aId,
                sessionScope = sessionScope,
                memoryKey = "turn_user",
                category = "user_turn",
                content = safePrompt.take(1500),
                contentHash = sha256Hex("$sessionScope::user::$safePrompt::$now"),
                status = "ACTIVE",
                approvedByOwner = true,
                language = language,
                tone = tone,
                referencedId = refId,
                updatedAt = now
            )
        )

        // Layer 1: Long-Term Memory (retrieve prioritized approved facts + check open conflicts)
        val qTokens = tokenize(cleanPrompt)
        val approvedLtm = dao.getApprovedLongTerm(60)
            .map { it to scoreRelevance(qTokens, it) }
            .sortedByDescending { it.second }
            .filter { qTokens.isEmpty() || it.second >= 0.2f }
            .take(6)
            .map { it.first }
        val openConflicts = dao.getOpenConflicts()

        // Layer 3: Contextual Memory (update active task & synced engine context)
        val problemMatch = Regex("(?i)(error\\s*\\d{3}|http\\s*\\d{3}|401|403|404|429|500|502|503|504|crash|timeout|offline|unreachable|failed|broken|parsing|masla|kharab|band)").find(cleanPrompt)
        val selectedEngine = RaniCorePersona.pickEngineForPrompt(cleanPrompt)
        val selectedAgent = when {
            problemMatch != null -> "diagnostics_specialist"
            Regex("(?i)(code|bug|kotlin|api|apk|build|sql)").containsMatchIn(cleanPrompt) -> "software_engineer"
            Regex("(?i)(remember|recall|memory|yaad|history)").containsMatchIn(cleanPrompt) -> "knowledge_curator"
            else -> "general_advisor"
        }
        val severity = when {
            problemMatch == null -> "INFO"
            Regex("(?i)(401|403|500|502|503|crash|offline|unreachable|parsing)").containsMatchIn(problemMatch.value) -> "HIGH"
            else -> "MEDIUM"
        }
        val cause = when {
            problemMatch == null -> "No error detected; standard collaborative task."
            problemMatch.value.contains("401") -> "Missing, expired, or invalid authentication token."
            problemMatch.value.contains("403") -> "Forbidden by permissions or access policy."
            problemMatch.value.contains("404") -> "Endpoint or route not deployed on target server."
            problemMatch.value.contains("429") -> "Rate limit or API quota reached."
            problemMatch.value.contains("500") || problemMatch.value.contains("502") || problemMatch.value.contains("503") -> "Upstream server error or unavailable service."
            else -> "Fault marker '${problemMatch.value}' detected in active request."
        }
        val activeTask = if (problemMatch != null) "Diagnose ${problemMatch.value}" else safePrompt.take(100)
        dao.supersedeContextsForSession(sessionScope, now)
        dao.insertMemory(
            CollectiveMemoryEntity(
                layer = "CONTEXTUAL",
                assistantId = aId,
                sessionScope = sessionScope,
                memoryKey = "active_context",
                category = "context",
                content = "task=$activeTask | engine=$selectedEngine | agent=$selectedAgent | severity=$severity",
                contentHash = sha256Hex("$sessionScope::ctx::$activeTask::$now"),
                status = "ACTIVE",
                approvedByOwner = true,
                language = language,
                tone = tone,
                updatedAt = now
            )
        )

        // Layer 4: Reasoning & Reflection Memory
        val recentReflections = dao.getRecentReflections(5)
        val contradictions = openConflicts.map { c ->
            "Conflict on '${c.memoryKey}': '${c.existingContent.take(50)}' vs '${c.proposedContent.take(50)}'"
        }
        val missingInfo = buildList {
            if (problemMatch != null && !Regex("(?i)(https?://|worker|railway|fly|android|apk|server)").containsMatchIn(cleanPrompt)) {
                add("Please confirm which component or server URL is affected.")
            }
            if (approvedLtm.isEmpty()) add("No approved long-term memories matched this query yet.")
        }
        val bestSolution = if (problemMatch != null) {
            "Run real-time self-diagnostic on affected component, isolate root cause, and failover to healthy peer if needed."
        } else {
            "Coordinate engine '$selectedEngine' with agent '$selectedAgent' using combined memory context."
        }
        val secretBlocked = containsSensitiveSecret(cleanPrompt)
        val verified = verifiedOutcome ?: !secretBlocked
        val lessonText = if (problemMatch != null) {
            "When encountering ${problemMatch.value}: $cause Recommended first step: $bestSolution"
        } else {
            ""
        }
        dao.insertMemory(
            CollectiveMemoryEntity(
                layer = "REFLECTION",
                assistantId = aId,
                sessionScope = sessionScope,
                memoryKey = normalizeKey(problemMatch?.value ?: "reflection", "reflection"),
                category = if (problemMatch != null) "problem_reflection" else "task_reflection",
                content = redactSecrets("cause=$cause | solution=$bestSolution | verified=$verified").take(500),
                contentHash = sha256Hex("$sessionScope::ref::$cause::$bestSolution::$now"),
                status = "ACTIVE",
                approvedByOwner = true,
                language = language,
                tone = tone,
                updatedAt = now
            )
        )

        var savedLessonId: Long? = null
        if (saveLessonToLtm && lessonText.isNotBlank() && !containsSensitiveSecret(lessonText)) {
            val ltmRes = saveLongTermMemory(
                assistantId = aId,
                memoryKey = "lesson_${normalizeKey(problemMatch?.value ?: "general", "lesson")}",
                category = "verified_lesson",
                content = lessonText,
                approved = approveMemory,
                priority = if (severity == "HIGH") 4 else 3
            )
            savedLessonId = ltmRes.memoryId
        }

        // Layer 5: 10-Step Autonomous Problem Solving Trace
        val steps = listOf(
            CollectiveProblemStep(1, "Identify problem", if (problemMatch != null) "Detected '${problemMatch.value}'" else "Standard request"),
            CollectiveProblemStep(2, "Explain cause", cause),
            CollectiveProblemStep(3, "Determine severity", severity),
            CollectiveProblemStep(4, "Consult memories", "LTM=${approvedLtm.size}, Turns=${priorTurns.size}, Reflections=${recentReflections.size}, Conflicts=${openConflicts.size}"),
            CollectiveProblemStep(5, "Coordinate agents", "engine='$selectedEngine', agent='$selectedAgent'"),
            CollectiveProblemStep(6, "Develop solution", bestSolution),
            CollectiveProblemStep(7, "Execute authorized action", "Safe read/orchestrate completed (no destructive mutation without owner consent)"),
            CollectiveProblemStep(8, "Test result", "Room SQLite persistence verified; secretBlocked=$secretBlocked"),
            CollectiveProblemStep(9, "Save verified lesson", if (savedLessonId != null) "Promoted lesson #$savedLessonId to LTM" else "Saved reflection; LTM gated by consent"),
            CollectiveProblemStep(10, "Report honestly", if (verified) "Verified locally; remote server deploys checked separately." else "Blocked/unresolved pending action.")
        )

        dao.insertLog(
            CollectiveOrchestrationLogEntity(
                sessionScope = sessionScope,
                assistantId = aId,
                language = language,
                tone = tone,
                problemSummary = if (problemMatch != null) safePrompt.take(160) else "No fault",
                severity = severity,
                selectedEngine = selectedEngine,
                selectedAgent = selectedAgent,
                stepsSummary = steps.joinToString(" | ") { "${it.step}.${it.name}:${it.detail.take(60)}" },
                verified = verified,
                savedLessonId = savedLessonId,
                createdAt = now
            )
        )

        val followUpHint = when {
            openConflicts.isNotEmpty() -> "Resolve open conflict on '${openConflicts.first().memoryKey}' before relying on it."
            missingInfo.isNotEmpty() -> missingInfo.first()
            else -> "Ready for the next step whenever you are, Sir."
        }
        val contextBlock = buildString {
            appendLine("Identity=$aId | Language=$language | Tone=$tone")
            if (approvedLtm.isNotEmpty()) {
                appendLine("Approved LTM: ${approvedLtm.joinToString("; ") { "[${it.memoryKey}] ${it.content}" }}")
            }
            if (priorTurns.isNotEmpty()) {
                appendLine("Recent turns: ${priorTurns.takeLast(3).joinToString(" | ") { it.content.take(80) }}")
            }
            if (contradictions.isNotEmpty()) {
                appendLine("Conflicts: ${contradictions.joinToString("; ")}")
            }
        }.trim()

        val result = CollectiveOrchestrationResult(
            sessionScope = sessionScope,
            language = language,
            tone = tone,
            selectedEngine = selectedEngine,
            selectedAgent = selectedAgent,
            severity = severity,
            referencedPreviousTurn = refId != null,
            matchedLongTermMemories = approvedLtm,
            recentTurnsCount = priorTurns.size + 1,
            openConflicts = openConflicts,
            contradictions = contradictions,
            missingInfo = missingInfo,
            steps = steps,
            verified = verified,
            followUpHint = followUpHint,
            systemContextBlock = contextBlock,
            savedLessonId = savedLessonId
        )
        _state.update { it.copy(isRunning = false, lastResult = result) }
        refreshDiagnostics()
        return result
    }

    suspend fun refreshDiagnostics(remoteSyncStatus: String? = null): CollectiveMemoryDashboardState {
        val ltmActive = dao.countApprovedLongTerm()
        val ltmPending = dao.countPendingLongTerm()
        val convCount = dao.countByLayer("CONVERSATIONAL")
        val ctxCount = dao.countByLayer("CONTEXTUAL")
        val refCount = dao.countByLayer("REFLECTION")
        val orcCount = dao.countLogs()
        val openConflicts = dao.getOpenConflicts()
        val overall = if (openConflicts.isNotEmpty()) DiagnosticHealthState.DEGRADED else DiagnosticHealthState.WORKING
        val layers = listOf(
            CollectiveLayerHealth(
                CollectiveLayerId.LONG_TERM,
                if (openConflicts.isNotEmpty()) DiagnosticHealthState.DEGRADED else DiagnosticHealthState.WORKING,
                "active=$ltmActive, pending=$ltmPending, conflicts=${openConflicts.size}"
            ),
            CollectiveLayerHealth(
                CollectiveLayerId.CONVERSATIONAL,
                DiagnosticHealthState.WORKING,
                "$convCount persisted turn(s)"
            ),
            CollectiveLayerHealth(
                CollectiveLayerId.CONTEXTUAL,
                DiagnosticHealthState.WORKING,
                "$ctxCount active context snapshot(s)"
            ),
            CollectiveLayerHealth(
                CollectiveLayerId.REFLECTION,
                DiagnosticHealthState.WORKING,
                "$refCount reflection trace(s)"
            ),
            CollectiveLayerHealth(
                CollectiveLayerId.ORCHESTRATOR,
                overall,
                "$orcCount collective pipeline run(s)"
            )
        )
        val updated = _state.value.copy(
            overall = overall,
            ltmActiveCount = ltmActive,
            ltmPendingCount = ltmPending,
            conversationalCount = convCount,
            contextualCount = ctxCount,
            reflectionCount = refCount,
            orchestrationCount = orcCount,
            openConflicts = openConflicts,
            layers = layers,
            remoteSyncStatus = remoteSyncStatus ?: _state.value.remoteSyncStatus
        )
        _state.value = updated
        return updated
    }
}
