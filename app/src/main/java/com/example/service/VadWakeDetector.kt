package com.example.service

import java.util.Locale
import kotlin.math.sqrt

/**
 * Pure-Kotlin Voice Activity Detection (VAD) & Wake Word detector.
 * Keeps a single AudioRecord open while handling silence via VAD flags
 * instead of toggling hardware mic recording on and off.
 */
object VadWakeDetector {
    const val DEFAULT_SPEECH_RMS_THRESHOLD = 0.045f
    const val DEFAULT_HANGOVER_MS = 1100L

    private val WAKE_PHRASES = listOf(
        "hey rani",
        "hay rani",
        "hi rani",
        "hello rani",
        "ok rani",
        "okay rani",
        "aey rani",
        "ae rani",
        "aye rani",
        "oy rani",
        "सुनो रानी",
        "हे रानी",
        "अरे रानी",
        "اے رانی",
        "ہائے رانی",
        "سنو رانی",
        "ہیلو رانی",
        "رانی"
    )

    private val SLEEP_PHRASES = listOf(
        "rani sleep",
        "standby rani",
        "go to standby",
        "wait rani",
        "رانی سو جاؤ",
        "اسٹینڈ بائی",
        "स्टैंडबाय"
    )

    data class VadFrameResult(
        val rmsLevel: Float,
        val isSpeechActive: Boolean,
        val lastSpeechTimestampMs: Long
    )

    fun computeNormalizedRms(pcm16Le: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sumSq = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((pcm16Le[i + 1].toInt() shl 8) or (pcm16Le[i].toInt() and 0xFF))
                .toShort()
                .toDouble()
            sumSq += sample * sample
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSq / samples)
        return (rms / 6500.0).toFloat().coerceIn(0f, 1f)
    }

    fun evaluateVadFrame(
        rmsLevel: Float,
        nowMs: Long,
        previousSpeechTimestampMs: Long,
        threshold: Float = DEFAULT_SPEECH_RMS_THRESHOLD,
        hangoverMs: Long = DEFAULT_HANGOVER_MS
    ): VadFrameResult {
        val aboveThreshold = rmsLevel >= threshold
        val updatedLastSpeech = if (aboveThreshold) nowMs else previousSpeechTimestampMs
        val active = aboveThreshold || (updatedLastSpeech > 0L && (nowMs - updatedLastSpeech) <= hangoverMs)
        return VadFrameResult(
            rmsLevel = rmsLevel,
            isSpeechActive = active,
            lastSpeechTimestampMs = updatedLastSpeech
        )
    }

    fun containsWakeWord(
        transcript: String,
        customPhrases: Collection<String> = emptyList()
    ): Boolean {
        val norm = transcript.trim().lowercase(Locale.ROOT)
            .replace(Regex("[.,!?،۔\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isBlank()) return false
        val allPhrases = if (customPhrases.isEmpty()) {
            WAKE_PHRASES
        } else {
            WAKE_PHRASES + customPhrases.mapNotNull {
                val c = it.trim().lowercase(Locale.ROOT)
                c.takeIf { s -> s.isNotBlank() }
            }
        }
        return allPhrases.any { phrase ->
            norm == phrase || norm.contains(phrase)
        }
    }

    fun containsStandbyCommand(transcript: String): Boolean {
        val norm = transcript.trim().lowercase(Locale.ROOT)
        if (norm.isBlank()) return false
        return SLEEP_PHRASES.any { norm.contains(it) }
    }

    fun computeBargeInThreshold(baseThreshold: Float): Float =
        maxOf(baseThreshold * 1.35f, 0.065f).coerceIn(0.05f, 0.22f)

    fun shouldTriggerBargeIn(
        rmsLevel: Float,
        isAssistantSpeaking: Boolean,
        consecutiveFramesAbove: Int,
        baseThreshold: Float = DEFAULT_SPEECH_RMS_THRESHOLD
    ): Boolean {
        if (!isAssistantSpeaking) return false
        val threshold = computeBargeInThreshold(baseThreshold)
        return rmsLevel >= threshold && consecutiveFramesAbove >= 2
    }
}
