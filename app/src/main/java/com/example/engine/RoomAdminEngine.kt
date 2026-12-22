package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class RoomLanguage(val label: String, val code: String) {
    URDU("Urdu", "ur"),
    ENGLISH("English", "en"),
    ARABIC("Arabic", "ar"),
    CHINESE("Chinese", "zh"),
    FILIPINO("Filipino", "fil")
}

/**
 * Editable Agency Roles & Room Rules placeholder inside Rani's instructions.
 * Sir can fill in real agency roles, payout rules, and room rules anytime.
 */
data class AgencyRulesConfig(
    val ownerAndAdminRoles: String = "[FILL IN: Owner, Super Admin, & Admin powers]",
    val hostRolesAndRules: String = "[FILL IN: Host target hours, coin rules, conduct]",
    val agentAndResellerRoles: String = "[FILL IN: Agency & Reseller commission/rules]",
    val roomRulesAndBanPolicy: String = "[FILL IN: Voice conduct, harassment, ban rules]",
    val extraNotes: String = ""
) {
    fun toInstructionBlock(): String = buildString {
        appendLine("AGENCY ROLES & ROOM RULES (Rani Room Admin):")
        appendLine("• Owner / Admin Roles: $ownerAndAdminRoles")
        appendLine("• Host Roles & Rules: $hostRolesAndRules")
        appendLine("• Agent / Reseller Roles: $agentAndResellerRoles")
        appendLine("• Room Rules & Ban Policy: $roomRulesAndBanPolicy")
        if (extraNotes.isNotBlank()) appendLine("• Extra Notes: $extraNotes")
        append("ESCALATION RULE: Answer routine questions 24/7 in the user's language and translate to Urdu for Azam sir. Any request involving money, refunds, or punishment/action against a user MUST escalate to Azam sir or a human admin.")
    }
}

/**
 * Connection contract for the upcoming Live Audio-Video Room app.
 * Replace PlaceholderLiveRoomConnector once the room app backend/SDK is built.
 */
interface LiveRoomConnector {
    val isPlaceholder: Boolean
    suspend fun connectAdminAccount(roomIdOrLink: String, adminAccountId: String): Pair<Boolean, String>
    suspend fun disconnectAdminAccount(roomId: String)
    suspend fun sendTextReply(roomId: String, message: String): Boolean
}

class PlaceholderLiveRoomConnector : LiveRoomConnector {
    override val isPlaceholder: Boolean = true

    override suspend fun connectAdminAccount(roomIdOrLink: String, adminAccountId: String): Pair<Boolean, String> {
        return false to "Live room app not built yet — connection saved as placeholder for '$roomIdOrLink' (admin account: $adminAccountId)."
    }

    override suspend fun disconnectAdminAccount(roomId: String) = Unit

    override suspend fun sendTextReply(roomId: String, message: String): Boolean = false
}

data class ManagedRoomSession(
    val roomId: String,
    val roomLink: String,
    val adminAccountId: String,
    val active24x7OnServer: Boolean = true,
    val connectionStatus: String = "PLACEHOLDER_NOT_CONNECTED",
    val sharedBrainId: String = "rani_shared_brain_v1",
    val lastActivityNote: String = "Waiting for live room app connector"
)

data class RoomSupportTicket(
    val id: String = UUID.randomUUID().toString(),
    val roomId: String,
    val userLabel: String,
    val userLanguage: RoomLanguage,
    val originalMessage: String,
    val urduTranslationForOwner: String,
    val raniAnswer: String,
    val escalatedToHumanAdmin: Boolean,
    val status: String = if (escalatedToHumanAdmin) "ESCALATED_TO_ADMIN" else "ANSWERED_24x7",
    val timestampMs: Long = System.currentTimeMillis()
)

data class RoomAdminState(
    val connectorPlaceholderActive: Boolean = true,
    val liveRoomEndpointPlaceholder: String = "https://[FILL_IN_LIVE_ROOM_SERVER_URL]",
    val agencyRules: AgencyRulesConfig = AgencyRulesConfig(),
    val managedRooms: List<ManagedRoomSession> = emptyList(),
    val supportTickets: List<RoomSupportTicket> = emptyList(),
    val sharedBrainStatus: String = "One shared Rani brain across all rooms (1 admin account per room).",
    val lastStatusNote: String = "Room Admin structure ready (Urdu/English/Arabic/Chinese/Filipino + Urdu translation)."
)

/**
 * Engine 25: Room Admin & 24-Hour Support Engine
 * - One admin account config per room, multiple rooms possible, one shared Rani brain.
 * - Placeholder connector ready to plug into the future live audio-video room app.
 * - Supports Urdu, English, Arabic, Chinese, Filipino + Urdu translation for sir.
 * - Explains agency roles & rules from sir's editable AgencyRulesConfig.
 * - 24-hour complaint/support agent: routine answers handled directly,
 *   money/refund/user-action complaints escalated to sir or a real admin.
 */
