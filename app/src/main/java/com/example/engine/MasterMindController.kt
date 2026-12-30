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

enum class DiagnosticHealthState(val label: String) {
    WORKING("WORKING"),
    DEGRADED("DEGRADED"),
    PENDING("PENDING"),
    FAILED("FAILED")
}

data class SelfDiagnosticRow(
    val area: String,
    val status: DiagnosticHealthState,
    val detail: String
)

data class ProblemReport8Step(
    val problem: String,
    val possibleCause: String,
    val severity: String,
    val bestSolution: String,
    val diagnosticCheck: String,
    val autoFixAttempt: String,
    val verification: String,
    val finalStatus: DiagnosticHealthState
)

data class SelfDiagnosticSnapshot(
    val overall: DiagnosticHealthState,
    val checkedAtMs: Long,
    val rows: List<SelfDiagnosticRow>,
    val problemReports: List<ProblemReport8Step>,
    val summary: String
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

    private val BEARER_REGEX = Regex("(?i)bearer\\s+[a-z0-9._\\-+/=]{8,}")
    private val SECRET_ASSIGN_REGEX = Regex("(?i)(api[_-]?key|token|secret|password)\\s*[:=]\\s*['\"]?[a-z0-9._\\-+/=]{8,}['\"]?")

    fun redactSecrets(raw: String): String {
        return raw
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(SECRET_ASSIGN_REGEX) { match -> "${match.groupValues[1]}=[REDACTED]" }
    }

    fun buildProblemReport8Step(
        httpCode: Int,
        component: String,
        rawError: String,
        autoFixAttempted: String = "No automatic mutation performed; diagnostic classification only.",
        verified: Boolean = false
    ): ProblemReport8Step {
        val safeComponent = component.trim().ifBlank { "unknown" }
        val safeError = redactSecrets(rawError.trim()).take(220)
        val (cause, severity, solution, finalStatus) = when (httpCode) {
            400 -> Quad(
                "Malformed request payload or missing required parameter.",
                "MEDIUM",
                "Validate prompt/assistantId/sessionId JSON fields before retrying.",
                if (verified) DiagnosticHealthState.WORKING else DiagnosticHealthState.FAILED
            )
            401 -> Quad(
                "Missing, expired, or invalid authentication token.",
                "HIGH",
                "Refresh API/session credentials in Secrets or sign in again (never hardcode keys).",
                DiagnosticHealthState.FAILED
            )
            403 -> Quad(
                "Access forbidden due to IAM, App Check, or origin policy.",
                "HIGH",
                "Verify account permissions, CORS rules, or server allowlist configuration.",
                DiagnosticHealthState.FAILED
            )
            404 -> Quad(
                "Requested endpoint or deployment route does not exist on the target server.",
                "MEDIUM",
                "Deploy the updated backend route to this server or verify the configured base URL.",
                DiagnosticHealthState.DEGRADED
            )
            429 -> Quad(
                "Rate limit or API quota exhausted.",
                "MEDIUM",
                "Respect Retry-After cooldown and failover to backup engine or healthy server.",
                DiagnosticHealthState.DEGRADED
            )
            500, 502, 503, 504 -> Quad(
                "Upstream server crash, timeout, or bad gateway ($httpCode).",
                "HIGH",
                "Check server logs, retry with exponential backoff, and route to healthy failover node.",
                DiagnosticHealthState.FAILED
            )
            else -> Quad(
                safeError.ifBlank { "Connectivity or runtime error detected on $safeComponent." },
                if (httpCode == 0) "HIGH" else "MEDIUM",
                "Check network connectivity, server deployment status, and HTTPS health endpoint.",
                if (verified) DiagnosticHealthState.WORKING else DiagnosticHealthState.DEGRADED
            )
        }
        return ProblemReport8Step(
            problem = if (httpCode > 0) "[$safeComponent] HTTP $httpCode: ${safeError.ifBlank { "Request failed" }}" else "[$safeComponent] ${safeError.ifBlank { "Error detected" }}",
            possibleCause = cause,
            severity = severity,
            bestSolution = solution,
            diagnosticCheck = "Classified HTTP=${if (httpCode > 0) httpCode else "NETWORK"} with secrets redacted.",
            autoFixAttempt = autoFixAttempted,
            verification = if (verified) "Verified healthy on follow-up check." else "Pending live verification after fix/deploy.",
            finalStatus = finalStatus
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun runSelfDiagnostic(
        threeServerState: ThreeServerState,
        systemIntelligenceState: SystemIntelligenceState,
        learningState: MasterMindLearningState,
        stuckTasksCount: Int,
        recoveredTasksCount: Int,
        errorCount: Int,
        recentErrorSummary: String,
        micGranted: Boolean,
        cameraGranted: Boolean,
        notificationsGranted: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): SelfDiagnosticSnapshot {
        val onlineThreeCount = threeServerState.servers.count { it.health == ThreeServerHealth.ONLINE }
        val offlineThreeCount = threeServerState.servers.count { it.health == ThreeServerHealth.OFFLINE }
        val unknownThreeCount = threeServerState.servers.count {
            it.health == ThreeServerHealth.NOT_CHECKED || it.health == ThreeServerHealth.NOT_CONFIGURED
        }
        val sixOnlineCount = systemIntelligenceState.servers.count { it.status == ManagedServerStatus.ONLINE }

        val problems = mutableListOf<ProblemReport8Step>()
        threeServerState.servers.forEach { node ->
            if (node.health == ThreeServerHealth.OFFLINE || node.lastHttpCode >= 400) {
                problems += buildProblemReport8Step(
                    httpCode = node.lastHttpCode,
                    component = node.role.label,
                    rawError = node.lastError.ifBlank { "Server reported ${node.health.label}" },
                    autoFixAttempted = "Load balancer marked ${node.role.label} ineligible for routing until 2 consecutive healthy JSON probes."
                )
            }
        }
        systemIntelligenceState.recentDiagnoses.take(3).forEach { diag ->
            val parsedCode = Regex("\\d{3}").find(diag.errorCode)?.value?.toIntOrNull() ?: 0
            problems += buildProblemReport8Step(
                httpCode = parsedCode,
                component = diag.affectedComponent,
                rawError = diag.actualErrorMessage.ifBlank { diag.rootCause },
                autoFixAttempted = diag.repairAction.ifBlank { "Classified via EngineErrorAdvisor with safe retry guidance." }
            )
        }
        if (errorCount > 0 && recentErrorSummary.isNotBlank()) {
            problems += buildProblemReport8Step(
                httpCode = 0,
                component = "RuntimeErrorLog",
                rawError = recentErrorSummary,
                autoFixAttempted = "Captured in diagnostic log for owner review."
            )
        }

        val serverStatus = when {
            unknownThreeCount == threeServerState.servers.size && systemIntelligenceState.lastProbeAtMs == 0L ->
                DiagnosticHealthState.PENDING
            onlineThreeCount >= 2 || sixOnlineCount >= 2 -> DiagnosticHealthState.WORKING
            onlineThreeCount == 1 || sixOnlineCount == 1 -> DiagnosticHealthState.DEGRADED
            offlineThreeCount > 0 || systemIntelligenceState.lastProbeAtMs > 0L -> DiagnosticHealthState.FAILED
            else -> DiagnosticHealthState.PENDING
        }

        val apiStatus = when {
            systemIntelligenceState.lastProbeAtMs == 0L && unknownThreeCount == threeServerState.servers.size ->
                DiagnosticHealthState.PENDING
            systemIntelligenceState.servers.any { it.status == ManagedServerStatus.AUTH_ERROR } ->
                DiagnosticHealthState.FAILED
            serverStatus == DiagnosticHealthState.WORKING -> DiagnosticHealthState.WORKING
            serverStatus == DiagnosticHealthState.DEGRADED -> DiagnosticHealthState.DEGRADED
            else -> DiagnosticHealthState.FAILED
        }

        val engineCount = RaniEngineId.entries.size
        val creatorCount = CreatorAgentRole.entries.size
        val rows = listOf(
            SelfDiagnosticRow(
                area = "AI Brain",
                status = if (engineCount >= 23 && serverStatus != DiagnosticHealthState.FAILED) {
                    DiagnosticHealthState.WORKING
                } else {
                    DiagnosticHealthState.DEGRADED
                },
                detail = "Master Mind controller active; dual-identity routing (big_rani / chhoti_rani) enabled."
            ),
            SelfDiagnosticRow(
                area = "Engine Availability",
                status = if (engineCount >= 23) DiagnosticHealthState.WORKING else DiagnosticHealthState.DEGRADED,
                detail = "$engineCount RaniEngineId entries registered; remote registry discovered: ${systemIntelligenceState.remoteSharedEnginesCount}."
            ),
            SelfDiagnosticRow(
                area = "API Connectivity",
                status = apiStatus,
                detail = if (apiStatus == DiagnosticHealthState.PENDING) {
                    "Not yet probed in this session. Tap Check 3 Servers or Check 6 Servers."
                } else {
                    "Verified JSON probes: $onlineThreeCount/3 (3-server) and $sixOnlineCount/6 (6-server)."
                }
            ),
            SelfDiagnosticRow(
                area = "Server Health",
                status = serverStatus,
                detail = "Online=$onlineThreeCount, Offline=$offlineThreeCount, Unchecked=$unknownThreeCount (3-server pool)."
            ),
            SelfDiagnosticRow(
                area = "Memory Status",
                status = if (learningState.learningEnabled) DiagnosticHealthState.WORKING else DiagnosticHealthState.PENDING,
                detail = "Consent learning=${learningState.learningEnabled}, saved=${learningState.entries.size}, secretsBlocked=${learningState.blockedSensitiveAttempts}."
            ),
            SelfDiagnosticRow(
                area = "Voice System",
                status = if (micGranted) DiagnosticHealthState.WORKING else DiagnosticHealthState.PENDING,
                detail = "micPermission=$micGranted, cameraPermission=$cameraGranted, notifPermission=$notificationsGranted, voiceprint=NOT_BUNDLED."
            ),
            SelfDiagnosticRow(
                area = "Agent Status",
                status = if (creatorCount >= 6) DiagnosticHealthState.WORKING else DiagnosticHealthState.DEGRADED,
                detail = "$creatorCount Creator agent roles registered and preserved."
            ),
            SelfDiagnosticRow(
                area = "Task Execution",
                status = if (stuckTasksCount == 0) DiagnosticHealthState.WORKING else DiagnosticHealthState.DEGRADED,
                detail = "Stuck tasks=$stuckTasksCount, auto-recovered this run=$recoveredTasksCount."
            ),
            SelfDiagnosticRow(
                area = "Error Logs",
                status = when {
                    errorCount == 0 -> DiagnosticHealthState.WORKING
                    errorCount <= 3 -> DiagnosticHealthState.DEGRADED
                    else -> DiagnosticHealthState.FAILED
                },
                detail = if (errorCount == 0) "No active runtime errors recorded." else "$errorCount runtime error(s) recorded."
            )
        )

        val overall = when {
            rows.any { it.status == DiagnosticHealthState.FAILED } -> DiagnosticHealthState.FAILED
            rows.any { it.status == DiagnosticHealthState.DEGRADED } -> DiagnosticHealthState.DEGRADED
            rows.any { it.status == DiagnosticHealthState.PENDING } -> DiagnosticHealthState.PENDING
            else -> DiagnosticHealthState.WORKING
        }
        val workingCount = rows.count { it.status == DiagnosticHealthState.WORKING }
        val summary = "Self-check ${overall.label}: $workingCount/9 WORKING, " +
            "${rows.count { it.status == DiagnosticHealthState.DEGRADED }} DEGRADED, " +
            "${rows.count { it.status == DiagnosticHealthState.PENDING }} PENDING, " +
            "${rows.count { it.status == DiagnosticHealthState.FAILED }} FAILED."

        return SelfDiagnosticSnapshot(
            overall = overall,
            checkedAtMs = nowMs,
            rows = rows,
            problemReports = problems,
            summary = summary
        )
    }
}
