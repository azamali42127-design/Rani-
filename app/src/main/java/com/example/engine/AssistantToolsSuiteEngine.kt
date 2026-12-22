package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Unified Runtime Suite for Part 2 Tools (Items 5..13) + Big Action Confirmation Gate:
 * 5. Morning Brief
 * 6. Reply Drafts in User Style (always asks before sending)
 * 7. Follow-up Reminders for Promises
 * 8. Driving Mode Voice Announcer
 * 9. Call Screening (unknown calls)
 * 10. Live Translation (Hindi / Urdu / English)
 * 11. Calendar & Reminders
 * 12. Trip Log & Maintenance Reminders
 * 13. Voice Notes & Daily Accounts
 */
class AssistantToolsSuiteEngine {

    private val _state = MutableStateFlow(AssistantToolsSuiteState())
    val state: StateFlow<AssistantToolsSuiteState> = _state.asStateFlow()

    private val _pendingBigAction = MutableStateFlow<PendingBigActionApproval?>(null)
    val pendingBigAction: StateFlow<PendingBigActionApproval?> = _pendingBigAction.asStateFlow()

    fun queueBigActionApproval(
        actionName: String,
        title: String,
        description: String,
        payload: String,
        targetArg: String = ""
    ): PendingBigActionApproval {
        val req = PendingBigActionApproval(
            id = UUID.randomUUID().toString(),
            actionName = actionName,
            title = title,
            description = description,
            payload = payload,
            targetArg = targetArg
        )
        _pendingBigAction.value = req
        return req
    }

    fun consumePendingBigAction(): PendingBigActionApproval? {
        val current = _pendingBigAction.value
        _pendingBigAction.value = null
        return current
    }

    fun dismissPendingBigAction() {
        _pendingBigAction.value = null
    }

    // 5. Morning Brief
    fun composeAndStoreMorningBrief(
        weatherAndTraffic: String,
        importantMessagesCount: Int,
        importantPreview: String,
        pendingTasks: List<String>,
        duePromisesCount: Int
    ): String {
        val tasksText = if (pendingTasks.isEmpty()) {
            "No urgent pending tasks."
        } else {
            pendingTasks.take(4).joinToString(", ")
        }
        val brief = buildString {
            append("Good morning sir. ")
            append("Weather & route: ${weatherAndTraffic.ifBlank { "Clear road conditions" }}. ")
            append("Messages: $importantMessagesCount unread (${importantPreview.ifBlank { "all clear" }}). ")
            append("Today's tasks: $tasksText")
            if (duePromisesCount > 0) {
                append(" You also have $duePromisesCount follow-up promise(s) to check.")
            }
        }
        _state.update {
            it.copy(
                lastMorningBrief = brief,
                morningBriefAtMs = System.currentTimeMillis()
            )
        }
        return brief
    }

    // 6. Reply Drafts in User Style
    fun addReplyDraft(
        recipient: String,
        incomingMessage: String,
        draftedReply: String,
        styleNote: String = "Matched sir's tone from recent messages"
    ): ReplyDraftItem {
        val item = ReplyDraftItem(
            id = UUID.randomUUID().toString(),
            recipient = recipient.ifBlank { "Contact" },
            incomingMessage = incomingMessage.ifBlank { "(Incoming message)" },
            draftedReply = draftedReply.trim(),
            styleNote = styleNote,
            status = "Awaiting Approval"
        )
        _state.update { current ->
            current.copy(replyDrafts = (listOf(item) + current.replyDrafts).take(20))
        }
        return item
    }

    fun markReplyDraftStatus(draftId: String, newStatus: String) {
        _state.update { current ->
            current.copy(
                replyDrafts = current.replyDrafts.map {
                    if (it.id == draftId) it.copy(status = newStatus) else it
                }
            )
        }
    }

