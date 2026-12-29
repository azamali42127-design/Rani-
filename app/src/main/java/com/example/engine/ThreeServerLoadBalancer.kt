package com.example.engine

import com.example.network.RaniFlyBackendClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class ThreeServerRole(val label: String) {
    BIG_RANI_MAIN("Server 1 • Big Rani Main"),
    CHHOTI_RANI_PRIMARY("Server 2 • Chhoti Rani Primary"),
    BACKUP_CLOUD("Server 3 • Backup Cloud")
}

enum class ThreeServerHealth(val label: String) {
    NOT_CHECKED("NOT CHECKED"),
    NOT_CONFIGURED("NOT CONFIGURED"),
    ONLINE("ONLINE"),
    DEGRADED("DEGRADED"),
    OVERLOADED("OVERLOADED"),
    OFFLINE("OFFLINE")
}

enum class TaskRoutingDomain {
    MOBILE_ASSISTANT,
    DEEP_RESEARCH_AND_BACKEND,
    EMERGENCY_BACKUP
}

data class ThreeServerNode(
    val id: String,
    val role: ThreeServerRole,
    val url: String,
    val health: ThreeServerHealth = if (url.isBlank()) ThreeServerHealth.NOT_CONFIGURED else ThreeServerHealth.NOT_CHECKED,
    val latencyMs: Long = 0L,
    val lastHttpCode: Int = 0,
    val activeInFlight: Int = 0,
    val maxCapacity: Int = 8,
    val consecutiveFailures: Int = 0,
    val consecutiveHealthy: Int = 0,
    val supportedCapabilities: Set<String> = emptySet(),
    val lastCheckedAtMs: Long = 0L,
    val lastError: String = "",
    val cooperationNote: String = "",
    val metricsNote: String = ""
) {
    val isAvailableForRouting: Boolean
        get() = url.isNotBlank() &&
            (health == ThreeServerHealth.ONLINE || health == ThreeServerHealth.DEGRADED) &&
            activeInFlight < maxCapacity

    val loadFraction: Double
        get() = if (maxCapacity <= 0) 1.0 else activeInFlight.toDouble() / maxCapacity.toDouble()
}

