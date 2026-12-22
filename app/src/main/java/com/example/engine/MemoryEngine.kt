package com.example.engine

import com.example.ai.RaniGeminiRepository
import com.example.data.PersonalMemoryEntity
import com.example.data.RaniLanguage
import com.example.data.RaniRepository
import com.example.data.VoiceMessageEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Engine 5: Memory Engine
 * - Manages durable Personal Memories + searchable conversation recall
 * - Categorizes & indexes stored facts (Personal, Work, Preference, Auto-Learned)
 * - Auto-extracts important long-term memories from recent voice/chat conversations
 */
class MemoryEngine(
    private val repository: RaniRepository,
    private val gemini: RaniGeminiRepository,
    private val orchestrator: RaniOrchestratorEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(MemoryEngineState())
    val state: StateFlow<MemoryEngineState> = _state.asStateFlow()

    private var cachedMemories: List<PersonalMemoryEntity> = emptyList()
    private var cachedMessages: List<VoiceMessageEntity> = emptyList()

    fun syncSnapshot(
        memories: List<PersonalMemoryEntity>,
        messages: List<VoiceMessageEntity>
    ) {
        cachedMemories = memories
        cachedMessages = messages
        val query = _state.value.searchQuery
        val breakdown = memories.groupingBy { it.category.ifBlank { "Personal" } }.eachCount()
        val (matchedMem, matchedMsg) = filterByQuery(query, memories, messages)
        _state.value = _state.value.copy(
            totalMemories = memories.size,
            totalConversations = messages.size,
            categoryCounts = breakdown,
            matchedMemories = matchedMem,
            matchedMessages = matchedMsg
        )
    }

    fun updateSearchQuery(query: String) {
        val (matchedMem, matchedMsg) = filterByQuery(query, cachedMemories, cachedMessages)
        _state.value = _state.value.copy(
            searchQuery = query,
            matchedMemories = matchedMem,
            matchedMessages = matchedMsg
        )
    }

    fun saveMemory(title: String, content: String, category: String = "Personal") {
        val cleanContent = content.trim()
        val cleanTitle = title.trim().ifBlank { cleanContent.take(28) }
        if (cleanContent.isBlank() && cleanTitle.isBlank()) return
        scope.launch {
            repository.savePersonalMemory(
                title = cleanTitle,
                content = cleanContent.ifBlank { cleanTitle },
                category = category
            )
            orchestrator.recordDelegation(
                targetEngine = RaniEngineId.MEMORY_ENGINE,
                instruction = "Save memory: $cleanTitle",
                outcomeSummary = "Stored in category [$category]",
                succeeded = true
            )
        }
    }

    fun deleteMemory(id: Long) {
        scope.launch {
            repository.deleteMemory(id)
        }
    }

    fun extractFromRecentConversation(
        language: RaniLanguage,
        onBanner: (String) -> Unit
    ) {
        val snapshotMsgs = cachedMessages.take(14).reversed()
        if (snapshotMsgs.isEmpty()) {
            _state.value = _state.value.copy(
                lastExtractionStatus = "No conversation turns available yet to extract memories from."
            )
            return
        }
        scope.launch {
            _state.value = _state.value.copy(isExtracting = true, lastExtractionStatus = "Scanning conversations…")
            try {
                val convText = snapshotMsgs.joinToString("\n") { m ->
                    val speaker = if (m.isUser) "User" else "Rani"
                    "$speaker: ${m.text.take(240)}"
                }
                val existingText = cachedMemories.take(20).joinToString("\n") {
                    "- ${it.title}: ${it.content}"
                }
                val extracted = gemini.extractMemoriesFromConversation(
                    recentConversationText = convText,
                    existingMemoriesText = existingText,
                    language = language
                )
                var savedCount = 0
                extracted.forEach { (title, content, cat) ->
                    val duplicate = cachedMemories.any {
                        it.title.equals(title, ignoreCase = true) ||
                            it.content.equals(content, ignoreCase = true)
                    }
                    if (!duplicate) {
                        repository.savePersonalMemory(title, content, cat)
                        savedCount++
                    }
                }
                val summary = if (savedCount > 0) {
                    "Learned and saved $savedCount new memory item(s) from conversation."
                } else {
                    "Conversation scanned — all important facts are already remembered."
                }
                _state.value = _state.value.copy(
                    isExtracting = false,
                    lastExtractionStatus = summary
                )
                orchestrator.recordDelegation(
                    targetEngine = RaniEngineId.MEMORY_ENGINE,
                    instruction = "Auto-extract memories from ${snapshotMsgs.size} messages",
                    outcomeSummary = summary,
                    succeeded = true
                )
                onBanner(summary)
            } catch (e: CancellationException) {
                _state.value = _state.value.copy(isExtracting = false)
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Memory extraction failed"
                _state.value = _state.value.copy(
                    isExtracting = false,
                    lastExtractionStatus = err
                )
            }
        }
    }

    private fun filterByQuery(
        rawQuery: String,
        memories: List<PersonalMemoryEntity>,
        messages: List<VoiceMessageEntity>
    ): Pair<List<PersonalMemoryEntity>, List<VoiceMessageEntity>> {
        val q = rawQuery.trim()
        if (q.isBlank()) {
            return memories to messages.take(8)
        }
        val memMatches = memories.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.content.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true)
        }
        val msgMatches = messages.filter {
            it.text.contains(q, ignoreCase = true)
        }.take(10)
        return memMatches to msgMatches
    }

    fun release() {
        scope.cancel()
    }
}
