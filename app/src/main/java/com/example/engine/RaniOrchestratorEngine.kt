package com.example.engine

import com.example.data.NoteChecklistEntity
import com.example.data.PersonalMemoryEntity
import com.example.data.VoiceMessageEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Engine 1 Completion: Memory & Context Orchestrator.
 * - Combines Personal Memories, Notes/Checklists, and recent conversation turns
 *   so every AI call and automation task retains long-term + session context.
 * - Delegates concrete actions across Rani's specialized engines and records
 *   an auditable delegation feed.
 */
class RaniOrchestratorEngine {

    private val _delegationHistory = MutableStateFlow<List<DelegationRecord>>(emptyList())
    val delegationHistory: StateFlow<List<DelegationRecord>> = _delegationHistory.asStateFlow()

    private val _lastContextStats = MutableStateFlow(ContextUsageStats())
    val lastContextStats: StateFlow<ContextUsageStats> = _lastContextStats.asStateFlow()

    data class ContextUsageStats(
        val memoriesLoaded: Int = 0,
        val conversationTurnsLoaded: Int = 0,
        val activeChecklistCount: Int = 0,
        val lastUpdatedMs: Long = 0L
    )

    fun buildContextPacket(
        memories: List<PersonalMemoryEntity>,
        recentMessages: List<VoiceMessageEntity>,
        notesChecklists: List<NoteChecklistEntity>,
        maxMemories: Int = 8,
        maxMessages: Int = 10
    ): String {
        val usedMemories = memories.take(maxMemories)
        val usedMessages = recentMessages.take(maxMessages).reversed()
        val pendingNotes = notesChecklists.filter { !it.isCompleted }.take(5)

        _lastContextStats.value = ContextUsageStats(
            memoriesLoaded = usedMemories.size,
            conversationTurnsLoaded = usedMessages.size,
            activeChecklistCount = pendingNotes.size,
            lastUpdatedMs = System.currentTimeMillis()
        )

        return buildString {
            if (usedMemories.isNotEmpty()) {
                appendLine("SAVED USER MEMORIES (always remember and personalize replies):")
                usedMemories.forEach { mem ->
                    appendLine("- [${mem.category}] ${mem.title}: ${mem.content}")
                }
            }
            if (pendingNotes.isNotEmpty()) {
                appendLine("ACTIVE USER NOTES / CHECKLISTS:")
                pendingNotes.forEach { note ->
                    val kind = if (note.isChecklist) "Checklist" else "Note"
                    appendLine("- ($kind) ${note.title}: ${note.body}".trim())
                }
            }
            if (usedMessages.isNotEmpty()) {
                appendLine("RECENT CONVERSATION HISTORY:")
                usedMessages.forEach { msg ->
                    val speaker = if (msg.isUser) "User" else "Rani"
                    val badge = msg.actionBadge?.let { " [$it]" }.orEmpty()
                    appendLine("- $speaker$badge: ${msg.text.take(260)}")
                }
            }
        }.trim()
    }

    fun recordDelegation(
        targetEngine: RaniEngineId,
        instruction: String,
        outcomeSummary: String,
        succeeded: Boolean,
        memoriesCount: Int = _lastContextStats.value.memoriesLoaded,
        conversationTurns: Int = _lastContextStats.value.conversationTurnsLoaded
    ): DelegationRecord {
        val entry = DelegationRecord(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            targetEngine = targetEngine,
            instruction = instruction.trim(),
            usedMemoriesCount = memoriesCount,
            usedConversationTurns = conversationTurns,
            outcomeSummary = outcomeSummary.trim(),
            succeeded = succeeded
        )
        _delegationHistory.value = (listOf(entry) + _delegationHistory.value).take(40)
        return entry
    }
}
