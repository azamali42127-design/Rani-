package com.example.engine

import com.example.service.VadWakeDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Engine 4: Wake Word Engine ("Rani" / "رانی" / "Hey Rani" / custom phrases)
 * - Controls wake word listening & standby mode without blinking the single mic stream
 * - Supports adjustable VAD sensitivity threshold & user-customizable wake phrases
 * - Tracks trigger count, last matched phrase, and allows instant phrase testing
 */
class WakeWordEngine(
    private val onSyncStreamWakeConfig: (
        enabled: Boolean,
        sensitivityThreshold: Float,
        customPhrases: List<String>
    ) -> Unit,
    private val onSetStandby: (Boolean) -> Unit
) {
    private val _state = MutableStateFlow(WakeWordState())
    val state: StateFlow<WakeWordState> = _state.asStateFlow()

    fun syncFromStream(enabled: Boolean, standbyActive: Boolean, currentRms: Float) {
        val prev = _state.value
        if (prev.enabled != enabled || prev.standbyActive != standbyActive || prev.currentMicRms != currentRms) {
            _state.value = prev.copy(
                enabled = enabled,
                standbyActive = standbyActive,
                currentMicRms = currentRms
            )
        }
    }

    fun setSensitivity(threshold: Float) {
        val clamped = threshold.coerceIn(0.02f, 0.14f)
        val updated = _state.value.copy(sensitivityThreshold = clamped)
        _state.value = updated
        onSyncStreamWakeConfig(updated.enabled, updated.sensitivityThreshold, updated.customPhrases)
    }

    fun addCustomPhrase(phrase: String) {
        val clean = phrase.trim()
        if (clean.isBlank()) return
        val current = _state.value.customPhrases
        if (current.any { it.equals(clean, ignoreCase = true) }) return
        val updatedList = (current + clean).take(10)
        val updated = _state.value.copy(customPhrases = updatedList)
        _state.value = updated
        onSyncStreamWakeConfig(updated.enabled, updated.sensitivityThreshold, updatedList)
    }

    fun removeCustomPhrase(phrase: String) {
        val updatedList = _state.value.customPhrases.filterNot { it.equals(phrase, ignoreCase = true) }
        val updated = _state.value.copy(customPhrases = updatedList)
        _state.value = updated
        onSyncStreamWakeConfig(updated.enabled, updated.sensitivityThreshold, updatedList)
    }

    fun onWakeDetected(transcript: String) {
        val now = System.currentTimeMillis()
        val prev = _state.value
        _state.value = prev.copy(
            standbyActive = false,
            triggerCount = prev.triggerCount + 1,
            lastPhraseHeard = transcript.trim().take(80),
            lastTriggeredAtMs = now
        )
    }

    fun testWakePhrase(sampleTranscript: String): Boolean {
        val clean = sampleTranscript.trim()
        val matched = VadWakeDetector.containsWakeWord(clean, _state.value.customPhrases)
        val msg = if (matched) {
            "Matched wake phrase in \"$clean\" — Rani would wake immediately!"
        } else {
            "No wake phrase detected in \"$clean\". Try \"Rani\", \"رانی\", \"Hey Rani\", or add it as custom."
        }
        if (matched) {
            onSetStandby(false)
            _state.value = _state.value.copy(
                standbyActive = false,
                triggerCount = _state.value.triggerCount + 1,
                lastPhraseHeard = clean,
                lastTriggeredAtMs = System.currentTimeMillis(),
                lastTestResult = msg
            )
        } else {
            _state.value = _state.value.copy(lastTestResult = msg)
        }
        return matched
    }

    fun wakeNow() {
        onSetStandby(false)
        onWakeDetected("Manual wake")
    }

    fun enterStandby() {
        onSetStandby(true)
        _state.value = _state.value.copy(standbyActive = true)
    }
}