    // 7. Follow-up Reminders (promises made to people)
    fun addFollowUpPromise(
        personName: String,
        promiseText: String,
        dueInHours: Int = 4
    ): FollowUpPromiseItem {
        val hrs = dueInHours.coerceIn(1, 720)
        val item = FollowUpPromiseItem(
            id = UUID.randomUUID().toString(),
            personName = personName.ifBlank { "Someone" },
            promiseText = promiseText.trim(),
            dueLabel = "In $hrs hr(s)",
            dueAtMs = System.currentTimeMillis() + hrs * 3_600_000L,
            completed = false
        )
        _state.update { current ->
            current.copy(followUpPromises = (listOf(item) + current.followUpPromises).take(25))
        }
        return item
    }

    fun completeFollowUpPromise(id: String) {
        _state.update { current ->
            current.copy(
                followUpPromises = current.followUpPromises.map {
                    if (it.id == id) it.copy(completed = true) else it
                }
            )
        }
    }

    // 8. Driving Mode Voice Announcer
    fun setDrivingVoiceActive(active: Boolean) {
        _state.update { it.copy(drivingVoiceActive = active) }
    }

    fun buildCalmDrivingAnnouncement(sender: String, preview: String, isCall: Boolean): String {
        val shortPreview = preview.trim().take(80)
        val msg = if (isCall) {
            "Yes sir, $sender is calling. Say reply or screen call."
        } else {
            "Yes sir, message from $sender: $shortPreview. Tell me a short reply if needed."
        }
        _state.update { it.copy(lastDrivingAnnouncement = msg) }
        return msg
    }

    // 9. Call Screening (unknown calls)
    fun logScreenedCall(callerLabel: String, reason: String): CallScreeningLog {
        val q = reason.lowercase()
        val rec = when {
            "spam" in q || "loan" in q || "promo" in q || "telemarket" in q ->
                "Likely spam/sales — recommend declining, sir."
            "delivery" in q || "courier" in q || "parcel" in q || "rider" in q ->
                "Delivery/rider at gate — safe to answer or send quick instruction."
            else ->
                "Caller stated: ${reason.ifBlank { "No reason provided" }} — ask sir to accept or decline."
        }
        val entry = CallScreeningLog(
            id = UUID.randomUUID().toString(),
            callerLabel = callerLabel.ifBlank { "Unknown Number" },
            reason = reason.ifBlank { "Screened unknown call" },
            recommendation = rec
        )
        _state.update { current ->
            current.copy(callScreenLogs = (listOf(entry) + current.callScreenLogs).take(20))
        }
        return entry
    }

    // 10. Live Translation speech output tracking & HI/UR/EN pair helpers
    fun syncTranslationConfig(
        enabled: Boolean,
        sourceLanguage: String,
        targetLanguage: String,
        drivingMode: Boolean
    ) {
        val cleanSource = normalizeTranslateLanguage(sourceLanguage, default = "Urdu")
        val cleanTarget = normalizeTranslateLanguage(targetLanguage, default = "English")
        _state.update {
            it.copy(
                liveTranslateEnabled = enabled,
                liveTranslateSource = cleanSource,
                liveTranslateTarget = cleanTarget,
                liveTranslateDrivingMode = drivingMode
            )
        }
    }

    fun swapTranslationLanguages(): Pair<String, String> {
        val current = _state.value
        val newSource = normalizeTranslateLanguage(current.liveTranslateTarget, default = "English")
        val newTarget = normalizeTranslateLanguage(current.liveTranslateSource, default = "Urdu")
        _state.update {
            it.copy(
                liveTranslateSource = newSource,
                liveTranslateTarget = newTarget
            )
        }
        return newSource to newTarget
    }

    fun formatDrivingTranslationOutput(translatedText: String, drivingMode: Boolean): String {
        val clean = translatedText.trim().replace(Regex("\\s+"), " ")
        if (!drivingMode || clean.length <= 65) return clean
        val firstSentence = clean.split(Regex("(?<=[.!?।۔])\\s+")).firstOrNull()?.trim().orEmpty()
        return if (firstSentence.isNotBlank() && firstSentence.length <= 140) {
            firstSentence
        } else {
            clean.take(137).trimEnd() + "..."
        }
    }

