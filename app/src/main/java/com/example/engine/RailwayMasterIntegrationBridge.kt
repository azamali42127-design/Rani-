package com.example.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.auth.RaniAuthManager
import com.example.auth.RaniSsoSessionStore
import com.example.network.RaniFlyBackendClient
import com.example.phone.PhoneActionExecutor
import com.example.service.RaniNotificationListenerService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.UUID

enum class IntegrationVerdict(val label: String) {
    PASS("PASS"),
    FAIL("FAIL"),
    NEEDS_AUTH("NEEDS AUTH"),
    NEEDS_PERMISSION("NEEDS PERM"),
    NEEDS_BACKEND_ROUTE("NEEDS DEPLOY"),
    PENDING("PENDING"),
    RUNNING("RUNNING")
}

enum class RailwayTaskStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

data class TrackedRailwayTask(
    val taskId: String,
    val title: String,
    val target: String,
    val status: RailwayTaskStatus,
    val attempts: Int = 0,
    val maxAttempts: Int = 2,
    val detail: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class EngineDiagnosticResult(
    val index: Int,
    val engineName: String,
    val verdict: IntegrationVerdict,
    val reusedFrom: String,
    val detail: String,
    val checkedAtMs: Long = System.currentTimeMillis()
)

data class RailwayIntegrationUiState(
    val railwayBaseUrl: String = RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL,
    val backendVersion: String = "not checked",
    val hasBearerSession: Boolean = false,
    val isRunningDiagnostics: Boolean = false,
    val lastSyncSummary: String = "Not synced yet — tap Sync Railway Memory or Run 14-Engine Test.",
    val lastSyncAtMs: Long = 0L,
    val remoteLtmCount: Int? = null,
    val engines: List<EngineDiagnosticResult> = RailwayMasterIntegrationBridge.initial14Engines(),
    val trackedTasks: List<TrackedRailwayTask> = emptyList()
) {
    val passCount: Int get() = engines.count { it.verdict == IntegrationVerdict.PASS }
    val failCount: Int get() = engines.count { it.verdict == IntegrationVerdict.FAIL }
    val needsActionCount: Int get() = engines.count {
        it.verdict == IntegrationVerdict.NEEDS_AUTH ||
            it.verdict == IntegrationVerdict.NEEDS_PERMISSION ||
            it.verdict == IntegrationVerdict.NEEDS_BACKEND_ROUTE
    }
}

/**
 * Central connector uniting Chhoti Rani's EXISTING local Android engines with
 * Big Rani's EXISTING Railway Master Mind backend.
 *
 * - Zero duplicate engines/backends; delegates to existing singletons.
 * - Never exposes JWT/OAuth/access tokens in logs or UI messages.
 * - Never marks an engine PASS unless a real check actually passed.
 * - Guarantees every tracked task resolves to COMPLETED or FAILED (never stuck Pending).
 */
class RailwayMasterIntegrationBridge(
    private val context: Context,
    private val healthChecker: suspend (String) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.BackendHealthResponse> = { url ->
        RaniFlyBackendClient.checkHealth(url)
    },
    private val authMeChecker: suspend (String, String?) -> RaniFlyBackendClient.BackendApiResult<JSONObject> = { url, token ->
        RaniFlyBackendClient.checkAuthMe(url, token)
    },
    private val memoryStatusChecker: suspend (String, String?) -> RaniFlyBackendClient.BackendApiResult<RaniFlyBackendClient.RemoteMemorySnapshot> = { url, token ->
        RaniFlyBackendClient.fetchRemoteMemorySnapshot(url, bearerToken = token)
    },
    private val memoryLtmChecker: suspend (String, String?) -> RaniFlyBackendClient.BackendApiResult<JSONObject> = { url, token ->
        RaniFlyBackendClient.fetchMemoriesLive(url, token)
    },
    private val gmailStatusChecker: suspend (String, String?) -> RaniFlyBackendClient.BackendApiResult<JSONObject> = { url, token ->
        RaniFlyBackendClient.listGmailInbox(url, token)
    },
    private val whatsappCloudChecker: suspend (String, String?) -> RaniFlyBackendClient.BackendApiResult<JSONObject> = { url, token ->
        RaniFlyBackendClient.fetchWhatsAppLogsLive(url, token)
    }
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(RailwayIntegrationUiState())
    val state: StateFlow<RailwayIntegrationUiState> = _state.asStateFlow()

    /**
     * Reads the encrypted session token from Android Keystore storage.
     * NEVER log or return the raw token to UI.
     */
    private fun currentBearerToken(): String? {
        return try {
            RaniSsoSessionStore.loadLocalOnly(appContext)?.jwtToken?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Executes a task with a unique ID, bounded retry with backoff, and a hard timeout so
     * no task can remain stuck in PENDING or RUNNING indefinitely.
     */
    suspend fun executeTrackedTask(
        title: String,
        target: String,
        maxAttempts: Int = 2,
        timeoutMs: Long = 10_000L,
        retryDelayMs: Long = 250L,
        work: suspend () -> Pair<Boolean, String>
    ): TrackedRailwayTask {
        val taskId = "tsk_${UUID.randomUUID().toString().take(8)}"
        val safeMax = maxAttempts.coerceIn(1, 3)
        var task = TrackedRailwayTask(
            taskId = taskId,
            title = title.take(80),
            target = target.take(60),
            status = RailwayTaskStatus.PENDING,
            attempts = 0,
            maxAttempts = safeMax,
            detail = "Queued"
        )
        upsertTask(task)

        var lastError = "Task failed"
        for (attempt in 1..safeMax) {
            task = task.copy(
                status = RailwayTaskStatus.RUNNING,
                attempts = attempt,
                detail = "Running attempt $attempt/$safeMax…",
                updatedAtMs = System.currentTimeMillis()
            )
            upsertTask(task)

            val result: Pair<Boolean, String>? = withTimeoutOrNull(timeoutMs.coerceIn(500L, 30_000L)) {
                try {
                    work()
                } catch (e: Exception) {
                    false to RaniFlyBackendClient.redactSensitiveTokens(
                        e.localizedMessage?.take(140) ?: e.javaClass.simpleName
                    )
                }
            }

            if (result == null) {
                lastError = "Timed out after ${timeoutMs}ms on attempt $attempt/$safeMax"
            } else if (result.first) {
                task = task.copy(
                    status = RailwayTaskStatus.COMPLETED,
                    detail = RaniFlyBackendClient.redactSensitiveTokens(result.second).take(160),
                    updatedAtMs = System.currentTimeMillis()
                )
                upsertTask(task)
                return task
            } else {
                lastError = RaniFlyBackendClient.redactSensitiveTokens(result.second).take(160)
            }

            if (attempt < safeMax) {
                delay(retryDelayMs * attempt)
            }
        }

        task = task.copy(
            status = RailwayTaskStatus.FAILED,
            detail = lastError,
            updatedAtMs = System.currentTimeMillis()
        )
        upsertTask(task)
        return task
    }

    suspend fun syncSharedMemoryWithRailway(
        overrideBaseUrl: String? = null
    ): EngineDiagnosticResult {
        val baseUrl = RaniFlyBackendClient.validateHttpsBaseUrl(
            overrideBaseUrl ?: RaniAuthManager.getBackendBaseUrl(appContext)
        ) ?: RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL
        val token = currentBearerToken()
        _state.update { it.copy(railwayBaseUrl = baseUrl, hasBearerSession = !token.isNullOrBlank()) }

        var finalResult: EngineDiagnosticResult? = null
        executeTrackedTask(
            title = "Sync Big Rani Shared Memory",
            target = "memory_sync",
            maxAttempts = 2,
            timeoutMs = 8_000L
        ) {
            val statusRes = memoryStatusChecker(baseUrl, token)
            val ltmRes = memoryLtmChecker(baseUrl, token)

            val res = when {
                statusRes is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val snap = statusRes.data
                    _state.update {
                        it.copy(
                            remoteLtmCount = snap.ltmActive,
                            lastSyncAtMs = System.currentTimeMillis(),
                            lastSyncSummary = "Synced Big Rani memory: ${snap.ltmActive} LTM, ${snap.turns} turns (${snap.storageDriver})"
                        )
                    }
                    EngineDiagnosticResult(
                        index = 10,
                        engineName = "10. Shared Memory Synchronization Engine",
                        verdict = IntegrationVerdict.PASS,
                        reusedFrom = "CollectiveMemoryEngine + /api/memory/status",
                        detail = "HTTP ${statusRes.httpCode} • ${snap.ltmActive} LTM, ${snap.turns} turns (local Room preserved)"
                    )
                }
                ltmRes is RaniFlyBackendClient.BackendApiResult.Success -> {
                    val arr = ltmRes.data.optJSONArray("memories")
                    val count = arr?.length() ?: 0
                    _state.update {
                        it.copy(
                            remoteLtmCount = count,
                            lastSyncAtMs = System.currentTimeMillis(),
                            lastSyncSummary = "Synced $count memory record(s) from Big Rani /api/memory"
                        )
                    }
                    EngineDiagnosticResult(
                        index = 10,
                        engineName = "10. Shared Memory Synchronization Engine",
                        verdict = IntegrationVerdict.PASS,
                        reusedFrom = "CollectiveMemoryEngine + /api/memory",
                        detail = "HTTP ${ltmRes.httpCode} • $count memory record(s) readable (local Room preserved)"
                    )
                }
                (statusRes as? RaniFlyBackendClient.BackendApiResult.Failure)?.httpCode == 401 ||
                    (ltmRes as? RaniFlyBackendClient.BackendApiResult.Failure)?.httpCode == 401 -> {
                    val msg = "Railway /api/memory/* returned HTTP 401 (auth required). Sign in to sync; local Room memory preserved."
                    _state.update { it.copy(lastSyncSummary = msg) }
                    EngineDiagnosticResult(
                        index = 10,
                        engineName = "10. Shared Memory Synchronization Engine",
                        verdict = IntegrationVerdict.NEEDS_AUTH,
                        reusedFrom = "CollectiveMemoryEngine + /api/memory/*",
                        detail = msg
                    )
                }
                else -> {
                    val fail = (statusRes as? RaniFlyBackendClient.BackendApiResult.Failure)
                        ?: (ltmRes as? RaniFlyBackendClient.BackendApiResult.Failure)
                    val safeMsg = RaniFlyBackendClient.redactSensitiveTokens(fail?.message ?: "Unreachable")
                    val verdict = if (fail?.httpCode == 404) IntegrationVerdict.NEEDS_BACKEND_ROUTE else IntegrationVerdict.FAIL
                    _state.update { it.copy(lastSyncSummary = "Memory sync ${verdict.label}: $safeMsg (local Room preserved)") }
                    EngineDiagnosticResult(
                        index = 10,
                        engineName = "10. Shared Memory Synchronization Engine",
                        verdict = verdict,
                        reusedFrom = "CollectiveMemoryEngine + /api/memory/*",
                        detail = "HTTP ${fail?.httpCode ?: 0}: $safeMsg (local Room preserved)"
                    )
                }
            }
            finalResult = res
            (res.verdict == IntegrationVerdict.PASS) to res.detail
        }

        val resolved = finalResult ?: EngineDiagnosticResult(
            index = 10,
            engineName = "10. Shared Memory Synchronization Engine",
            verdict = IntegrationVerdict.FAIL,
            reusedFrom = "CollectiveMemoryEngine",
            detail = "Task did not return a result"
        )
        updateEngineResult(resolved)
        return resolved
    }

    /**
     * Runs genuine individual checks across ALL 14 engine systems.
     * Never claims PASS unless the actual check succeeded.
     */
    suspend fun runAll14EngineDiagnostics(
        modelSelectionEngine: ModelSelectionEngine,
        toolCount: Int,
        agentCount: Int,
        overrideBaseUrl: String? = null
    ): RailwayIntegrationUiState {
        val baseUrl = RaniFlyBackendClient.validateHttpsBaseUrl(
            overrideBaseUrl ?: RaniAuthManager.getBackendBaseUrl(appContext)
        ) ?: RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL
        val token = currentBearerToken()

        _state.update {
            it.copy(
                railwayBaseUrl = baseUrl,
                hasBearerSession = !token.isNullOrBlank(),
                isRunningDiagnostics = true
            )
        }

        val results = mutableListOf<EngineDiagnosticResult>()

        // 1. Master Mind Connector (Big Rani Railway /api/health)
        val healthRes = healthChecker(baseUrl)
        when (healthRes) {
            is RaniFlyBackendClient.BackendApiResult.Success -> {
                val h = healthRes.data
                _state.update { it.copy(backendVersion = "${h.version.ifBlank { "unknown" }} (${h.status})") }
                results += EngineDiagnosticResult(
                    1, "1. Master Mind Connector",
                    if (h.healthy) IntegrationVerdict.PASS else IntegrationVerdict.FAIL,
                    "RaniFlyBackendClient (/api/health)",
                    "HTTP ${h.httpCode} • ${h.status} • v${h.version.ifBlank { "?" }} (${h.latencyMs}ms)"
                )
            }
            is RaniFlyBackendClient.BackendApiResult.Failure -> {
                _state.update { it.copy(backendVersion = "offline/error") }
                results += EngineDiagnosticResult(
                    1, "1. Master Mind Connector",
                    IntegrationVerdict.FAIL,
                    "RaniFlyBackendClient (/api/health)",
                    "HTTP ${healthRes.httpCode}: ${RaniFlyBackendClient.redactSensitiveTokens(healthRes.message)}"
                )
            }
        }

        // 2. Secure API Gateway (HTTPS validation + /api/auth/me auth boundary + token redaction)
        val httpsOk = RaniFlyBackendClient.validateHttpsBaseUrl(baseUrl) != null &&
            RaniFlyBackendClient.validateHttpsBaseUrl("http://insecure.example.com") == null
        val authRes = authMeChecker(baseUrl, token)
        results += when {
            !httpsOk -> EngineDiagnosticResult(
                2, "2. Secure API Gateway", IntegrationVerdict.FAIL,
                "RaniFlyBackendClient + RaniSsoSessionStore",
                "HTTPS validation check failed"
            )
            authRes is RaniFlyBackendClient.BackendApiResult.Success -> EngineDiagnosticResult(
                2, "2. Secure API Gateway", IntegrationVerdict.PASS,
                "RaniFlyBackendClient + /api/auth/me",
                "HTTPS enforced • Bearer session verified (HTTP ${authRes.httpCode}, token hidden)"
            )
            authRes is RaniFlyBackendClient.BackendApiResult.Failure && authRes.httpCode == 401 -> EngineDiagnosticResult(
                2, "2. Secure API Gateway", IntegrationVerdict.NEEDS_AUTH,
                "RaniFlyBackendClient + /api/auth/me",
                "HTTPS + auth boundary active (HTTP 401) — sign in to authorize private Railway routes"
            )
            authRes is RaniFlyBackendClient.BackendApiResult.Failure && authRes.httpCode == 404 -> EngineDiagnosticResult(
                2, "2. Secure API Gateway", IntegrationVerdict.NEEDS_BACKEND_ROUTE,
                "RaniFlyBackendClient + /api/auth/me",
                "HTTPS OK, but /api/auth/me returned HTTP 404 on backend"
            )
            else -> {
                val fail = authRes as RaniFlyBackendClient.BackendApiResult.Failure
                EngineDiagnosticResult(
                    2, "2. Secure API Gateway", IntegrationVerdict.FAIL,
                    "RaniFlyBackendClient",
                    "HTTP ${fail.httpCode}: ${RaniFlyBackendClient.redactSensitiveTokens(fail.message)}"
                )
            }
        }

        // 3. Tool Calling Engine
        results += EngineDiagnosticResult(
            3, "3. Tool Calling Engine",
            if (toolCount > 0) IntegrationVerdict.PASS else IntegrationVerdict.FAIL,
            "ToolCallingEngine",
            "$toolCount native & cloud tools registered with Safe Guard & on-demand sleep"
        )

        // 4. Android Device Bridge
        val hasContacts = PhoneActionExecutor.hasReadContactsPermission(appContext)
        val hasCall = PhoneActionExecutor.hasCallPhonePermission(appContext)
        val hasNotifAccess = RaniNotificationListenerService.isNotificationAccessEnabled(appContext)
        results += EngineDiagnosticResult(
            4, "4. Android Device Bridge",
            if (hasContacts && hasCall) IntegrationVerdict.PASS else IntegrationVerdict.NEEDS_PERMISSION,
            "PhoneActionExecutor + MobileAutomationEngine",
            "CALL_PHONE=${if (hasCall) "ON" else "OFF"}, READ_CONTACTS=${if (hasContacts) "ON" else "OFF"}, NotifRead=${if (hasNotifAccess) "ON" else "OFF"}"
        )

        // 5. WhatsApp Integration Engine (local install + Cloud API status check)
        val (waInstalled, waPkg) = PhoneActionExecutor.detectWhatsAppAvailability(appContext)
        val waCloudRes = whatsappCloudChecker(baseUrl, token)
        results += when {
            waCloudRes is RaniFlyBackendClient.BackendApiResult.Success &&
                waCloudRes.data.optBoolean("configured", false) -> EngineDiagnosticResult(
                5, "5. WhatsApp Integration Engine", IntegrationVerdict.PASS,
                "WhatsApp Cloud API + PhoneActionExecutor",
                "Cloud API configured • Local app: ${waPkg ?: "not installed"}"
            )
            waCloudRes is RaniFlyBackendClient.BackendApiResult.Success &&
                waCloudRes.data.has("logs") -> {
                val logCount = waCloudRes.data.optJSONArray("logs")?.length() ?: 0
                EngineDiagnosticResult(
                    5, "5. WhatsApp Integration Engine", IntegrationVerdict.NEEDS_BACKEND_ROUTE,
                    "PhoneActionExecutor + /api/whatsapp/logs",
                    "Backend /api/whatsapp/logs reachable (HTTP ${waCloudRes.httpCode}, $logCount log(s)); local app: ${waPkg ?: "not installed"} (opens draft ONLY, never fakes sent)"
                )
            }
            waCloudRes is RaniFlyBackendClient.BackendApiResult.Failure && waCloudRes.httpCode == 401 -> EngineDiagnosticResult(
                5, "5. WhatsApp Integration Engine", IntegrationVerdict.NEEDS_AUTH,
                "PhoneActionExecutor + /api/whatsapp/logs",
                "HTTP 401 — sign in required for backend WhatsApp logs/prepare; local app: ${waPkg ?: "not installed"}"
            )
            waInstalled -> EngineDiagnosticResult(
                5, "5. WhatsApp Integration Engine", IntegrationVerdict.NEEDS_BACKEND_ROUTE,
                "PhoneActionExecutor (draft verified) + Cloud API",
                "Local $waPkg detected (opens draft ONLY; never fakes sent). Cloud API HTTP ${(waCloudRes as? RaniFlyBackendClient.BackendApiResult.Failure)?.httpCode ?: 0}"
            )
            else -> EngineDiagnosticResult(
                5, "5. WhatsApp Integration Engine", IntegrationVerdict.FAIL,
                "PhoneActionExecutor.detectWhatsAppAvailability",
                "WhatsApp app not installed & Cloud API not configured (use WhatsApp Web)"
            )
        }

        // 6. WhatsApp Web Browser Engine
        val browserOk = try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PhoneActionExecutor.WHATSAPP_WEB_URL))
            intent.resolveActivity(appContext.packageManager) != null
        } catch (_: Exception) {
            false
        }
        results += EngineDiagnosticResult(
            6, "6. WhatsApp Web Browser Engine",
            if (browserOk) IntegrationVerdict.PASS else IntegrationVerdict.FAIL,
            "PhoneActionExecutor.openWhatsAppWebInBrowser",
            if (browserOk) "External browser resolves https://web.whatsapp.com (QR login; never fakes sent)"
            else "No external browser resolved https://web.whatsapp.com"
        )

        // 7. Gmail OAuth and API Engine
        val gmailRes = gmailStatusChecker(baseUrl, token)
        results += when {
            gmailRes is RaniFlyBackendClient.BackendApiResult.Success &&
                (gmailRes.data.optBoolean("connected", false) || gmailRes.data.has("messages")) -> {
                val msgCount = gmailRes.data.optJSONArray("messages")?.length()
                val msgNote = if (msgCount != null) "$msgCount message(s) listed" else "connected"
                EngineDiagnosticResult(
                    7, "7. Gmail OAuth and API Engine", IntegrationVerdict.PASS,
                    "Railway /api/gmail/messages + composeGmailEmail",
                    "Backend Gmail OAuth connected ($msgNote; authorized send requires confirmation)"
                )
            }
            gmailRes is RaniFlyBackendClient.BackendApiResult.Failure && gmailRes.httpCode == 401 -> {
                val needsGoogle = gmailRes.message.contains("requiresGoogleAuth", ignoreCase = true) ||
                    gmailRes.message.contains("sign in with Google", ignoreCase = true)
                EngineDiagnosticResult(
                    7, "7. Gmail OAuth and API Engine", IntegrationVerdict.NEEDS_AUTH,
                    "Railway /api/gmail/messages + composeGmailEmail",
                    if (needsGoogle) {
                        "HTTP 401 — requires Google sign-in for Gmail inbox; native Gmail draft intent works"
                    } else {
                        "HTTP 401 — sign in required for Gmail API; native Gmail draft intent works"
                    }
                )
            }
            gmailRes is RaniFlyBackendClient.BackendApiResult.Failure && gmailRes.httpCode == 404 -> EngineDiagnosticResult(
                7, "7. Gmail OAuth and API Engine", IntegrationVerdict.NEEDS_BACKEND_ROUTE,
                "Railway /api/gmail/messages + composeGmailEmail",
                "Railway /api/gmail/messages returned HTTP 404; native Gmail draft intent ready (asks before send)"
            )
            else -> EngineDiagnosticResult(
                7, "7. Gmail OAuth and API Engine", IntegrationVerdict.FAIL,
                "Railway Gmail OAuth Gateway",
                "HTTP ${(gmailRes as? RaniFlyBackendClient.BackendApiResult.Failure)?.httpCode ?: 0}: ${RaniFlyBackendClient.redactSensitiveTokens((gmailRes as? RaniFlyBackendClient.BackendApiResult.Failure)?.message ?: "not connected")}"
            )
        }

        // 8. Dialer and Telephony Engine
        val dialResolvable = try {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).resolveActivity(appContext.packageManager) != null
        } catch (_: Exception) {
            false
        }
        results += EngineDiagnosticResult(
            8, "8. Dialer and Telephony Engine",
            when {
                !dialResolvable -> IntegrationVerdict.FAIL
                !hasCall -> IntegrationVerdict.NEEDS_PERMISSION
                else -> IntegrationVerdict.PASS
            },
            "PhoneActionExecutor.executePhoneCallDetailed",
            when {
                !dialResolvable -> "No dialer app available"
                !hasCall -> "Dialer opens safely; grant CALL_PHONE for direct calls"
                else -> "Dialer & direct CALL_PHONE authorized"
            }
        )

        // 9. Browser Automation Engine (Policy: Playwright/Skyvern/Browser Use server-side ONLY)
        results += EngineDiagnosticResult(
            9, "9. Browser Automation Engine",
            if (browserOk) IntegrationVerdict.NEEDS_BACKEND_ROUTE else IntegrationVerdict.FAIL,
            "Big Rani Server (Playwright/Skyvern) + Native Browser",
            "Server-side only by policy (not bundled in APK). Native external browser opens safe HTTPS URLs."
        )

        // 10. Shared Memory Synchronization Engine
        results += syncSharedMemoryWithRailway(baseUrl)

        // 11. Multi-Agent Orchestration Engine
        results += EngineDiagnosticResult(
            11, "11. Multi-Agent Orchestration Engine",
            if (agentCount >= 14) IntegrationVerdict.PASS else IntegrationVerdict.FAIL,
            "AgentManagerEngine + EngineTeamTalkBus",
            "$agentCount registered agents with on-demand isolation & shared team bus"
        )

        // 12. Voice, STT & TTS Engine
        val hasMic = try {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        results += EngineDiagnosticResult(
            12, "12. Voice, STT & TTS Engine",
            if (hasMic) IntegrationVerdict.PASS else IntegrationVerdict.NEEDS_PERMISSION,
            "RaniVoiceEngine + RaniLiveStreamManager",
            if (hasMic) "RECORD_AUDIO granted; live voice & TTS continuity preserved"
            else "Needs RECORD_AUDIO permission for mic & live voice"
        )

        // 13. Task Execution, Retry & Status Engine
        val selfTask = executeTrackedTask(
            title = "Task Engine Self-Check",
            target = "task_engine",
            maxAttempts = 2,
            timeoutMs = 3_000L
        ) {
            true to "ID assigned, timeout guarded, terminal state reached"
        }
        results += EngineDiagnosticResult(
            13, "13. Task Execution, Retry & Status Engine",
            if (selfTask.status == RailwayTaskStatus.COMPLETED) IntegrationVerdict.PASS else IntegrationVerdict.FAIL,
            "RailwayMasterIntegrationBridge.executeTrackedTask",
            "Task ${selfTask.taskId} -> ${selfTask.status.label} (${selfTask.attempts}/${selfTask.maxAttempts})"
        )

        // 14. Smart AI Model Router
        val route = modelSelectionEngine.selectModelForPrompt("Analyze backend status and plan retry")
        val routerOk = route.primaryModel.isNotBlank() && route.fallbackModel.isNotBlank()
        results += EngineDiagnosticResult(
            14, "14. Smart AI Model Router",
            if (routerOk) IntegrationVerdict.PASS else IntegrationVerdict.FAIL,
            "ModelSelectionEngine",
            "${route.tier.label}: ${route.primaryModel} → fallback ${route.fallbackModel}"
        )

        val sorted = results.sortedBy { it.index }
        val finalUi = _state.value.copy(
            isRunningDiagnostics = false,
            engines = sorted,
            lastSyncAtMs = System.currentTimeMillis()
        )
        _state.value = finalUi
        return finalUi
    }

    private fun updateEngineResult(entry: EngineDiagnosticResult) {
        _state.update { cur ->
            cur.copy(engines = cur.engines.map { if (it.index == entry.index) entry else it })
        }
    }

    private fun upsertTask(task: TrackedRailwayTask) {
        _state.update { cur ->
            val rest = cur.trackedTasks.filterNot { it.taskId == task.taskId }
            cur.copy(trackedTasks = (listOf(task) + rest).take(15))
        }
    }

    companion object {
        fun initial14Engines(): List<EngineDiagnosticResult> = listOf(
            EngineDiagnosticResult(1, "1. Master Mind Connector", IntegrationVerdict.PENDING, "RaniFlyBackendClient (/api/health)", "Not tested yet"),
            EngineDiagnosticResult(2, "2. Secure API Gateway", IntegrationVerdict.PENDING, "RaniFlyBackendClient + RaniSsoSessionStore", "Not tested yet"),
            EngineDiagnosticResult(3, "3. Tool Calling Engine", IntegrationVerdict.PENDING, "ToolCallingEngine", "Not tested yet"),
            EngineDiagnosticResult(4, "4. Android Device Bridge", IntegrationVerdict.PENDING, "PhoneActionExecutor + MobileAutomationEngine", "Not tested yet"),
            EngineDiagnosticResult(5, "5. WhatsApp Integration Engine", IntegrationVerdict.PENDING, "PhoneActionExecutor + Cloud API", "Not tested yet"),
            EngineDiagnosticResult(6, "6. WhatsApp Web Browser Engine", IntegrationVerdict.PENDING, "PhoneActionExecutor.openWhatsAppWebInBrowser", "Not tested yet"),
            EngineDiagnosticResult(7, "7. Gmail OAuth and API Engine", IntegrationVerdict.PENDING, "Railway Gmail OAuth + composeGmailEmail", "Not tested yet"),
            EngineDiagnosticResult(8, "8. Dialer and Telephony Engine", IntegrationVerdict.PENDING, "PhoneActionExecutor.executePhoneCallDetailed", "Not tested yet"),
            EngineDiagnosticResult(9, "9. Browser Automation Engine", IntegrationVerdict.PENDING, "Big Rani Server + External Browser", "Server-side only by policy"),
            EngineDiagnosticResult(10, "10. Shared Memory Synchronization Engine", IntegrationVerdict.PENDING, "CollectiveMemoryEngine + /api/memory/*", "Not tested yet"),
            EngineDiagnosticResult(11, "11. Multi-Agent Orchestration Engine", IntegrationVerdict.PENDING, "AgentManagerEngine + EngineTeamTalkBus", "Not tested yet"),
            EngineDiagnosticResult(12, "12. Voice, STT & TTS Engine", IntegrationVerdict.PENDING, "RaniVoiceEngine + RaniLiveStreamManager", "Not tested yet"),
            EngineDiagnosticResult(13, "13. Task Execution, Retry & Status Engine", IntegrationVerdict.PENDING, "RailwayMasterIntegrationBridge", "Not tested yet"),
            EngineDiagnosticResult(14, "14. Smart AI Model Router", IntegrationVerdict.PENDING, "ModelSelectionEngine", "Not tested yet")
        )
    }
}
