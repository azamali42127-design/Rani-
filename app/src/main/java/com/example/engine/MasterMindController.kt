package com.example.engine

import com.example.ai.RaniCorePersona

enum class AuditItemStatus {
    VERIFIED_CODE,
    PARTIAL,
    NEEDS_CREDENTIALS_OR_PERMISSION,
    NOT_CONFIGURED
}

data class MasterMindAuditEntry(
    val id: String,
    val title: String,
    val status: AuditItemStatus,
    val detail: String
)

data class DelegationDecision(
    val targetEngineId: String,
    val routingMode: String, // "REMOTE_PRIMARY", "REMOTE_FAILOVER", or "FALLBACK_LOCAL"
    val requiresOwnerApproval: Boolean,
    val reason: String
)

data class MasterMindAuditSnapshot(
    val totalEngineEnums: Int,
    val totalCreatorAgents: Int,
    val onlineServersCount: Int,
    val stuckTasksCount: Int,
    val entries: List<MasterMindAuditEntry>
)

/**
 * Non-duplicative central Master Mind audit & delegation helper coordinating existing
 * engines, 3-server health, permissions, and honest capability reporting.
 */
object MasterMindController {

    private val BIG_ACTION_KEYWORDS = listOf(
        "send money", "transfer money", "pay ", "delete all", "shutdown server",
        "paise bhej", "payment", "uninstall", "factory reset", "format "
    )

    fun requiresOwnerConfirmation(prompt: String): Boolean {
        val lower = prompt.trim().lowercase()
        return BIG_ACTION_KEYWORDS.any { it in lower }
    }

    /**
     * Selects the best existing engine and explicitly chooses remote vs local execution
     * without ever pretending an offline server is reachable.
     */
    fun delegateToBestEngine(
        prompt: String,
        onlineServers: List<ThreeServerNode>
    ): DelegationDecision {
        val engineId = RaniCorePersona.pickEngineForPrompt(prompt)
        val needsApproval = requiresOwnerConfirmation(prompt)
        val compatible = onlineServers.filter { node ->
            node.isAvailableForRouting &&
                (node.supportedCapabilities.isEmpty() || engineId in node.supportedCapabilities)
        }
        return when {
            compatible.isNotEmpty() -> {
                val chosen = compatible.first()
                DelegationDecision(
                    targetEngineId = engineId,
                    routingMode = if (chosen.role == ThreeServerRole.CHHOTI_RANI_PRIMARY || chosen.role == ThreeServerRole.BIG_RANI_MAIN) {
                        "REMOTE_PRIMARY"
                    } else {
                        "REMOTE_FAILOVER"
                    },
                    requiresOwnerApproval = needsApproval,
                    reason = "Routed '$engineId' to healthy compatible server ${chosen.role.label}."
                )
            }
            else -> DelegationDecision(
                targetEngineId = engineId,
                routingMode = "FALLBACK_LOCAL",
                requiresOwnerApproval = needsApproval,
                reason = "No compatible remote server is healthy; safely running '$engineId' locally where supported."
            )
        }
    }

    /**
     * Generates an honest Master Mind system audit derived from real enum counts,
     * server probes, and known configuration flags (never fabricates green status).
     */
    fun buildAuditSnapshot(
        threeServerState: ThreeServerState,
        stuckTasksCount: Int,
        micGranted: Boolean,
        cameraGranted: Boolean,
        locationGranted: Boolean,
        notificationsGranted: Boolean
    ): MasterMindAuditSnapshot {
        val onlineCount = threeServerState.servers.count { it.health == ThreeServerHealth.ONLINE }
        val entries = listOf(
            MasterMindAuditEntry(
                id = "engines_registry",
                title = "AI Engines Registry",
                status = AuditItemStatus.VERIFIED_CODE,
                detail = "${RaniEngineId.entries.size} RaniEngineId entries and ${CreatorAgentRole.entries.size} Creator agents preserved."
            ),
            MasterMindAuditEntry(
                id = "three_servers",
                title = "Three-Server Health",
                status = if (onlineCount >= 2) AuditItemStatus.VERIFIED_CODE else AuditItemStatus.PARTIAL,
                detail = "$onlineCount/3 configured servers currently reporting verified JSON ONLINE."
            ),
            MasterMindAuditEntry(
                id = "stuck_tasks",
                title = "Automation Task Hygiene",
                status = if (stuckTasksCount == 0) AuditItemStatus.VERIFIED_CODE else AuditItemStatus.PARTIAL,
                detail = "$stuckTasksCount task(s) stuck in PENDING/RUNNING."
            ),
            MasterMindAuditEntry(
                id = "android_permissions",
                title = "Android Runtime Permissions",
                status = if (micGranted && cameraGranted && locationGranted && notificationsGranted) {
                    AuditItemStatus.VERIFIED_CODE
                } else {
                    AuditItemStatus.NEEDS_CREDENTIALS_OR_PERMISSION
                },
                detail = "mic=$micGranted camera=$cameraGranted location=$locationGranted notifications=$notificationsGranted"
            ),
            MasterMindAuditEntry(
                id = "webrtc_media_failover",
                title = "WebRTC STUN/TURN & Signaling",
                status = AuditItemStatus.NOT_CONFIGURED,
                detail = "Not configured; live audio uses Gemini Live WebSocket without call-transfer continuity claims."
            ),
            MasterMindAuditEntry(
                id = "rdi_rfilter_spec138",
                title = "RDI / R-Filter / 138-Feature Spec",
                status = AuditItemStatus.NOT_CONFIGURED,
                detail = "Modules/specification file not bundled in workspace; reported honestly."
            )
        )
        return MasterMindAuditSnapshot(
            totalEngineEnums = RaniEngineId.entries.size,
            totalCreatorAgents = CreatorAgentRole.entries.size,
            onlineServersCount = onlineCount,
            stuckTasksCount = stuckTasksCount,
            entries = entries
        )
    }
}
