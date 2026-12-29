package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class DetectedUserLanguage(val label: String) {
    URDU("Urdu"),
    HINDI("Hindi"),
    ROMAN_URDU("Roman Urdu"),
    ENGLISH("English")
}

data class LearnedPreferenceEntry(
    val id: String,
    val category: String,
    val content: String,
    val approvedByOwner: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ReasoningPlan(
    val detectedLanguage: DetectedUserLanguage,
    val objectiveSummary: String,
    val routingDomain: TaskRoutingDomain,
    val recommendedEngine: String,
    val steps: List<String>,
    val recalledMemories: List<LearnedPreferenceEntry>
)

data class MasterMindLearningState(
    val learningEnabled: Boolean = false, // Strictly permission-based (off until owner allows or approves items)
    val entries: List<LearnedPreferenceEntry> = emptyList(),
    val blockedSensitiveAttempts: Int = 0,
    val lastPlan: ReasoningPlan? = null
)

/**
 * Permission-based Learning, Context Recall & Multi-Step Reasoning Planner.
 * Never stores secrets, passwords, API keys, OTPs, or Bearer tokens.
 * Owner can review, approve, reject, or delete every single stored item.
 */
class MasterMindLearningEngine(
    initialLearningEnabled: Boolean = false,
    initialEntries: List<LearnedPreferenceEntry> = emptyList(),
    private val onPersistState: (Boolean, List<LearnedPreferenceEntry>) -> Unit = { _, _ -> }
) {
    private val _state = MutableStateFlow(
        MasterMindLearningState(
            learningEnabled = initialLearningEnabled,
            entries = initialEntries.filterNot { isSensitiveText(it.content) }.take(50)
        )
    )
    val state: StateFlow<MasterMindLearningState> = _state.asStateFlow()

    fun setLearningPermission(enabled: Boolean) {
        _state.update { it.copy(learningEnabled = enabled) }
        onPersistState(_state.value.learningEnabled, _state.value.entries)
    }

    fun detectLanguage(rawText: String): DetectedUserLanguage {
        val text = rawText.trim()
        if (text.any { it in '\u0900'..'\u097F' }) return DetectedUserLanguage.HINDI
        if (text.any { it in '\u0600'..'\u06FF' }) return DetectedUserLanguage.URDU
        val lower = text.lowercase()
        val romanUrduMarkers = listOf(
            "karo", "kardo", "banao", "batao", "mera", "meri", "aap", "nahi", "haan",
            "chalao", "check karo", "thik", "theek", "server ka", "mujhe", "kaam", "bhej"
        )
        if (romanUrduMarkers.any { it in lower }) return DetectedUserLanguage.ROMAN_URDU
        return DetectedUserLanguage.ENGLISH
    }

    fun isSensitiveText(rawText: String): Boolean {
        val s = rawText.trim()
        if (s.isEmpty()) return false
        val patterns = listOf(
            Regex("(?i)(api[_-]?key|password|passwd|secret|bearer\\s+\\S+|otp\\s*[:=]?\\s*\\d{4,6})"),
            Regex("AIza[0-9A-Za-z_-]{20,}"),
            Regex("sk-[0-9A-Za-z]{20,}"),
            Regex("\\b\\d{13,19}\\b") // card/long numeric IDs
        )
        return patterns.any { it.containsMatchIn(s) }
    }

    fun proposeOrSavePreference(
        category: String,
        content: String,
        explicitOwnerApproval: Boolean
    ): Pair<Boolean, String> {
        val clean = content.trim().take(300)
        if (clean.isEmpty()) return false to "Memory text cannot be empty."
        if (isSensitiveText(clean)) {
            _state.update { it.copy(blockedSensitiveAttempts = it.blockedSensitiveAttempts + 1) }
            return false to "Blocked: sensitive credentials, keys, passwords, or OTPs are never saved in learning memory."
        }
        val approved = explicitOwnerApproval || _state.value.learningEnabled
        val item = LearnedPreferenceEntry(
            id = "mem_${UUID.randomUUID().toString().take(8)}",
            category = category.trim().ifBlank { "preference" }.take(40),
            content = clean,
            approvedByOwner = approved
        )
        _state.update { cur -> cur.copy(entries = (listOf(item) + cur.entries).take(50)) }
        onPersistState(_state.value.learningEnabled, _state.value.entries)
        return true to if (approved) "Saved approved learning preference." else "Queued for owner review before using."
    }

    fun approveEntry(id: String) {
        _state.update { cur ->
            cur.copy(entries = cur.entries.map { if (it.id == id) it.copy(approvedByOwner = true) else it })
        }
        onPersistState(_state.value.learningEnabled, _state.value.entries)
    }

    fun deleteEntry(id: String) {
        _state.update { cur ->
            cur.copy(entries = cur.entries.filterNot { it.id == id })
        }
        onPersistState(_state.value.learningEnabled, _state.value.entries)
    }

    fun clearAllLearned() {
        _state.update { it.copy(entries = emptyList()) }
        onPersistState(_state.value.learningEnabled, _state.value.entries)
    }

    fun recallApprovedRelevant(query: String, limit: Int = 3): List<LearnedPreferenceEntry> {
        val tokens = query.lowercase().split(Regex("[^a-z0-9\\u0600-\\u06FF\\u0900-\\u097F]+")).filter { it.length >= 3 }.toSet()
        return _state.value.entries
            .filter { it.approvedByOwner }
            .filter { entry ->
                tokens.isEmpty() || tokens.any { t -> entry.content.lowercase().contains(t) || entry.category.lowercase().contains(t) }
            }
            .take(limit)
    }

    fun buildReasoningPlan(prompt: String): ReasoningPlan {
        val lang = detectLanguage(prompt)
        val q = prompt.lowercase()
        val domain = when {
            listOf("research", "analyze", "debug server", "backend", "architecture", "deep", "audit").any { it in q } ->
                TaskRoutingDomain.DEEP_RESEARCH_AND_BACKEND
            listOf("emergency", "backup", "failover").any { it in q } ->
                TaskRoutingDomain.EMERGENCY_BACKUP
            else -> TaskRoutingDomain.MOBILE_ASSISTANT
        }
        val engine = com.example.ai.RaniCorePersona.pickEngineForPrompt(prompt)
        val recalled = recallApprovedRelevant(prompt)
        val plan = ReasoningPlan(
            detectedLanguage = lang,
            objectiveSummary = prompt.trim().take(180),
            routingDomain = domain,
            recommendedEngine = engine,
            steps = listOf(
                "1. Understand request in ${lang.label} and recall ${recalled.size} approved preferences",
                "2. Select matching engine '$engine' (${domain.name})",
                "3. Verify Android permissions & healthy compatible server across 3-Server Architecture",
                "4. Execute task safely with taskId idempotency (confirm first for big actions)",
                "5. Verify real outcome and explain clearly in ${lang.label}"
            ),
            recalledMemories = recalled
        )
        _state.update { it.copy(lastPlan = plan) }
        return plan
    }
}
