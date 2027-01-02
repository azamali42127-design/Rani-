package com.example.engine

import com.example.ai.RaniGeminiRepository
import com.example.network.RaniFlyBackendClient
import com.example.service.RaniLiveStreamManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

/**
 * Engine 9: Server Management Engine
 * - Manages primary & fallback Gemini AI text/live server models in real time
 * - Configures & validates the HTTPS Fly.io backend API (default: https://muhammad-azam.fly.dev)
 * - Probes multiple AI, Firebase, and backend endpoints with real TCP + HTTPS /api/health diagnostics
 * - Controls live WebSocket session resumption tokens, failover mode, and force reconnect
 */
class ServerManagementEngine(
    private val gemini: RaniGeminiRepository,
    private val liveStreamManager: RaniLiveStreamManager,
    private val orchestrator: RaniOrchestratorEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ServerManagementState())
    val state: StateFlow<ServerManagementState> = _state.asStateFlow()

    val availableTextModels = listOf(
        "gemini-3.5-flash-lite",
        "gemini-4-hydrogen",
        "gemini-3.8-flash"
    )

    @Volatile
    var availableLiveModels: List<String> = listOf(
        "gemini-3.1-flash-live-preview",
        "gemini-4-live",
        "gemini-3.8-live"
    )
        private set

    fun applyDiscoveredLiveModels(models: List<String>, primary: String? = null, backup: String? = null) {
        val merged = (models + listOfNotNull(primary, backup) + com.example.network.LiveNetworkConfig.VERIFIED_LIVE_AUDIO_MODELS)
            .map { com.example.network.LiveNetworkConfig.sanitizeModelId(it) }
            .filter { it.isNotBlank() && com.example.network.LiveNetworkConfig.isAudioCapableLiveModel(it) }
            .distinct()
        if (merged.isNotEmpty()) {
            availableLiveModels = merged
        }
        val current = _state.value
        _state.value = current.copy(
            activeLiveModel = primary?.takeIf { it.isNotBlank() } ?: current.activeLiveModel,
            fallbackLiveModel = backup?.takeIf { it.isNotBlank() } ?: current.fallbackLiveModel
        )
    }

    fun selectBackupLiveModel(modelName: String) {
        val clean = com.example.network.LiveNetworkConfig.sanitizeModelId(modelName)
        val safeBackup = com.example.network.LiveNetworkConfig.coerceLiveAudioModel(
            clean,
            com.example.network.LiveNetworkConfig.SECONDARY_LIVE_AUDIO_MODEL
        )
        val current = _state.value
        val updated = current.copy(
            fallbackLiveModel = safeBackup,
            lastActionNote = "Backup Live Voice model set to $safeBackup"
        )
        _state.value = updated
        liveStreamManager.updateLiveModelRouting(updated.activeLiveModel, updated.fallbackLiveModel, updated.forceFallbackMode)
    }

    fun refreshLiveModelsFromGoogle(onDone: (String) -> Unit = {}) {
        scope.launch {
            val result = liveStreamManager.refreshLiveModelsCatalog(forceUserSelection = false)
            applyDiscoveredLiveModels(result.candidates, result.primaryModel, result.backupModel)
            _state.value = _state.value.copy(
                activeLiveModel = result.primaryModel,
                fallbackLiveModel = result.backupModel,
                lastActionNote = result.statusMessage
            )
            onDone(result.statusMessage)
        }
    }

    private val defaultTargets = listOf(
        Triple("Gemini AI API", "generativelanguage.googleapis.com", 443),
        Triple("Firebase Cloud API", "firebase.googleapis.com", 443),
        Triple("Google Search Grounding", "www.google.com", 443)
    )

    fun refreshTokenStatus() {
        val hasToken = liveStreamManager.hasSessionResumptionToken()
        if (_state.value.hasSessionResumptionToken != hasToken) {
            _state.value = _state.value.copy(hasSessionResumptionToken = hasToken)
        }
    }

    fun updateBackendConfig(
        rawBaseUrl: String,
        timeoutMs: Int,
        autoHealthCheckEnabled: Boolean,
        rawSecondaryBaseUrl: String = _state.value.secondaryBaseUrl
    ): Pair<Boolean, String> {
        val validUrl = RaniFlyBackendClient.validateHttpsBaseUrl(rawBaseUrl)
            ?: return false to "Invalid primary URL. Please enter a public https:// address."
        val trimmedSec = rawSecondaryBaseUrl.trim()
        val validSecondary = if (trimmedSec.isEmpty()) {
            ""
        } else {
            RaniFlyBackendClient.validateHttpsBaseUrl(trimmedSec)
                ?: return false to "Invalid backup server URL. Please enter a public https:// address."
        }
        val safeTimeout = RaniFlyBackendClient.clampTimeoutMs(timeoutMs)
        _state.value = _state.value.copy(
            backendBaseUrl = validUrl,
            secondaryBaseUrl = validSecondary,
            requestTimeoutMs = safeTimeout,
            autoHealthCheckEnabled = autoHealthCheckEnabled,
            failoverStatusNote = if (validSecondary.isNotBlank()) {
                "Auto-failover ready: ${validUrl.removePrefix("https://")} ↔ ${validSecondary.removePrefix("https://")}"
            } else {
                "Primary server active (add backup URL for auto-failover)"
            },
            lastActionNote = "Saved: ${validUrl.removePrefix("https://")}" +
                (if (validSecondary.isNotBlank()) " + backup" else "") +
                " (${safeTimeout / 1000}s)"
        )
        return true to validUrl
    }

    fun setTokenRouteStatus(status: String) {
        _state.value = _state.value.copy(
            tokenRouteStatus = status,
            lastActionNote = status
        )
    }

    fun recordImageModelRoute(
        modelId: String,
        succeeded: Boolean,
        latencyMs: Long,
        note: String
    ) {
        val statusText = if (succeeded) {
            "Image model $modelId ready (${latencyMs} ms)"
        } else {
            "Image model $modelId issue: $note"
        }
        _state.value = _state.value.copy(lastActionNote = statusText)
        orchestrator.recordDelegation(
            targetEngine = RaniEngineId.SERVER_MANAGEMENT,
            instruction = "generate_or_edit_image via $modelId",
            outcomeSummary = statusText,
            succeeded = succeeded
        )
    }

    fun runRemoteEngineTask(
        engine: String,
        prompt: String,
        actionType: String = "",
        onAnswerReady: (String) -> Unit = {}
    ) {
        scope.launch {
            val current = _state.value
            val preferSecondary = current.activeBackendRole == "secondary"
            when (val res = RaniFlyBackendClient.runEngineTaskWithFailover(
                primaryBaseUrl = current.backendBaseUrl,
                secondaryBaseUrl = current.secondaryBaseUrl,
                preferSecondary = preferSecondary,
                engine = engine,
                prompt = prompt,
                actionType = actionType,
                timeoutMs = current.requestTimeoutMs
            )) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val data = res.data
                    val servedRole = if (
                        current.secondaryBaseUrl.isNotBlank() &&
                        data.servedByBaseUrl.equals(current.secondaryBaseUrl, ignoreCase = true)
                    ) {
                        "secondary"
                    } else {
                        "primary"
                    }
                    val switchedNote = if (data.usedFailover) {
                        "Auto-switched to $servedRole server (${data.servedByBaseUrl.removePrefix("https://")})"
                    } else {
                        "Served by $servedRole server (${data.servedByBaseUrl.removePrefix("https://")})"
                    }
                    _state.value = _state.value.copy(
                        activeBackendRole = servedRole,
                        backendLatencyMs = res.latencyMs,
                        healthHttpCode = res.httpCode,
                        failoverStatusNote = switchedNote,
                        serverMonitorState = if (engine.equals("server_monitor", true)) "sleeping" else _state.value.serverMonitorState,
                        lastEngineRunAnswer = data.answerText,
                        pendingRemoteApprovalId = if (data.requiresApproval) data.approvalId else "",
                        pendingRemoteApprovalAction = if (data.requiresApproval) data.approvalActionType else "",
                        lastActionNote = "${data.engineUsed} ran & returned to sleep (${res.latencyMs} ms)"
                    )
                    onAnswerReady(data.answerText)
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    val msg = "Both servers unreachable or returned error: ${res.message}"
                    _state.value = _state.value.copy(
                        lastEngineRunAnswer = msg,
                        lastActionNote = res.message
                    )
                    onAnswerReady(msg)
                }
            }
        }
    }

    fun testRemoteServerMonitor(onAnswerReady: (String) -> Unit = {}) {
        runRemoteEngineTask(
            engine = "server_monitor",
            prompt = "On-demand server monitor test",
            onAnswerReady = onAnswerReady
        )
    }

    fun confirmRemoteBigAction(confirmed: Boolean, onAnswerReady: (String) -> Unit = {}) {
        val current = _state.value
        val approvalId = current.pendingRemoteApprovalId
        if (approvalId.isBlank()) return
        val targetBase = if (current.activeBackendRole == "secondary" && current.secondaryBaseUrl.isNotBlank()) {
            current.secondaryBaseUrl
        } else {
            current.backendBaseUrl
        }
        scope.launch {
            when (val res = RaniFlyBackendClient.approvePendingAction(
                baseUrl = targetBase,
                approvalId = approvalId,
                confirmed = confirmed,
                timeoutMs = current.requestTimeoutMs
            )) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    _state.value = _state.value.copy(
                        pendingRemoteApprovalId = "",
                        pendingRemoteApprovalAction = "",
                        lastEngineRunAnswer = res.data,
                        lastActionNote = res.data
                    )
                    onAnswerReady(res.data)
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    _state.value = _state.value.copy(
                        pendingRemoteApprovalId = "",
                        pendingRemoteApprovalAction = "",
                        lastEngineRunAnswer = res.message,
                        lastActionNote = res.message
                    )
                    onAnswerReady(res.message)
                }
            }
        }
    }

    fun selectPrimaryTextModel(modelName: String) {
        val clean = com.example.network.LiveNetworkConfig.sanitizeModelId(modelName)
        val safeTextModel = if (clean.isBlank() || com.example.network.LiveNetworkConfig.isAudioCapableLiveModel(clean)) {
            com.example.network.LiveNetworkConfig.DEFAULT_TEXT_CHAT_MODEL
        } else {
            clean
        }
        val current = _state.value
        val note = if (safeTextModel != clean && clean.isNotBlank()) {
            "Live-only model '$clean' kept for voice calls; text chat stays on $safeTextModel"
        } else {
            "Primary AI Server text model set to $safeTextModel"
        }
        val updated = current.copy(
            activeTextModel = safeTextModel,
            lastActionNote = note
        )
        _state.value = updated
        gemini.updateServerModelRouting(updated.activeTextModel, updated.fallbackTextModel, updated.forceFallbackMode)
    }

    fun selectPrimaryLiveModel(modelName: String) {
        val clean = com.example.network.LiveNetworkConfig.sanitizeModelId(modelName)
        val safeLiveModel = com.example.network.LiveNetworkConfig.coerceLiveAudioModel(clean)
        val current = _state.value
        val note = if (safeLiveModel != clean && clean.isNotBlank()) {
            "Text model '$clean' cannot do Live Audio; live voice kept on $safeLiveModel"
        } else {
            "Live Voice server model set to $safeLiveModel"
        }
        val updated = current.copy(
            activeLiveModel = safeLiveModel,
            lastActionNote = note
        )
        _state.value = updated
        liveStreamManager.updateLiveModelRouting(updated.activeLiveModel, updated.fallbackLiveModel, updated.forceFallbackMode)
    }

    fun setForceFallbackMode(enabled: Boolean) {
        val current = _state.value
        val updated = current.copy(
            forceFallbackMode = enabled,
            lastActionNote = if (enabled) {
                "Failover active -> routing via ${current.fallbackTextModel} & ${current.fallbackLiveModel}"
            } else {
                "Primary server routing restored -> ${current.activeTextModel}"
            }
        )
        _state.value = updated
        gemini.updateServerModelRouting(updated.activeTextModel, updated.fallbackTextModel, enabled)
        liveStreamManager.updateLiveModelRouting(updated.activeLiveModel, updated.fallbackLiveModel, enabled)
    }

    fun resetSessionResumption() {
        liveStreamManager.resetSessionResumptionToken()
        _state.value = _state.value.copy(
            hasSessionResumptionToken = false,
            lastActionNote = "Cleared WebSocket session resumption token."
        )
    }

    fun reconnectLiveServer() {
        liveStreamManager.autoReconnect("Server Management manual reconnect")
        _state.value = _state.value.copy(lastActionNote = "Triggered Live Server reconnect.")
    }

    fun syncConfigWithBackend(jwtToken: String?) {
        scope.launch {
            val current = _state.value
            _state.value = current.copy(isSyncingConfig = true)
            val payload = RaniFlyBackendClient.BackendServerConfig(
                activeTextModel = current.activeTextModel,
                activeLiveModel = current.activeLiveModel,
                requestTimeoutMs = current.requestTimeoutMs,
                autoHealthCheckEnabled = current.autoHealthCheckEnabled,
                autoFailoverEnabled = !current.forceFallbackMode,
                secondaryBaseUrl = current.secondaryBaseUrl,
                notes = "Synced from Rani AI Android Server Management Control"
            )
            val targetBase = if (current.activeBackendRole == "secondary" && current.secondaryBaseUrl.isNotBlank()) {
                current.secondaryBaseUrl
            } else {
                current.backendBaseUrl
            }
            when (val res = RaniFlyBackendClient.updateServerConfig(
                baseUrl = targetBase,
                jwtToken = jwtToken,
                config = payload,
                timeoutMs = current.requestTimeoutMs
            )) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    _state.value = _state.value.copy(
                        isSyncingConfig = false,
                        backendLatencyMs = res.latencyMs,
                        healthHttpCode = res.httpCode,
                        lastActionNote = "Synced config with backend (${res.latencyMs} ms, HTTP ${res.httpCode})"
                    )
                    orchestrator.recordDelegation(
                        targetEngine = RaniEngineId.SERVER_MANAGEMENT,
                        instruction = "Sync config with $targetBase",
                        outcomeSummary = "HTTP ${res.httpCode} (${res.latencyMs} ms)",
                        succeeded = true
                    )
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSyncingConfig = false,
                        healthHttpCode = res.httpCode,
                        backendLatencyMs = res.latencyMs,
                        lastActionNote = "Config sync failed: ${res.message}"
                    )
                    orchestrator.recordDelegation(
                        targetEngine = RaniEngineId.SERVER_MANAGEMENT,
                        instruction = "Sync config with $targetBase",
                        outcomeSummary = res.message,
                        succeeded = false
                    )
                }
            }
        }
    }

    fun probeAllServers(customHost: String = "") {
        scope.launch {
            val current = _state.value
            _state.value = current.copy(isProbing = true)
            val backendHost = runCatching { URI(current.backendBaseUrl).host }.getOrNull().orEmpty()
                .ifBlank { "muhammad-azam-production.up.railway.app" }
            val secondaryHost = runCatching {
                if (current.secondaryBaseUrl.isNotBlank()) URI(current.secondaryBaseUrl).host else null
            }.getOrNull().orEmpty()

            val targets = buildList {
                add(Triple("Bari Rani (Railway)", backendHost, 443))
                if (secondaryHost.isNotBlank()) {
                    add(Triple("Backup Server (Fly.io)", secondaryHost, 443))
                }
                addAll(defaultTargets)
                val cleanCustom = customHost.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
                if (cleanCustom.isNotBlank() &&
                    !cleanCustom.equals(backendHost, ignoreCase = true) &&
                    !cleanCustom.equals(secondaryHost, ignoreCase = true)
                ) {
                    add(Triple("Custom Endpoint", cleanCustom, 443))
                }
            }

            // Probe primary HTTPS /api/health, and auto-failover to secondary (or back) if quota exhausted or unreachable
            val primaryHealth = RaniFlyBackendClient.checkHealth(
                baseUrl = current.backendBaseUrl,
                timeoutMs = current.requestTimeoutMs
            )
            var activeRole = "primary"
            var failoverNote = "Primary server active"
            var chosenHealth = primaryHealth

            val primaryNeedsFailover = when (primaryHealth) {
                is RaniFlyBackendClient.BackendApiResult.Failure ->
                    RaniFlyBackendClient.shouldFailoverOnFailure(primaryHealth)
                is RaniFlyBackendClient.BackendApiResult.Success ->
                    primaryHealth.data.quotaExhausted || !primaryHealth.data.healthy
            }

            var secondaryHealth: RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendHealthResponse>? = null
            if (current.secondaryBaseUrl.isNotBlank()) {
                if (primaryNeedsFailover || current.activeBackendRole == "secondary") {
                    secondaryHealth = RaniFlyBackendClient.checkHealth(
                        baseUrl = current.secondaryBaseUrl,
                        timeoutMs = current.requestTimeoutMs
                    )
                    val secondaryHealthy = secondaryHealth is RaniFlyBackendClient.BackendApiResult.Success &&
                        secondaryHealth.data.healthy && !secondaryHealth.data.quotaExhausted
                    if (secondaryHealthy && primaryNeedsFailover) {
                        activeRole = "secondary"
                        chosenHealth = secondaryHealth
                        failoverNote = "Switched to backup server (primary out of free usage or unreachable)"
                    } else if (!secondaryHealthy && !primaryNeedsFailover) {
                        activeRole = "primary"
                        chosenHealth = primaryHealth
                        failoverNote = "Switched back to primary server (backup out of free usage or unreachable)"
                    }
                }
            }

            val (healthLabel, healthCode, backendLatency, backendVer) = when (chosenHealth) {
                is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val h = chosenHealth.data
                    Quad(
                        if (h.healthy) "Healthy (${h.status})" else "Degraded (${h.status})",
                        h.httpCode,
                        h.latencyMs,
                        h.version
                    )
                }
                is RaniFlyBackendClient.BackendApiResult.Failure -> {
                    Quad(chosenHealth.message, chosenHealth.httpCode, chosenHealth.latencyMs, "")
                }
            }
            val usagePct = (chosenHealth as? RaniFlyBackendClient.BackendApiResult.Success)?.data?.freeUsageRemainingPct ?: 100.0
            val quotaOut = (chosenHealth as? RaniFlyBackendClient.BackendApiResult.Success)?.data?.quotaExhausted ?: false
            val monitorState = (chosenHealth as? RaniFlyBackendClient.BackendApiResult.Success)?.data?.serverMonitorState ?: "sleeping"
            val sleepingCount = (chosenHealth as? RaniFlyBackendClient.BackendApiResult.Success)?.data?.sleepingEnginesCount ?: 20

            val results = targets.map { (label, host, port) ->
                when {
                    label == "Bari Rani (Railway)" -> {
                        when (primaryHealth) {
                            is RaniFlyBackendClient.BackendApiResult.Success -> ServerEndpointProbe(
                                label = label,
                                host = host,
                                port = port,
                                reachable = primaryHealth.data.healthy,
                                latencyMs = primaryHealth.latencyMs,
                                note = "HTTPS HTTP ${primaryHealth.httpCode} (${primaryHealth.latencyMs} ms) • ${primaryHealth.data.freeUsageRemainingPct}% free",
                                checkedAtMs = System.currentTimeMillis()
                            )
                            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                                val tcp = probeTcpEndpoint(label, host, port, timeoutMs = 3_500)
                                if (tcp.reachable) tcp.copy(note = "TCP ${tcp.latencyMs} ms • /api/health: ${primaryHealth.message}")
                                else tcp.copy(note = primaryHealth.message)
                            }
                        }
                    }
                    label == "Backup Server (Fly.io)" && secondaryHealth != null -> {
                        when (val sh = secondaryHealth) {
                            is RaniFlyBackendClient.BackendApiResult.Success -> ServerEndpointProbe(
                                label = label,
                                host = host,
                                port = port,
                                reachable = sh.data.healthy,
                                latencyMs = sh.latencyMs,
                                note = "HTTPS HTTP ${sh.httpCode} (${sh.latencyMs} ms) • ${sh.data.freeUsageRemainingPct}% free",
                                checkedAtMs = System.currentTimeMillis()
                            )
                            is RaniFlyBackendClient.BackendApiResult.Failure -> probeTcpEndpoint(label, host, port, timeoutMs = 3_500)
                        }
                    }
                    else -> probeTcpEndpoint(label, host, port, timeoutMs = 3_500)
                }
            }
            val onlineCount = results.count { it.reachable }
            val note = "$onlineCount/${results.size} servers online • Active: $activeRole • Monitor: $monitorState"
            _state.value = _state.value.copy(
                endpoints = results,
                isProbing = false,
                activeBackendRole = activeRole,
                freeUsageRemainingPct = usagePct,
                quotaExhausted = quotaOut,
                failoverStatusNote = failoverNote,
                serverMonitorState = monitorState,
                sleepingEnginesCount = sleepingCount,
                healthStatusLabel = healthLabel,
                healthHttpCode = healthCode,
                backendLatencyMs = backendLatency,
                backendVersion = backendVer,
                hasSessionResumptionToken = liveStreamManager.hasSessionResumptionToken(),
                lastActionNote = note,
                lastProbeAtMs = System.currentTimeMillis()
            )
            orchestrator.recordDelegation(
                targetEngine = RaniEngineId.SERVER_MANAGEMENT,
                instruction = "Probe ${results.size} server endpoints + /api/health + failover",
                outcomeSummary = note,
                succeeded = onlineCount > 0
            )
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private suspend fun probeTcpEndpoint(
        label: String,
        host: String,
        port: Int,
        timeoutMs: Int
    ): ServerEndpointProbe =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val startNs = System.nanoTime()
            return@withContext try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(host, port), timeoutMs)
                }
                val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                ServerEndpointProbe(
                    label = label,
                    host = host,
                    port = port,
                    reachable = true,
                    latencyMs = ms,
                    note = if (ms > 1_800L) "High latency (${ms} ms)" else "Healthy (${ms} ms)",
                    checkedAtMs = now
                )
            } catch (e: Exception) {
                ServerEndpointProbe(
                    label = label,
                    host = host,
                    port = port,
                    reachable = false,
                    latencyMs = 0L,
                    note = e.localizedMessage ?: "Unreachable",
                    checkedAtMs = now
                )
            }
        }

    fun release() {
        scope.cancel()
    }
}