class RoomAdminEngine(
    private var connector: LiveRoomConnector = PlaceholderLiveRoomConnector()
) {
    private val _state = MutableStateFlow(RoomAdminState())
    val state: StateFlow<RoomAdminState> = _state.asStateFlow()

    fun attachRoomConnector(liveConnector: LiveRoomConnector) {
        connector = liveConnector
        _state.update {
            it.copy(
                connectorPlaceholderActive = liveConnector.isPlaceholder,
                lastStatusNote = if (liveConnector.isPlaceholder) {
                    "Using placeholder live room connector."
                } else {
                    "Live room app connector attached."
                }
            )
        }
    }

    fun updateAgencyRules(rules: AgencyRulesConfig) {
        _state.update {
            it.copy(
                agencyRules = rules,
                lastStatusNote = "Agency roles & rules updated in Rani's shared room brain."
            )
        }
    }

    fun updateRoomEndpointPlaceholder(url: String) {
        _state.update { it.copy(liveRoomEndpointPlaceholder = url.trim()) }
    }

    suspend fun registerRoom(
        roomIdOrLink: String,
        adminAccountId: String
    ): ManagedRoomSession? {
        val clean = roomIdOrLink.trim()
        val adminId = adminAccountId.trim().ifBlank { "rani_admin_${clean.hashCode().toString().takeLast(4)}" }
        if (clean.isEmpty()) return null

        val extractedId = clean.substringAfterLast("/").ifBlank { clean }
        val (connected, note) = connector.connectAdminAccount(clean, adminId)
        val session = ManagedRoomSession(
            roomId = extractedId,
            roomLink = if (clean.startsWith("https://")) clean else "",
            adminAccountId = adminId,
            active24x7OnServer = true,
            connectionStatus = if (connected) "CONNECTED_24x7" else "PLACEHOLDER_NOT_CONNECTED",
            lastActivityNote = note
        )
        _state.update { cur ->
            val updated = (listOf(session) + cur.managedRooms.filterNot { it.roomId == extractedId }).take(25)
            cur.copy(
                managedRooms = updated,
                lastStatusNote = note
            )
        }
        return session
    }

    suspend fun removeRoom(roomId: String) {
        connector.disconnectAdminAccount(roomId)
        _state.update { cur ->
            cur.copy(managedRooms = cur.managedRooms.filterNot { it.roomId == roomId })
        }
    }

    fun needsHumanAdminEscalation(message: String): Boolean {
        val q = message.lowercase()
        val escalateTerms = listOf(
            "money", "paise", "refund", "payment", "withdraw", "salary", "payout", "coin missing",
            "ban ", "block ", "kick ", "suspend", "report user", "harass", "scam", "fraud", "abuse",
            "police", "legal", "punish", "action against", "saza"
        )
        return escalateTerms.any { it in q }
    }

    fun processRoomSupportOrQuestion(
        roomId: String,
        userLabel: String,
        userLanguage: RoomLanguage,
        message: String,
        urduTranslation: String
    ): RoomSupportTicket {
        val escalate = needsHumanAdminEscalation(message)
        val rules = _state.value.agencyRules
        val answer = if (escalate) {
            "Thank you for reporting this. Issues involving money, payouts, or action against a user have been escalated to Azam sir / a real admin for review."
        } else {
            val q = message.lowercase()
            when {
                q.contains("host") -> "Host rules: ${rules.hostRolesAndRules}"
                q.contains("agent") || q.contains("reseller") -> "Agent/Reseller rules: ${rules.agentAndResellerRoles}"
                q.contains("admin") || q.contains("owner") || q.contains("role") -> "Roles: ${rules.ownerAndAdminRoles}"
                q.contains("rule") -> "Room rules: ${rules.roomRulesAndBanPolicy}"
                else -> "I am Rani (24-hour room admin support). I logged your message and can explain host, agent, reseller, admin, or room rules anytime."
            }
        }

        val ticket = RoomSupportTicket(
            roomId = roomId,
            userLabel = userLabel,
            userLanguage = userLanguage,
            originalMessage = message,
            urduTranslationForOwner = urduTranslation.ifBlank { "[Urdu translation pending for ${userLanguage.label} text]: $message" },
            raniAnswer = answer,
            escalatedToHumanAdmin = escalate
        )
        _state.update { cur ->
            cur.copy(
                supportTickets = (listOf(ticket) + cur.supportTickets).take(80),
                lastStatusNote = if (escalate) {
                    "Escalated ticket from $userLabel ($roomId) to sir/human admin."
                } else {
                    "Answered 24/7 support question from $userLabel (${userLanguage.label})."
                }
            )
        }
        return ticket
    }
}
