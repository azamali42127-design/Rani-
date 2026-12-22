package com.example.engine

import com.example.ai.RaniGeminiRepository
import com.example.data.RaniLanguage
import com.example.data.VoiceMessageEntity
import com.example.service.RaniVoiceEngine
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
 * Engine 6: Voice Intelligence Engine
 * - Tunes live TTS voice speed & pitch for natural speech output
 * - Manages multilingual conversation intelligence (Urdu / Roman Urdu / English / Hindi)
 * - Analyzes recent conversation tone, active topics, and optimal follow-up response style
 */
class VoiceIntelligenceEngine(
    private val voiceEngine: RaniVoiceEngine,
    private val gemini: RaniGeminiRepository,
    private val orchestrator: RaniOrchestratorEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(VoiceIntelligenceState())
    val state: StateFlow<VoiceIntelligenceState> = _state.asStateFlow()

    fun syncLanguageSettings(
        language: RaniLanguage,
        autoSwitch: Boolean,
        liveTranslateEnabled: Boolean,
        liveTranslateTarget: String
    ) {
        _state.value = _state.value.copy(
            primaryLanguage = language,
            autoLanguageSwitch = autoSwitch,
            liveTranslateEnabled = liveTranslateEnabled,
            liveTranslateTarget = liveTranslateTarget
        )
    }

    fun updateSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.65f, 1.6f)
        val current = _state.value
        _state.value = current.copy(speechRate = clamped)
        voiceEngine.setVoiceTuning(clamped, current.pitch)
    }

    fun updatePitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.75f, 1.4f)
        val current = _state.value
        _state.value = current.copy(pitch = clamped)
        voiceEngine.setVoiceTuning(current.speechRate, clamped)
    }

    fun testVoiceSample(language: RaniLanguage) {
        val sample = when (language) {
            RaniLanguage.URDU -> "السلام علیکم! میں رانی اے آئی ہوں، آپ کی آواز اور گفتگو کا انجن مکمل طور پر تیار ہے۔"
            RaniLanguage.HINDI -> "नमस्ते! मैं रानी AI हूँ, आपका वॉइस और बातचीत इंजन पूरी तरह तैयार है।"
            RaniLanguage.ENGLISH -> "Hello! I am Rani AI. Your multilingual voice intelligence engine is tuned and ready."
        }
        voiceEngine.speak(sample, language)
    }

    fun analyzeConversation(
        recentMessages: List<VoiceMessageEntity>,
        language: RaniLanguage
    ) {
        val snippet = recentMessages.take(12).reversed().joinToString("\n") { m ->
            val who = if (m.isUser) "User" else "Rani"
            "$who: ${m.text.take(220)}"
        }
        if (snippet.isBlank()) {
            _state.value = _state.value.copy(
                errorNote = "Start a voice or text conversation first to analyze tone and topics."
            )
            return
        }
        scope.launch {
            _state.value = _state.value.copy(isAnalyzing = true, errorNote = null)
            try {
                val report = gemini.analyzeVoiceConversationIntelligence(
                    conversationText = snippet,
                    preferredLanguage = language
                )
                _state.value = _state.value.copy(
                    isAnalyzing = false,
                    lastReport = report,
                    errorNote = null
                )
                orchestrator.recordDelegation(
                    targetEngine = RaniEngineId.VOICE_INTELLIGENCE,
                    instruction = "Analyze voice & conversation tone (${recentMessages.size} msgs)",
                    outcomeSummary = "${report.detectedLanguagesSummary} • ${report.userMoodAndTone}",
                    succeeded = true
                )
            } catch (e: CancellationException) {
                _state.value = _state.value.copy(isAnalyzing = false)
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isAnalyzing = false,
                    errorNote = e.localizedMessage ?: "Voice intelligence analysis failed."
                )
            }
        }
    }

    fun release() {
        scope.cancel()
    }
}