    fun normalizeTranslateLanguage(raw: String, default: String = "English"): String {
        val lower = raw.trim().lowercase()
        return when {
            lower.contains("hindi") || lower == "hi" -> "Hindi"
            lower.contains("urdu") || lower == "ur" -> "Urdu"
            lower.contains("english") || lower == "en" -> "English"
            else -> default
        }
    }

    fun recordSpeechTranslation(formatted: String) {
        _state.update { it.copy(lastSpeechTranslation = formatted) }
    }

    // 12. Trip Log & Maintenance Reminders
    fun addMaintenanceReminder(
        vehicleLabel: String,
        taskTitle: String,
        intervalKm: Int,
        currentTotalKm: Double
    ): MaintenanceReminderItem {
        val item = MaintenanceReminderItem(
            id = UUID.randomUUID().toString(),
            vehicleLabel = vehicleLabel.ifBlank { "Primary Bike / Car" },
            taskTitle = taskTitle.ifBlank { "Engine Oil & Filter Check" },
            intervalKm = intervalKm.coerceAtLeast(100),
            dueAtKm = currentTotalKm + intervalKm.coerceAtLeast(100),
            completed = false
        )
        _state.update { current ->
            current.copy(maintenanceReminders = (listOf(item) + current.maintenanceReminders).take(20))
        }
        return item
    }

    fun checkDueMaintenance(currentTotalKm: Double): List<MaintenanceReminderItem> {
        return _state.value.maintenanceReminders.filter { !it.completed && currentTotalKm >= it.dueAtKm }
    }

    fun markMaintenanceDone(id: String) {
        _state.update { current ->
            current.copy(
                maintenanceReminders = current.maintenanceReminders.map {
                    if (it.id == id) it.copy(completed = true) else it
                }
            )
        }
    }

    // 13. Voice Notes & Daily Accounts
    fun addVoiceNote(title: String, transcript: String, languageLabel: String): VoiceNoteItem {
        val note = VoiceNoteItem(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Voice Note" },
            transcript = transcript.trim(),
            languageLabel = languageLabel.ifBlank { "Auto" }
        )
        _state.update { current ->
            current.copy(voiceNotes = (listOf(note) + current.voiceNotes).take(30))
        }
        return note
    }

    fun addDailyAccountEntry(
        title: String,
        amount: Double,
        isIncome: Boolean,
        category: String = "Daily"
    ): DailyAccountEntry {
        val entry = DailyAccountEntry(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { if (isIncome) "Income" else "Expense" },
            amount = amount.coerceAtLeast(0.0),
            isIncome = isIncome,
            category = category.ifBlank { "Daily" }
        )
        _state.update { current ->
            current.copy(dailyAccounts = (listOf(entry) + current.dailyAccounts).take(50))
        }
        return entry
    }

    fun getDailyAccountsSummary(): String {
        val entries = _state.value.dailyAccounts
        val income = entries.filter { it.isIncome }.sumOf { it.amount }
        val expense = entries.filter { !it.isIncome }.sumOf { it.amount }
        val net = income - expense
        return "Yes sir, today's accounts: Income ${income.toInt()}, Expense ${expense.toInt()}, Balance ${net.toInt()} (${entries.size} entries)."
    }

    companion object {
        fun extractUserWritingStyleSample(messages: List<com.example.data.VoiceMessageEntity>): String {
            val userSamples = messages.filter { it.isUser }.take(6).map { it.text.trim() }.filter { it.isNotBlank() }
            return if (userSamples.isEmpty()) {
                "Short, polite Urdu/English code-switched or crisp English replies"
            } else {
                userSamples.joinToString(" | ").take(400)
            }
        }
    }
}
