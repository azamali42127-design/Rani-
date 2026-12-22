package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.example.ai.AiUiState
import com.example.ai.QuotaCooldownState
import com.example.data.MonitorIncidentEntity
import com.example.data.RaniRepository
import com.example.network.RaniNetworkMonitor
import com.example.service.LiveStreamState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

private const val TAG = "BackgroundMonitor"
private const val MONITOR_HOST = "generativelanguage.googleapis.com"
private const val MONITOR_PORT = 443

data class EngineTelemetryInput(
    val liveStreamState: LiveStreamState,
    val activeLiveModel: String,
    val reconnectAttempts: Int,
    val quotaCooldown: QuotaCooldownState?,
    val memoriesCount: Int,
    val recentMessagesCount: Int,
    val activeAutomationCount: Int,
    val failedAutomationCount: Int,
    val scheduledAutomationCount: Int,
    val imageStudioState: AiUiState,
    val docsCoachState: AiUiState,
    val wakeWordEnabled: Boolean = true,
    val wakeStandbyActive: Boolean = false,
    val wakeTriggerCount: Int = 0,
    val isPipelineRunning: Boolean = false,
    val agentPipelineStage: String = "Ready",
    val batteryPercent: Int = 100,
    val forceFallbackServer: Boolean = false,
    val autoRecoveryEnabled: Boolean = true,
    val totalHealsSucceeded: Int = 0,
    val managedAgentsActive: Int = 12,
    val managedAgentsTotal: Int = 12,
    val toolsTotalCalls: Int = 0,
    val toolsTotalFailures: Int = 0,
    val masterModeLabel: String = "Balanced",
    val masterEmergencyStopped: Boolean = false
)

/**
 * Engine 3: Background Monitoring Engine
 * - Probes AI endpoint reachability and real TCP handshake latency
 * - Inspects live ConnectivityManager transport, bandwidth estimate & metered state
 * - Tracks live status of every Rani Engine (Voice, AI, Search, Image, Docs, Automation, Orchestrator)
 * - Captures real Android ActivityManager RAM & JVM Heap telemetry
 * - Records & resolves persistent MonitorIncidents and raises error alerts
 */
