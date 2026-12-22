package com.example.engine

import com.example.ai.RaniGeminiRepository
import com.example.ai.RaniGeminiRepository.BilingualTransformMode
import com.example.data.VoiceMessageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

enum class TranscriptLanguageProfile(val badgeLabel: String) {
    URDU("اردو"),
    ENGLISH("EN"),
    URDU_ENGLISH_MIX("اردو + EN"),
    ROMAN_URDU_ENGLISH_MIX("Roman UR + EN"),
    HINDI("हिन्दी");
}

data class BilingualTranscriptTurn(
    val id: Long,
    val speakerLabel: String,
    val isUser: Boolean,
    val text: String,
    val profile: TranscriptLanguageProfile,
    val timestampMs: Long
)

data class BilingualTranscriptionState(
    val liveUserText: String = "",
    val liveUserProfile: TranscriptLanguageProfile = TranscriptLanguageProfile.ENGLISH,
    val liveAssistantText: String = "",
    val liveAssistantProfile: TranscriptLanguageProfile = TranscriptLanguageProfile.ENGLISH,
    val recentTurns: List<BilingualTranscriptTurn> = emptyList(),
    val selectedMode: BilingualTransformMode = BilingualTransformMode.CLEAN_CODE_SWITCH,
    val convertedOutput: String = "",
    val isConverting: Boolean = false,
    val lastError: String? = null
)

/**
 * Bilingual Urdu & English Transcription Engine:
 * - Real-time detection of Urdu script, English, Hindi, Roman Urdu, and Urdu-English Code-Switching
 * - Tracks live streaming captions + recent conversation turns with script badges
 * - AI-powered cleanup and script conversion (Code-Switch UR+EN / اردو / English / Roman Urdu)
 */
class BilingualTranscriptionEngine(
    private val gemini: RaniGeminiRepository,
    private val orchestrator: RaniOrchestratorEngine,
    private val onBanner: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(BilingualTranscriptionState())
    val state: StateFlow<BilingualTranscriptionState> = _state.asStateFlow()

    fun updateLiveAndHistory(
        liveUserText: String,
        liveAssistantText: String,
        recentMessages: List<VoiceMessageEntity>
    ) {
        val trimmedUser = liveUserText.trim()
        val trimmedAssistant = liveAssistantText.trim()
        val turns = recentMessages.take(20).map { msg ->
            BilingualTranscriptTurn(
                id = msg.id,
                speakerLabel = if (msg.isUser) "You" else "Rani AI",
                isUser = msg.isUser,
                text = msg.text,
                profile = classifyText(msg.text),
                timestampMs = msg.timestamp
            )
        }
        _state.value = _state.value.copy(
            liveUserText = trimmedUser,
            liveUserProfile = classifyText(trimmedUser),
            liveAssistantText = trimmedAssistant,
            liveAssistantProfile = classifyText(trimmedAssistant),
            recentTurns = turns
        )
    }

    fun buildCombinedSourceText(): String {
        val st = _state.value
        return buildString {
            if (st.liveUserText.isNotBlank()) {
                appendLine("Live User: ${st.liveUserText}")
            }
            if (st.liveAssistantText.isNotBlank()) {
                appendLine("Live Rani AI: ${st.liveAssistantText}")
            }
            st.recentTurns.take(8).reversed().forEach { turn ->
                appendLine("${turn.speakerLabel}: ${turn.text}")
            }
        }.trim()
    }

    fun convertTranscript(
        mode: BilingualTransformMode,
        customSourceText: String? = null
    ) {
        val source = customSourceText?.trim()?.takeIf { it.isNotBlank() }
            ?: buildCombinedSourceText()
        if (source.isBlank()) {
            onBanner("No transcript available yet to convert.")
            return
        }
        _state.value = _state.value.copy(
            selectedMode = mode,
            isConverting = true,
            lastError = null
        )
        scope.launch {
            try {
                val output = gemini.formatBilingualTranscript(source, mode)
                _state.value = _state.value.copy(
                    convertedOutput = output,
                    isConverting = false,
                    lastError = null
                )
                orchestrator.recordDelegation(
                    targetEngine = RaniEngineId.VOICE_INTELLIGENCE,
                    instruction = "Bilingual Transcription (${mode.label})",
                    outcomeSummary = output.take(120),
                    succeeded = true
                )
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Bilingual conversion failed"
                _state.value = _state.value.copy(
                    isConverting = false,
                    lastError = msg
                )
                onBanner(msg)
            }
        }
    }

    fun clearConvertedOutput() {
        _state.value = _state.value.copy(convertedOutput = "", lastError = null)
    }

    fun release() {
        scope.cancel()
    }

    companion object {
        private val ROMAN_URDU_TOKENS = setOf(
            "kya", "hai", "hain", "hoon", "ho", "aur", "mein", "main", "mera", "meri", "mere",
            "aap", "tum", "hum", "kaise", "kaisa", "kaisi", "karo", "karna", "karke", "batao",
            "bataiye", "acha", "theek", "shukriya", "yaad", "rakhna", "chalo", "safar", "kharch",
            "mausam", "waqt", "abhi", "kal", "aaj", "nahi", "nahin", "haan", "ji", "bhai",
            "dost", "kaam", "ghar", "gaari", "petrol", "paise", "khud", "samjhao", "likho",
            "suno", "dekho", "kahan", "kab", "kyun", "kitna", "kitni", "zara", "jaldi"
        )

        fun classifyText(text: String): TranscriptLanguageProfile {
            if (text.isBlank()) return TranscriptLanguageProfile.ENGLISH

            var urduChars = 0
            var devanagariChars = 0
            var latinChars = 0

            for (ch in text) {
                val code = ch.code
                when {
                    code in 0x0600..0x06FF || code in 0x0750..0x077F || code in 0xFB50..0xFDFF || code in 0xFE70..0xFEFF -> {
                        urduChars++
                    }
                    code in 0x0900..0x097F -> {
                        devanagariChars++
                    }
                    ch in 'A'..'Z' || ch in 'a'..'z' -> {
                        latinChars++
                    }
                }
            }

            if (urduChars > 0 && latinChars >= 2) {
                return TranscriptLanguageProfile.URDU_ENGLISH_MIX
            }
            if (urduChars > 0) {
                return TranscriptLanguageProfile.URDU
            }
            if (devanagariChars > 0) {
                return TranscriptLanguageProfile.HINDI
            }

            val words = text.lowercase(Locale.ROOT)
                .split(Regex("[^a-z]+"))
                .filter { it.isNotBlank() }
            val romanHits = words.count { it in ROMAN_URDU_TOKENS }
            if (romanHits >= 1 && words.size > romanHits) {
                return TranscriptLanguageProfile.ROMAN_URDU_ENGLISH_MIX
            }
            if (romanHits >= 1) {
                return TranscriptLanguageProfile.ROMAN_URDU_ENGLISH_MIX
            }
            return TranscriptLanguageProfile.ENGLISH
        }
    }
}
