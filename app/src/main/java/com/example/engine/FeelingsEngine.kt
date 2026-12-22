package com.example.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Engine 17: Feelings & Empathy Engine
 *
 * - Asleep by default (enabled = false); woken by Master Engine or Hub switch.
 * - Reads mood ONLY from the user's own voice recognition / user turn (tone hints, speed, words).
 * - Adapts Rani's reply style by mood (happy, tired, angry, sad, stressed, in a hurry, driving and focused).
 * - Shows subtle warmth while never overdoing emotion, never pretending to be human, never lying about being an AI.
 * - Logs ONLY (time and mood) into Memory Engine.
 */
class FeelingsEngine(
    private val onPersistMoodOnlyToMemory: ((timeLabel: String, moodLabel: String) -> Unit)? = null
) {

    private val _state = MutableStateFlow(FeelingsEngineState())
    val state: StateFlow<FeelingsEngineState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                enabled = enabled,
                adaptiveVoiceToneCue = if (enabled) {
                    it.detectedMoodCategory.replyStyleGuidance
                } else {
                    "Asleep — polite 'Yes sir' standby until needed"
                }
            )
        }
    }

    fun setEmotionState(emotion: RaniEmotionState, reason: String = "Manual tuning") {
        val (empathy, warmth, energy, cue) = profileForEmotion(emotion)
        val now = System.currentTimeMillis()
        _state.update { current ->
            val log = FeelingSnapshotLog(
                id = UUID.randomUUID().toString(),
                userInputSample = reason.take(90),
                detectedUserMood = current.detectedUserMood,
                moodCategory = current.detectedMoodCategory,
                raniEmotion = emotion,
                empathyCue = cue,
                timestampMs = now
            )
            current.copy(
                currentEmotion = emotion,
                empathyLevelPercent = empathy,
                warmthPercent = warmth,
                energyPercent = energy,
                adaptiveVoiceToneCue = cue,
                totalMoodShifts = current.totalMoodShifts + 1,
                recentSnapshots = (listOf(log) + current.recentSnapshots).take(25)
            )
        }
    }

    fun toggleAdaptiveVoice(enabled: Boolean) {
        _state.update { it.copy(adaptiveVoiceEnabled = enabled) }
    }

    fun senseFromUserTurn(
        userText: String,
        isDrivingActive: Boolean = false,
        wordsPerMinute: Int = 0,
        fromUserVoice: Boolean = true
    ): FeelingSnapshotLog {
        // Strictly ignore non-user / AI audio for mood detection
        if (!fromUserVoice) {
            return _state.value.recentSnapshots.firstOrNull() ?: FeelingSnapshotLog(
                id = UUID.randomUUID().toString(),
                userInputSample = "Ignored non-user audio",
                detectedUserMood = _state.value.detectedUserMood,
                moodCategory = _state.value.detectedMoodCategory,
                raniEmotion = _state.value.currentEmotion,
                empathyCue = _state.value.adaptiveVoiceToneCue,
                timestampMs = System.currentTimeMillis()
            )
        }

        val clean = userText.trim()
        val (moodCategory, moodLabel, targetEmotion, cue) = classifyUserMood(
            rawText = clean,
            isDrivingActive = isDrivingActive,
            wordsPerMinute = wordsPerMinute
        )
        val (empathy, warmth, energy, defaultCue) = profileForEmotion(targetEmotion)
        val resolvedCue = cue.ifBlank { defaultCue }
        val now = System.currentTimeMillis()
        val log = FeelingSnapshotLog(
            id = UUID.randomUUID().toString(),
            userInputSample = clean.ifBlank { "(user voice turn)" }.take(90),
            detectedUserMood = moodLabel,
            moodCategory = moodCategory,
            raniEmotion = targetEmotion,
            empathyCue = resolvedCue,
            timestampMs = now
        )
        _state.update { current ->
            val shifted = current.currentEmotion != targetEmotion || current.detectedMoodCategory != moodCategory
            current.copy(
                currentEmotion = targetEmotion,
                detectedMoodCategory = moodCategory,
                detectedUserMood = moodLabel,
                empathyLevelPercent = empathy,
                warmthPercent = warmth,
                energyPercent = energy,
                adaptiveVoiceToneCue = resolvedCue,
                totalMoodShifts = current.totalMoodShifts + if (shifted) 1 else 0,
                moodLogCount = current.moodLogCount + 1,
                recentSnapshots = (listOf(log) + current.recentSnapshots).take(25)
            )
        }
        val timeFormatted = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
        onPersistMoodOnlyToMemory?.invoke(timeFormatted, moodCategory.label)
        return log
    }

    suspend fun analyzeDeepMoodWithGemini(
        sampleText: String,
        deepAnalyzer: suspend (sample: String, currentEmotion: String) -> DeepFeelingAnalysis
    ): FeelingSnapshotLog {
        val input = sampleText.trim().ifBlank { "How am I sounding right now?" }
        _state.update { it.copy(isSensingDeepMood = true) }
        return try {
            val res = deepAnalyzer(input, _state.value.currentEmotion.label)
            val resolvedEmotion = parseEmotion(res.recommendedEmotion)
            val resolvedMoodCategory = parseMoodCategory(res.detectedUserMood)
            val now = System.currentTimeMillis()
            val log = FeelingSnapshotLog(
                id = UUID.randomUUID().toString(),
                userInputSample = input.take(90),
                detectedUserMood = res.detectedUserMood.ifBlank { resolvedMoodCategory.label },
                moodCategory = resolvedMoodCategory,
                raniEmotion = resolvedEmotion,
                empathyCue = res.empathyCue.ifBlank { resolvedMoodCategory.replyStyleGuidance },
                timestampMs = now
            )
            _state.update { current ->
                current.copy(
                    currentEmotion = resolvedEmotion,
                    detectedMoodCategory = resolvedMoodCategory,
                    detectedUserMood = log.detectedUserMood,
                    empathyLevelPercent = res.empathyPercent.coerceIn(40, 100),
                    warmthPercent = res.warmthPercent.coerceIn(40, 100),
                    energyPercent = res.energyPercent.coerceIn(20, 100),
                    adaptiveVoiceToneCue = res.toneGuidance.ifBlank { resolvedMoodCategory.replyStyleGuidance },
                    isSensingDeepMood = false,
                    totalMoodShifts = current.totalMoodShifts + 1,
                    moodLogCount = current.moodLogCount + 1,
                    recentSnapshots = (listOf(log) + current.recentSnapshots).take(25)
                )
            }
            val timeFormatted = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
            onPersistMoodOnlyToMemory?.invoke(timeFormatted, resolvedMoodCategory.label)
            log
        } catch (e: CancellationException) {
            _state.update { it.copy(isSensingDeepMood = false) }
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(isSensingDeepMood = false) }
            senseFromUserTurn(input)
        }
    }

    fun buildPromptAffectContext(): String {
        val s = _state.value
        if (!s.adaptiveVoiceEnabled) return ""
        if (!s.enabled && s.totalMoodShifts == 0) return ""
        return "Feelings Context (User Voice Mood=${s.detectedUserMood} [${s.detectedMoodCategory.label}], Rani=${s.currentEmotion.label}, Style=${s.adaptiveVoiceToneCue}). Keep subtle warmth, address user as 'sir', never overdo feelings, never pretend to be human, never lie about being an AI."
    }

    data class DeepFeelingAnalysis(
        val detectedUserMood: String,
        val recommendedEmotion: String,
        val empathyCue: String,
        val toneGuidance: String,
        val empathyPercent: Int,
        val warmthPercent: Int,
        val energyPercent: Int
    )

    companion object {
        data class MoodClassification(
            val category: UserMoodCategory,
            val label: String,
            val raniEmotion: RaniEmotionState,
            val styleCue: String
        )

        fun classifyAffectFromText(rawText: String): Triple<String, RaniEmotionState, String> {
            val res = classifyUserMood(rawText, isDrivingActive = false, wordsPerMinute = 0)
            return Triple(res.label, res.raniEmotion, res.styleCue)
        }

        fun classifyUserMood(
            rawText: String,
            isDrivingActive: Boolean = false,
            wordsPerMinute: Int = 0
        ): MoodClassification {
            val q = rawText.trim().lowercase()
            return when {
                isDrivingActive || q.contains("driving") || q.contains("gaadi") || q.contains("bike chala") ||
                    q.contains("focus") || q.contains("on the road") -> {
                    MoodClassification(
                        UserMoodCategory.DRIVING_FOCUSED,
                        "Driving & Focused",
                        RaniEmotionState.FOCUSED,
                        UserMoodCategory.DRIVING_FOCUSED.replyStyleGuidance
                    )
                }
                wordsPerMinute >= 155 || q.contains("hurry") || q.contains("fast") || q.contains("quick") ||
                    q.contains("jaldi") || q.contains("fatafat") || q.contains("late") || q.contains("فوری") -> {
                    MoodClassification(
                        UserMoodCategory.IN_A_HURRY,
                        "In a Hurry",
                        RaniEmotionState.PROTECTIVE,
                        UserMoodCategory.IN_A_HURRY.replyStyleGuidance
                    )
                }
                q.contains("angry") || q.contains("mad") || q.contains("furious") || q.contains("gussa") ||
                    q.contains("ghussa") || q.contains("bekar") || q.contains("nonsense") || q.contains("غصہ") -> {
                    MoodClassification(
                        UserMoodCategory.ANGRY,
                        "Angry / Frustrated",
                        RaniEmotionState.CALM,
                        UserMoodCategory.ANGRY.replyStyleGuidance
                    )
                }
                q.contains("tired") || q.contains("exhausted") || q.contains("sleepy") || q.contains("thak") ||
                    q.contains("neend") || q.contains("تھک") -> {
                    MoodClassification(
                        UserMoodCategory.TIRED,
                        "Tired",
                        RaniEmotionState.CARING,
                        UserMoodCategory.TIRED.replyStyleGuidance
                    )
                }
                q.contains("sad") || q.contains("cry") || q.contains("down") || q.contains("udas") ||
                    q.contains("udaas") || q.contains("اداس") || q.contains("dukhi") -> {
                    MoodClassification(
                        UserMoodCategory.SAD,
                        "Sad",
                        RaniEmotionState.EMPATHETIC,
                        UserMoodCategory.SAD.replyStyleGuidance
                    )
                }
                q.contains("stress") || q.contains("worried") || q.contains("pareshan") ||
                    q.contains("tension") || q.contains("پریشان") ||
                    q.contains("तनाव") || q.contains("परेशान") ||
                    q.contains("error") || q.contains("crash") -> {
                    MoodClassification(
                        UserMoodCategory.STRESSED,
                        "Stressed / Seeking Support",
                        RaniEmotionState.EMPATHETIC,
                        UserMoodCategory.STRESSED.replyStyleGuidance
                    )
                }
                q.contains("great") || q.contains("awesome") || q.contains("happy") ||
                    q.contains("love") || q.contains("shukriya") || q.contains("maza") ||
                    q.contains("zabardast") || q.contains("خوش") || q.contains("بہت خوب") -> {
                    MoodClassification(
                        UserMoodCategory.HAPPY,
                        "Happy / Motivated",
                        RaniEmotionState.EXCITED,
                        UserMoodCategory.HAPPY.replyStyleGuidance
                    )
                }
                q.contains("code") || q.contains("build") || q.contains("debug") ||
                    q.contains("analyze") || q.contains("plan") -> {
                    MoodClassification(
                        UserMoodCategory.NEUTRAL,
                        "Deep Focus / Builder",
                        RaniEmotionState.FOCUSED,
                        "Deliver structured, concise 'Yes sir' clarity"
                    )
                }
                else -> {
                    MoodClassification(
                        UserMoodCategory.NEUTRAL,
                        "Steady / Conversational",
                        RaniEmotionState.CARING,
                        "Keep polite 'Yes sir' clarity with light natural warmth"
                    )
                }
            }
        }

        fun parseMoodCategory(text: String): UserMoodCategory {
            val q = text.trim().lowercase()
            return when {
                "happy" in q -> UserMoodCategory.HAPPY
                "tired" in q -> UserMoodCategory.TIRED
                "angry" in q -> UserMoodCategory.ANGRY
                "sad" in q -> UserMoodCategory.SAD
                "stress" in q -> UserMoodCategory.STRESSED
                "hurry" in q -> UserMoodCategory.IN_A_HURRY
                "driv" in q || "focus" in q -> UserMoodCategory.DRIVING_FOCUSED
                else -> UserMoodCategory.NEUTRAL
            }
        }

        fun parseEmotion(nameOrLabel: String): RaniEmotionState {
            val q = nameOrLabel.trim().lowercase()
            return RaniEmotionState.entries.firstOrNull {
                it.name.equals(q, ignoreCase = true) || it.label.lowercase().contains(q) || it.badge.lowercase() == q
            } ?: RaniEmotionState.CARING
        }

        private fun profileForEmotion(emotion: RaniEmotionState): List4IntString {
            return when (emotion) {
                RaniEmotionState.CALM -> List4IntString(88, 84, 52, "Steady, patient, calm 'Yes sir' tone")
                RaniEmotionState.CARING -> List4IntString(90, 92, 72, "Gentle and warm 'Yes sir' partner clarity")
                RaniEmotionState.EMPATHETIC -> List4IntString(97, 96, 58, "Gentle warmth first, reassuring without overdoing it")
                RaniEmotionState.EXCITED -> List4IntString(84, 88, 90, "Cheerful, upbeat encouragement — never overdone")
                RaniEmotionState.FOCUSED -> List4IntString(78, 76, 82, "Short, calm, crisp clarity for focus or driving")
                RaniEmotionState.PROTECTIVE -> List4IntString(92, 82, 84, "Short, calm, decisive urgency for fast action")
            }
        }

        private data class List4IntString(
            val empathy: Int,
            val warmth: Int,
            val energy: Int,
            val cue: String
        )
    }
}
