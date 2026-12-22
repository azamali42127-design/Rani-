package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

const val MAX_ROOM_VOICE_USERS = 50

data class RoomParticipant(
    val userId: String,
    val displayName: String,
    val micNumber: Int,
    val language: String = "Urdu",
    val isSpeaking: Boolean = false,
    val energyLevel: Float = 0f,
    val lastSpokeAtMs: Long = 0L
) {
    fun formatCallout(): String = "$displayName (ID: $userId, Mic #$micNumber)"
}

data class RoomVoicesState(
    val roomId: String = "",
    val participants: List<RoomParticipant> = emptyList(),
    val activeSpeaker: RoomParticipant? = null,
    val overlappingSpeakers: List<RoomParticipant> = emptyList(),
    val turnQueueIds: List<String> = emptyList(),
    val lastFloorCallout: String = "Room ready (up to $MAX_ROOM_VOICE_USERS users).",
    val capacityLimit: Int = MAX_ROOM_VOICE_USERS
)

/**
 * Engine 24: Room Voices Engine
 * Lightweight separate engine for audio/video rooms with up to ~50 users.
 * Decides who is speaking, manages fair speaking turns, and when several people speak
 * simultaneously, calls each clearly by Name + ID + Mic number.
 */
class RoomVoicesEngine {

    private val _state = MutableStateFlow(RoomVoicesState())
    val state: StateFlow<RoomVoicesState> = _state.asStateFlow()

    fun setRoom(roomId: String) {
        _state.update {
            it.copy(
                roomId = roomId.trim(),
                lastFloorCallout = "Monitoring voice floor for room '${roomId.trim()}' (max $MAX_ROOM_VOICE_USERS users)."
            )
        }
    }

    fun upsertParticipant(participant: RoomParticipant): Pair<Boolean, String> {
        val cur = _state.value
        val exists = cur.participants.any { it.userId == participant.userId }
        if (!exists && cur.participants.size >= MAX_ROOM_VOICE_USERS) {
            return false to "Room full ($MAX_ROOM_VOICE_USERS users max)."
        }
        val next = cur.participants
            .filterNot { it.userId == participant.userId } + participant
        _state.update { it.copy(participants = next.sortedBy { p -> p.micNumber }) }
        return true to "${participant.formatCallout()} active in room."
    }

    fun removeParticipant(userId: String) {
        _state.update { cur ->
            val filtered = cur.participants.filterNot { it.userId == userId }
            val nextQueue = cur.turnQueueIds.filterNot { it == userId }
            cur.copy(
                participants = filtered,
                turnQueueIds = nextQueue,
                activeSpeaker = cur.activeSpeaker?.takeIf { it.userId != userId },
                overlappingSpeakers = cur.overlappingSpeakers.filterNot { it.userId == userId }
            )
        }
    }

    fun requestTurn(userId: String): String {
        val p = _state.value.participants.firstOrNull { it.userId == userId }
            ?: return "User ID $userId is not in the room."
        _state.update { cur ->
            val nextQueue = if (userId in cur.turnQueueIds) cur.turnQueueIds else cur.turnQueueIds + userId
            cur.copy(
                turnQueueIds = nextQueue,
                lastFloorCallout = "${p.formatCallout()} added to turn queue (#${nextQueue.indexOf(userId) + 1})."
            )
        }
        return _state.value.lastFloorCallout
    }

    /**
     * Evaluates simultaneous speech states and generates a Name + ID + Mic # callout
     * whenever multiple users talk at once.
     */
    fun updateSpeakingSnapshot(
        speakingLevelsByUserId: Map<String, Float>,
        threshold: Float = 0.08f,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val updatedParticipants = _state.value.participants.map { p ->
            val level = speakingLevelsByUserId[p.userId] ?: 0f
            val speaking = level >= threshold
            p.copy(
                isSpeaking = speaking,
                energyLevel = level,
                lastSpokeAtMs = if (speaking) nowMs else p.lastSpokeAtMs
            )
        }

        val activeList = updatedParticipants
            .filter { it.isSpeaking }
            .sortedByDescending { it.energyLevel }

        val callout = when {
            activeList.isEmpty() -> {
                val nextUp = _state.value.turnQueueIds.firstOrNull()?.let { qid ->
                    updatedParticipants.firstOrNull { it.userId == qid }
                }
                if (nextUp != null) {
                    "Floor is open. Next turn: ${nextUp.formatCallout()}."
                } else {
                    "Everyone is quiet."
                }
            }
            activeList.size == 1 -> {
                val speaker = activeList.first()
                "Speaking now: ${speaker.formatCallout()}."
            }
            else -> {
                val winner = activeList.first()
                val others = activeList.drop(1)
                val allNames = activeList.joinToString(", ") { it.formatCallout() }
                "Multiple speakers at once: $allNames. Please hold mics: ${others.joinToString(" & ") { it.formatCallout() }}. Turn given to ${winner.formatCallout()}."
            }
        }

        _state.update { cur ->
            val nextQueue = if (activeList.size == 1 && cur.turnQueueIds.firstOrNull() == activeList.first().userId) {
                cur.turnQueueIds.drop(1)
            } else {
                cur.turnQueueIds
            }
            cur.copy(
                participants = updatedParticipants,
                activeSpeaker = activeList.firstOrNull(),
                overlappingSpeakers = if (activeList.size > 1) activeList else emptyList(),
                turnQueueIds = nextQueue,
                lastFloorCallout = callout
            )
        }
        return callout
    }
}