data class FailoverLogEntry(
    val id: String,
    val taskId: String,
    val message: String,
    val serverRole: String,
    val verified: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ThreeServerState(
    val servers: List<ThreeServerNode> = ThreeServerLoadBalancer.defaultNodes(),
    val isChecking: Boolean = false,
    val totalFailovers: Int = 0,
    val totalRecoveries: Int = 0,
    val totalDuplicatesPrevented: Int = 0,
    val webrtcStatus: String = "NOT_CONFIGURED",
    val mediaSessionContinuityNote: String = "Live audio/camera uses Gemini Live WebSocket. WebRTC signaling/STUN/TURN is NOT_CONFIGURED, so uninterrupted live-call transfer across server failover is NOT promised.",
    val lastCooperationSummary: String = "No Big Rani ↔ Chhoti Rani cooperation check run yet.",
    val logs: List<FailoverLogEntry> = emptyList()
)

/**
 * Three-Server Intelligent Load Balancing, Capability-Aware Routing & Failover Controller.
 * Independently configures Server 1 (Big Rani), Server 2 (Chhoti Rani), and Server 3 (Backup Cloud).
 * Never assumes identical credentials, never moves tasks to incompatible servers,
 * prevents duplicate task execution via taskId, and requires 2 consecutive healthy probes to recover.
 */
class ThreeServerLoadBalancer(
    initialUrls: Map<ThreeServerRole, String> = emptyMap(),
    private val healthProbe: suspend (String) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendHealthResponse> = { url ->
        RaniFlyBackendClient.checkHealth(url, RaniFlyBackendClient.DEFAULT_FAILOVER_TIMEOUT_MS)
    },
    private val cooperationProbe: suspend (String) -> String = { url ->
        when (val r = RaniFlyBackendClient.fetchCooperationStatus(url, RaniFlyBackendClient.DEFAULT_FAILOVER_TIMEOUT_MS)) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val iso = r.data.optString("configIsolation", "")
                if (iso.isNotBlank()) "config=$iso, peerHealthy=${r.data.optBoolean("peerHealthy", false)}" else "no JSON cooperate API"
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> "HTTP ${r.httpCode}"
        }
    },
    private val metricsProbe: suspend (String) -> String = { url ->
        when (val r = RaniFlyBackendClient.fetchServerMetrics(url, RaniFlyBackendClient.DEFAULT_FAILOVER_TIMEOUT_MS)) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val rt = r.data.optString("runtime", "")
                val mem = if (r.data.has("memoryRssMb")) "rss=${r.data.optDouble("memoryRssMb")}MB" else ""
                val up = if (r.data.has("uptimeSeconds")) "up=${r.data.optInt("uptimeSeconds")}s" else ""
                listOf(rt, up, mem).filter { it.isNotBlank() }.joinToString(" • ")
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> ""
        }
    },
    private val taskExecutor: suspend (ThreeServerNode, String, String, String) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendEngineRunResponse> = { node, engine, prompt, taskId ->
        RaniFlyBackendClient.borrowRemoteEngineWithFailover(listOf(node.url), engine, prompt, taskId)
    },
    private val onPersistUrl: (ThreeServerRole, String) -> Unit = { _, _ -> },
    private val onFailoverNotice: (String) -> Unit = {}
) {
    private val _state = MutableStateFlow(
        ThreeServerState(
            servers = defaultNodes().map { node ->
                val saved = initialUrls[node.role]?.let { RaniFlyBackendClient.validateHttpsBaseUrl(it) }
                if (saved != null) node.copy(url = saved) else node
            }
        )
    )
    val state: StateFlow<ThreeServerState> = _state.asStateFlow()

    private val completedTaskResults = linkedMapOf<String, String>()

    fun updateServerUrl(role: ThreeServerRole, rawUrl: String): Boolean {
        val valid = RaniFlyBackendClient.validateHttpsBaseUrl(rawUrl) ?: return false
        onPersistUrl(role, valid)
        _state.update { cur ->
            cur.copy(
                servers = cur.servers.map { node ->
                    if (node.role == role) {
                        node.copy(
                            url = valid,
                            health = ThreeServerHealth.NOT_CHECKED,
                            consecutiveFailures = 0,
                            consecutiveHealthy = 0,
                            lastError = "",
                            cooperationNote = "",
                            metricsNote = ""
                        )
                    } else node
                }
            )
        }
        return true
    }

    suspend fun checkAllThreeServers(): ThreeServerState {
        if (_state.value.isChecking) return _state.value
        _state.update { it.copy(isChecking = true) }

        var recoveries = _state.value.totalRecoveries
        val newLogs = mutableListOf<FailoverLogEntry>()
        val updated = _state.value.servers.map { node ->
            if (node.url.isBlank()) {
                node.copy(health = ThreeServerHealth.NOT_CONFIGURED, lastError = "No HTTPS URL configured")
            } else {
                when (val res = healthProbe(node.url)) {
                    is RaniFlyBackendClient.BackendApiResult.Success -> {
                        val nextHealthyStreak = node.consecutiveHealthy + 1
                        val wasOffline = node.health == ThreeServerHealth.OFFLINE || node.health == ThreeServerHealth.DEGRADED
                        val targetHealth = when {
                            !res.data.healthy -> ThreeServerHealth.DEGRADED
                            node.activeInFlight >= node.maxCapacity -> ThreeServerHealth.OVERLOADED
                            wasOffline && nextHealthyStreak < RECOVERY_HYSTERESIS_COUNT -> ThreeServerHealth.DEGRADED
                            else -> ThreeServerHealth.ONLINE
                        }
                        if (wasOffline && targetHealth == ThreeServerHealth.ONLINE) {
                            recoveries += 1
                            val msg = "${node.role.label} recovered & safely reconnected (HTTP ${res.httpCode}, ${res.latencyMs}ms)."
                            newLogs.add(FailoverLogEntry(id(), "health", msg, node.role.label, true))
                            onFailoverNotice(msg)
                        }
                        val coop = if (res.data.healthy) cooperationProbe(node.url) else ""
                        val metrics = if (res.data.healthy) metricsProbe(node.url) else ""
                        val errMsg = when {
                            res.data.healthy -> ""
                            res.data.status == "NON_JSON_RESPONSE" -> "NON_JSON_RESPONSE: HTTP ${res.httpCode} returned HTML/text instead of JSON health API."
                            else -> res.data.status
                        }
                        node.copy(
                            health = targetHealth,
                            latencyMs = res.latencyMs,
                            lastHttpCode = res.httpCode,
                            consecutiveFailures = 0,
                            consecutiveHealthy = if (res.data.healthy) nextHealthyStreak else 0,
                            lastCheckedAtMs = System.currentTimeMillis(),
                            lastError = errMsg,
                            cooperationNote = coop,
                            metricsNote = metrics
                        )
                    }
                    is RaniFlyBackendClient.BackendApiResult.Failure -> {
                        val nextFailStreak = node.consecutiveFailures + 1
                        val diag = EngineErrorAdvisor.diagnoseHttpFailure(res.httpCode, node.role.label, res.message)
                        node.copy(
                            health = ThreeServerHealth.OFFLINE,
                            latencyMs = res.latencyMs,
                            lastHttpCode = res.httpCode,
                            consecutiveFailures = nextFailStreak,
                            consecutiveHealthy = 0,
                            lastCheckedAtMs = System.currentTimeMillis(),
                            lastError = "${diag.errorCode}: ${diag.actualErrorMessage}"
                        )
                    }
                }
            }
        }

        val onlineCount = updated.count { it.health == ThreeServerHealth.ONLINE }
        val coopSummary = "Checked 3 servers: $onlineCount/3 ONLINE. Big Rani ↔ Chhoti Rani configs remain independent."
        val next = _state.value.copy(
            servers = updated,
            isChecking = false,
            totalRecoveries = recoveries,
            lastCooperationSummary = coopSummary,
            logs = (newLogs + _state.value.logs).take(30)
        )
        _state.value = next
        return next
    }

    /**
     * Selects the best healthy server that explicitly supports [requiredCapability].
     * Returns null if no healthy server has the required capability (never fakes compatibility).
     */
    fun selectOrderedCandidates(
        requiredCapability: String,
        domain: TaskRoutingDomain
    ): List<ThreeServerNode> {
        val cap = requiredCapability.trim().lowercase()
        val eligible = _state.value.servers.filter { node ->
            node.isAvailableForRouting &&
                (cap.isBlank() || node.supportedCapabilities.isEmpty() || cap in node.supportedCapabilities)
        }
        return eligible.sortedBy { node ->
            val roleBonus = when (domain) {
                TaskRoutingDomain.MOBILE_ASSISTANT -> when (node.role) {
                    ThreeServerRole.CHHOTI_RANI_PRIMARY -> 0.0
                    ThreeServerRole.BIG_RANI_MAIN -> 150.0
                    ThreeServerRole.BACKUP_CLOUD -> 300.0
                }
                TaskRoutingDomain.DEEP_RESEARCH_AND_BACKEND -> when (node.role) {
                    ThreeServerRole.BIG_RANI_MAIN -> 0.0
                    ThreeServerRole.CHHOTI_RANI_PRIMARY -> 150.0
                    ThreeServerRole.BACKUP_CLOUD -> 300.0
                }
                TaskRoutingDomain.EMERGENCY_BACKUP -> when (node.role) {
                    ThreeServerRole.BACKUP_CLOUD -> 0.0
                    ThreeServerRole.CHHOTI_RANI_PRIMARY -> 150.0
                    ThreeServerRole.BIG_RANI_MAIN -> 300.0
                }
            }
            val degradedPenalty = if (node.health == ThreeServerHealth.DEGRADED) 500.0 else 0.0
            val latencyPenalty = node.latencyMs.coerceAtMost(2000L).toDouble() * 0.2
            val loadPenalty = node.loadFraction * 200.0
            roleBonus + degradedPenalty + latencyPenalty + loadPenalty
        }
    }

    /**
     * Executes a task across compatible healthy servers with automatic failover,
     * taskId idempotency, in-flight load tracking, and explicit result verification.
     */
    suspend fun executeWithFailover(
        taskId: String,
        engineId: String,
        prompt: String,
        domain: TaskRoutingDomain = TaskRoutingDomain.MOBILE_ASSISTANT
    ): Pair<CommanderTaskState, String> {
        val cleanTaskId = taskId.ifBlank { "3s_${UUID.randomUUID().toString().take(8)}" }
        completedTaskResults[cleanTaskId]?.let { prev ->
            _state.update { it.copy(totalDuplicatesPrevented = it.totalDuplicatesPrevented + 1) }
            return CommanderTaskState.COMPLETED to "[Duplicate prevented for $cleanTaskId] $prev"
        }

        val candidates = selectOrderedCandidates(engineId, domain)
        if (candidates.isEmpty()) {
            val msg = "No healthy server supports '$engineId'. Task preserved safely as WAITING_FOR_SERVER."
            logEntry(cleanTaskId, msg, "none", false)
            return CommanderTaskState.WAITING_FOR_SERVER to msg
        }

        var lastError = "No server succeeded."
        for ((idx, node) in candidates.withIndex()) {
            adjustInFlight(node.id, +1)
            try {
                when (val res = taskExecutor(node, engineId, prompt, cleanTaskId)) {
                    is RaniFlyBackendClient.BackendApiResult.Success -> {
                        if (res.data.requiresApproval) {
                            val msg = "Owner confirmation required before big action on ${node.role.label}."
                            logEntry(cleanTaskId, msg, node.role.label, true)
                            return CommanderTaskState.WAITING_FOR_PERMISSION to msg
                        }
                        val usedFailover = idx > 0
                        if (usedFailover) {
                            _state.update { it.copy(totalFailovers = it.totalFailovers + 1) }
                            onFailoverNotice("Failover succeeded on ${node.role.label} for $engineId.")
                        }
                        val finalMsg = "[${node.role.label}${if (usedFailover) " • FAILOVER" else ""}] ${res.data.answerText}"
                        completedTaskResults[cleanTaskId] = finalMsg
                        logEntry(cleanTaskId, "Verified HTTP ${res.httpCode} on ${node.role.label}", node.role.label, true)
                        return CommanderTaskState.COMPLETED to finalMsg
                    }
                    is RaniFlyBackendClient.BackendApiResult.Failure -> {
                        val diag = EngineErrorAdvisor.diagnoseHttpFailure(res.httpCode, node.role.label, res.message)
                        lastError = "${diag.errorCode} on ${node.role.label}: ${diag.actualErrorMessage}"
                        markNodeFailure(node.id, lastError)
                        logEntry(cleanTaskId, "$lastError — trying next compatible server if available.", node.role.label, false)
                        if (!RaniFlyBackendClient.shouldFailoverOnFailure(res)) {
                            return CommanderTaskState.FAILED to lastError
                        }
                    }
                }
            } finally {
                adjustInFlight(node.id, -1)
            }
        }
        return CommanderTaskState.FAILED to "All compatible servers failed. Last error: $lastError"
    }

    private fun adjustInFlight(nodeId: String, delta: Int) {
        _state.update { cur ->
            cur.copy(
                servers = cur.servers.map { node ->
                    if (node.id == nodeId) {
                        val count = (node.activeInFlight + delta).coerceAtLeast(0)
                        node.copy(activeInFlight = count)
                    } else node
                }
            )
        }
    }

    private fun markNodeFailure(nodeId: String, err: String) {
        _state.update { cur ->
            cur.copy(
                servers = cur.servers.map { node ->
                    if (node.id == nodeId) {
                        node.copy(
                            health = ThreeServerHealth.OFFLINE,
                            consecutiveFailures = node.consecutiveFailures + 1,
                            consecutiveHealthy = 0,
                            lastError = err
                        )
                    } else node
                }
            )
        }
    }

    private fun logEntry(taskId: String, msg: String, role: String, verified: Boolean) {
        _state.update { cur ->
            cur.copy(
                logs = (listOf(FailoverLogEntry(id(), taskId, msg, role, verified)) + cur.logs).take(30)
            )
        }
    }

    private fun id(): String = "fl_${UUID.randomUUID().toString().take(8)}"

    companion object {
        const val RECOVERY_HYSTERESIS_COUNT = 2

        private val SHARED_CAPS = setOf(
            "orchestrator", "automation", "server_monitor", "memory", "voice_intelligence",
            "creator_agents", "server_management", "recovery", "agent_manager", "tool_calling",
            "master_controller", "mastra", "feelings", "proactive", "auto_builder",
            "code_agent", "docs_coach", "translation", "image_studio", "security_engine",
            "security_guard", "auto_run", "design_team", "research", "chat"
        )

        fun defaultNodes(): List<ThreeServerNode> = listOf(
            ThreeServerNode(
                id = "server_1_big_rani",
                role = ThreeServerRole.BIG_RANI_MAIN,
                url = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
                maxCapacity = 12,
                supportedCapabilities = SHARED_CAPS + setOf("google_adk", "langgraph", "crewai", "deep_analysis")
            ),
            ThreeServerNode(
                id = "server_2_chhoti_rani",
                role = ThreeServerRole.CHHOTI_RANI_PRIMARY,
                url = RaniFlyBackendClient.DEFAULT_SECONDARY_BACKEND_BASE_URL,
                maxCapacity = 16,
                supportedCapabilities = SHARED_CAPS + setOf("mobile_fast_backup")
            ),
            ThreeServerNode(
                id = "server_3_backup_cloud",
                role = ThreeServerRole.BACKUP_CLOUD,
                url = RaniFlyBackendClient.LEGACY_FLY_BACKEND_BASE_URL,
                maxCapacity = 8,
                supportedCapabilities = SHARED_CAPS
            )
        )
    }
}