class BackgroundMonitoringEngine(
    context: Context,
    private val repository: RaniRepository,
    private val networkMonitor: RaniNetworkMonitor,
    private val telemetryProvider: () -> EngineTelemetryInput,
    private val onAlertBanner: (severity: IncidentSeverity, title: String, details: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val activityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionStartElapsedMs = SystemClock.elapsedRealtime()

    private val _monitorSummary = MutableStateFlow(MonitorSummaryState())
    val monitorSummary: StateFlow<MonitorSummaryState> = _monitorSummary.asStateFlow()

    val incidents: StateFlow<List<MonitorIncidentEntity>> = repository.monitorIncidents
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var monitorJob: Job? = null

    @Volatile
    private var lastNetworkAlertedOffline = false

    @Volatile
    private var lastServerAlertedDown = false

    @Volatile
    private var lastQuotaAlerted = false

    @Volatile
    private var lastLowMemAlerted = false

    fun startMonitoring() {
        if (monitorJob?.isActive == true) return
        _monitorSummary.value = _monitorSummary.value.copy(isMonitoringActive = true)
        monitorJob = scope.launch {
            while (isActive) {
                if (_monitorSummary.value.isMonitoringActive) {
                    try {
                        runDiagnosticsSweep(emitInfoOnSuccess = false)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Monitoring sweep warning", e)
                    }
                }
                delay(20_000L)
            }
        }
    }

    fun setMonitoringActive(active: Boolean) {
        _monitorSummary.value = _monitorSummary.value.copy(isMonitoringActive = active)
        if (active) {
            runManualSweep()
        }
    }

    fun runManualSweep() {
        scope.launch {
            runDiagnosticsSweep(emitInfoOnSuccess = true)
        }
    }

    fun clearIncidents() {
        scope.launch {
            repository.clearMonitorIncidents()
        }
    }

    fun recordImageGenerationEvent(
        succeeded: Boolean,
        modelId: String,
        latencyMs: Long,
        details: String
    ) {
        scope.launch {
            repository.recordMonitorIncident(
                engineName = RaniEngineId.BACKGROUND_MONITOR.displayName,
                severity = if (succeeded) IncidentSeverity.INFO.name else IncidentSeverity.WARNING.name,
                title = if (succeeded) {
                    "Image Generated ($modelId)"
                } else {
                    "Image Generation Alert ($modelId)"
                },
                details = "${details.take(180)} • ${latencyMs} ms"
            )
        }
    }

    suspend fun runDiagnosticsSweep(emitInfoOnSuccess: Boolean = false): MonitorSummaryState {
        val now = System.currentTimeMillis()
        val connected = networkMonitor.checkCurrentConnectivity()
        val netLabel = networkMonitor.networkLabel.value
        val (downstreamKbps, unmetered) = readNetworkMetrics()
        val server = if (connected) {
            probeServerEndpoint()
        } else {
            ServerHealthSnapshot(
                endpointHost = MONITOR_HOST,
                reachable = false,
                latencyMs = 0L,
                lastCheckedMs = now,
                statusNote = "Skipped server probe — device offline"
            )
        }
        val perf = readSystemPerformance(now)
        val telemetry = telemetryProvider()
        val engineStatuses = buildEngineStatusList(connected, server, telemetry, now)

        val overall = when {
            !connected || !server.reachable || telemetry.failedAutomationCount > 0 -> EngineHealthLevel.DOWN
            telemetry.quotaCooldown != null || perf.lowMemory || server.latencyMs > 2_000L -> EngineHealthLevel.DEGRADED
            else -> EngineHealthLevel.HEALTHY
        }

        val summary = MonitorSummaryState(
            isMonitoringActive = _monitorSummary.value.isMonitoringActive,
            internetConnected = connected,
            internetLabel = netLabel,
            internetBandwidthKbps = downstreamKbps,
            isUnmeteredNetwork = unmetered,
            serverHealth = server,
            engineStatuses = engineStatuses,
            systemPerformance = perf,
            overallHealth = overall,
            lastSweepAtMs = now
        )
        _monitorSummary.value = summary

        evaluateAlerts(connected, server, telemetry, perf)

        if (emitInfoOnSuccess && overall == EngineHealthLevel.HEALTHY) {
            repository.recordMonitorIncident(
                engineName = RaniEngineId.BACKGROUND_MONITOR.displayName,
                severity = IncidentSeverity.INFO.name,
                title = "System & Server Check Passed",
                details = "$netLabel (${downstreamKbps} kbps) • AI Server ${server.latencyMs}ms • Free RAM ${perf.deviceAvailableRamMb} MB"
            )
        }
        return summary
    }

    private fun readNetworkMetrics(): Pair<Int, Boolean> {
        val cm = connectivityManager ?: return 0 to false
        val active = cm.activeNetwork ?: return 0 to false
        val caps = cm.getNetworkCapabilities(active) ?: return 0 to false
        val down = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return down to unmetered
    }

    private suspend fun probeServerEndpoint(): ServerHealthSnapshot = withContext(Dispatchers.IO) {
        val checkedAt = System.currentTimeMillis()
        val startNano = System.nanoTime()
        return@withContext try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(MONITOR_HOST, MONITOR_PORT), 3_500)
            }
            val elapsedMs = ((System.nanoTime() - startNano) / 1_000_000L).coerceAtLeast(1L)
            ServerHealthSnapshot(
                endpointHost = MONITOR_HOST,
                reachable = true,
                latencyMs = elapsedMs,
                lastCheckedMs = checkedAt,
                statusNote = if (elapsedMs > 2_000L) "High latency (${elapsedMs} ms)" else "Online (${elapsedMs} ms)"
            )
        } catch (e: Exception) {
            ServerHealthSnapshot(
                endpointHost = MONITOR_HOST,
                reachable = false,
                latencyMs = 0L,
                lastCheckedMs = checkedAt,
                statusNote = e.localizedMessage ?: "Server unreachable"
            )
        }
    }

    private fun readSystemPerformance(now: Long): SystemPerformanceSnapshot {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
        val maxMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(usedMb)

        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        val uptimeSec = ((SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L).coerceAtLeast(0L)

        return SystemPerformanceSnapshot(
            jvmUsedMb = usedMb,
            jvmMaxMb = maxMb,
            deviceAvailableRamMb = availRamMb,
            deviceTotalRamMb = totalRamMb,
            lowMemory = memInfo.lowMemory,
            cpuCores = rt.availableProcessors().coerceAtLeast(1),
            sessionUptimeSeconds = uptimeSec,
            capturedAtMs = now
        )
    }

    private fun buildEngineStatusList(
        connected: Boolean,
        server: ServerHealthSnapshot,
        t: EngineTelemetryInput,
        now: Long
    ): List<EngineStatusSnapshot> {
        val voiceHealth = when (t.liveStreamState) {
            LiveStreamState.CONNECTED_STREAMING -> EngineHealthLevel.HEALTHY
            LiveStreamState.RECONNECTING, LiveStreamState.CONNECTING, LiveStreamState.WAITING_FOR_NETWORK -> EngineHealthLevel.DEGRADED
            LiveStreamState.QUOTA_EXCEEDED, LiveStreamState.ERROR -> EngineHealthLevel.DOWN
            LiveStreamState.DISCONNECTED, LiveStreamState.MUTED -> EngineHealthLevel.IDLE
        }

        val serverHealthLevel = when {
            !connected || !server.reachable -> EngineHealthLevel.DOWN
            t.quotaCooldown != null || server.latencyMs > 2_000L -> EngineHealthLevel.DEGRADED
            else -> EngineHealthLevel.HEALTHY
        }

        val automationHealth = when {
            t.failedAutomationCount > 0 -> EngineHealthLevel.DEGRADED
            else -> EngineHealthLevel.HEALTHY
        }

        val imageHealth = when (t.imageStudioState) {
            is AiUiState.Error -> EngineHealthLevel.DEGRADED
            else -> EngineHealthLevel.HEALTHY
        }

        val docsHealth = when (t.docsCoachState) {
            is AiUiState.Error -> EngineHealthLevel.DEGRADED
            else -> EngineHealthLevel.HEALTHY
        }

        return listOf(
            EngineStatusSnapshot(
                engineId = RaniEngineId.ORCHESTRATOR,
                health = EngineHealthLevel.HEALTHY,
                summary = "${t.memoriesCount} memories • ${t.recentMessagesCount} chat turns",
                detail = "Injecting persistent memory & history into all engines",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.AUTONOMOUS_AUTOMATION,
                health = automationHealth,
                summary = "${t.activeAutomationCount} running • ${t.scheduledAutomationCount} scheduled",
                detail = if (t.failedAutomationCount > 0) {
                    "${t.failedAutomationCount} task(s) need attention"
                } else {
                    "Auto-retry & scheduler healthy"
                },
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.WAKE_WORD,
                health = if (!t.wakeWordEnabled) EngineHealthLevel.IDLE else EngineHealthLevel.HEALTHY,
                summary = if (t.wakeStandbyActive) "Standby ('Hey Rani' / 'اے رانی')" else if (t.wakeWordEnabled) "Listening" else "Paused",
                detail = "Triggers: ${t.wakeTriggerCount}",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.MEMORY_ENGINE,
                health = EngineHealthLevel.HEALTHY,
                summary = "${t.memoriesCount} memories stored",
                detail = "Search, category index & conversation learning",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.VOICE_INTELLIGENCE,
                health = voiceHealth,
                summary = t.liveStreamState.name.replace('_', ' '),
                detail = "Model: ${t.activeLiveModel} • Reconnects: ${t.reconnectAttempts}",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.AGENT_ORCHESTRATION,
                health = EngineHealthLevel.HEALTHY,
                summary = if (t.isPipelineRunning) "Pipeline Running" else "6 Creator Agents Ready",
                detail = t.agentPipelineStage,
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.MOBILE_AUTOMATION,
                health = EngineHealthLevel.HEALTHY,
                summary = "Battery ${t.batteryPercent}%",
                detail = "Phone routines, alarms, calls, WhatsApp & torch",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.SERVER_MANAGEMENT,
                health = serverHealthLevel,
                summary = if (t.quotaCooldown != null) {
                    "Quota cooldown (${t.quotaCooldown.remainingSeconds}s)"
                } else if (t.forceFallbackServer) {
                    "Failover Mode • ${server.statusNote}"
                } else {
                    server.statusNote
                },
                detail = server.endpointHost,
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.SELF_RECOVERY,
                health = if (t.autoRecoveryEnabled) EngineHealthLevel.HEALTHY else EngineHealthLevel.IDLE,
                summary = if (t.autoRecoveryEnabled) "Auto-Heal ON (${t.totalHealsSucceeded} healed)" else "Auto-Heal Paused",
                detail = "Watches disconnects, latency, RAM & failed jobs",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.IMAGE_STUDIO,
                health = imageHealth,
                summary = when (t.imageStudioState) {
                    is AiUiState.Loading -> "Processing"
                    is AiUiState.Error -> "Error"
                    else -> "Ready (Nano Banana / 8K)"
                },
                detail = "Object isolation, layers & background removal",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.DOCS_COACH,
                health = docsHealth,
                summary = when (t.docsCoachState) {
                    is AiUiState.Loading -> "Analyzing Doc"
                    is AiUiState.Error -> "Error"
                    else -> "Ready (PDF / Office / ODF)"
                },
                detail = "Summary, 75+ language translate & coaching",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.AGENT_MANAGER,
                health = if (t.managedAgentsActive == 0) EngineHealthLevel.IDLE else EngineHealthLevel.HEALTHY,
                summary = "${t.managedAgentsActive}/${t.managedAgentsTotal} agents active",
                detail = "Lifecycle, priority, concurrency & dispatch",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.TOOL_CALLING,
                health = if (t.toolsTotalFailures > 0) EngineHealthLevel.DEGRADED else EngineHealthLevel.HEALTHY,
                summary = "${t.toolsTotalCalls} tool calls • ${t.toolsTotalFailures} errors",
                detail = "Unified function registry, guard & profiler",
                lastUpdatedMs = now
            ),
            EngineStatusSnapshot(
                engineId = RaniEngineId.MASTER_CONTROLLER,
                health = if (t.masterEmergencyStopped) EngineHealthLevel.DEGRADED else EngineHealthLevel.HEALTHY,
                summary = if (t.masterEmergencyStopped) "Emergency Stop ON" else "Mode: ${t.masterModeLabel}",
                detail = "Coordinates Agent Manager, Tool Calling & all engines",
                lastUpdatedMs = now
            )
        )
    }

    private suspend fun evaluateAlerts(
        connected: Boolean,
        server: ServerHealthSnapshot,
        t: EngineTelemetryInput,
        perf: SystemPerformanceSnapshot
    ) {
        if (!connected && !lastNetworkAlertedOffline) {
            lastNetworkAlertedOffline = true
            val title = "Internet Connection Lost"
            val msg = "Device network is offline. Auto-reconnect paused until internet returns."
            repository.recordMonitorIncident("Internet Monitor", IncidentSeverity.CRITICAL.name, title, msg)
            onAlertBanner(IncidentSeverity.CRITICAL, title, msg)
        } else if (connected && lastNetworkAlertedOffline) {
            lastNetworkAlertedOffline = false
            repository.resolveIncidentsForEngine("Internet Monitor")
            repository.recordMonitorIncident(
                "Internet Monitor",
                IncidentSeverity.INFO.name,
                "Internet Restored",
                "Back online via ${networkMonitor.networkLabel.value}"
            )
        }

        if (connected && !server.reachable && !lastServerAlertedDown) {
            lastServerAlertedDown = true
            val title = "AI Server Unreachable"
            val msg = "${server.endpointHost}: ${server.statusNote}"
            repository.recordMonitorIncident(RaniEngineId.GEMINI_AI.displayName, IncidentSeverity.CRITICAL.name, title, msg)
            onAlertBanner(IncidentSeverity.CRITICAL, title, msg)
        } else if (server.reachable && lastServerAlertedDown) {
            lastServerAlertedDown = false
            repository.resolveIncidentsForEngine(RaniEngineId.GEMINI_AI.displayName)
        }

        if (t.quotaCooldown != null && !lastQuotaAlerted) {
            lastQuotaAlerted = true
            val title = "API Quota Limit Reached"
            val msg = "Cooldown active (${t.quotaCooldown.remainingSeconds}s left, resumes at ${t.quotaCooldown.resumeTimeText})."
            repository.recordMonitorIncident(RaniEngineId.GEMINI_AI.displayName, IncidentSeverity.WARNING.name, title, msg)
        } else if (t.quotaCooldown == null && lastQuotaAlerted) {
            lastQuotaAlerted = false
            repository.resolveIncidentsForEngine(RaniEngineId.GEMINI_AI.displayName)
        }

        if (perf.lowMemory && !lastLowMemAlerted) {
            lastLowMemAlerted = true
            val title = "Low Device Memory Warning"
            val msg = "Available RAM dropped to ${perf.deviceAvailableRamMb} MB."
            repository.recordMonitorIncident("System Performance", IncidentSeverity.WARNING.name, title, msg)
            onAlertBanner(IncidentSeverity.WARNING, title, msg)
        } else if (!perf.lowMemory) {
            lastLowMemAlerted = false
        }
    }

    fun release() {
        monitorJob?.cancel()
        scope.cancel()
    }
}
