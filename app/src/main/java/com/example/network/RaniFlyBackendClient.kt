package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Typed HTTP client for the Rani AI Fly.io backend (https://muhammad-azam.fly.dev).
 *
 * Security notes:
 * - HTTPS-only URLs (rejects http://, javascript:, data:, file:, loopback, link-local, private IPs).
 * - Never logs raw OTP codes, JWT tokens, or refresh tokens.
 * - Never fabricates mock/fake tokens on network error or non-2xx responses.
 */
object RaniFlyBackendClient {
    const val DEFAULT_BACKEND_BASE_URL = "https://muhammad-azam-production.up.railway.app"
    const val DEFAULT_SECONDARY_BACKEND_BASE_URL = "https://rainazam.azamali42127.workers.dev"
    const val LEGACY_FLY_BACKEND_BASE_URL = "https://muhammad-azam.fly.dev"
    const val RENDER_BACKUP_BACKEND_BASE_URL = "https://rani-ai-backup.onrender.com"
    const val MIN_TIMEOUT_MS = 2_000
    const val MAX_TIMEOUT_MS = 30_000
    const val DEFAULT_TIMEOUT_MS = 8_000

    private const val PATH_OTP_SEND = "/api/auth/otp/send"
    private const val PATH_OTP_VERIFY = "/api/auth/otp/verify"
    private const val PATH_SESSION_REFRESH = "/api/auth/session/refresh"
    private const val PATH_SESSION_VERIFY = "/api/auth/session/verify"
    private const val PATH_LOGOUT = "/api/auth/logout"
    private const val PATH_HEALTH = "/api/health"
    private const val PATH_SERVER_CONFIG = "/api/server/config"
    private const val PATH_ENGINES_STATUS = "/api/engines/status"
    private const val PATH_ENGINES_RUN = "/api/engines/run"
    private const val PATH_REGISTRY = "/api/registry"
    private const val PATH_BORROW_RUN = "/api/borrow/run"
    private const val PATH_DIAGNOSTICS_SUMMARY = "/api/diagnostics/summary"
    private const val PATH_METRICS = "/api/metrics"
    private const val PATH_COOPERATE_STATUS = "/api/cooperate/status"
    private const val PATH_DESIGN_RUN = "/api/design/run"
    private const val PATH_MONITOR_TEST = "/api/monitor/test"
    private const val PATH_ACTIONS_APPROVE = "/api/actions/approve"
    private const val PATH_STATUS = "/api/status"
    private const val PATH_AUTH_ME = "/api/auth/me"
    private const val PATH_MEMORY_LTM = "/api/memory/ltm"
    private const val PATH_GMAIL_STATUS = "/api/gmail/status"
    private const val PATH_GMAIL_INBOX = "/api/gmail/messages"
    private const val PATH_GMAIL_SEND = "/api/gmail/send"
    private const val PATH_WHATSAPP_STATUS = "/api/whatsapp/status"
    private const val PATH_WHATSAPP_SEND = "/api/whatsapp/send"
    // Real discovered live Railway production routes (badi-rani-backend v2.0.9)
    private const val PATH_CONFIG_PUBLIC = "/api/config/public"
    private const val PATH_AUTH_LOGIN = "/api/auth/login"
    private const val PATH_AUTH_FIREBASE = "/api/auth/firebase"
    private const val PATH_AUTH_GUEST = "/api/auth/guest"
    private const val PATH_MASTERMIND_STATUS = "/api/mastermind/status"
    private const val PATH_MASTERMIND_REGISTRY = "/api/mastermind/registry"
    private const val PATH_MASTERMIND_COLLECTIVE_STATUS = "/api/mastermind/collective/status"
    private const val PATH_MASTERMIND_EXECUTE = "/api/mastermind/execute"
    private const val PATH_COMMAND_CENTRE_STATUS = "/api/command-centre/status"
    private const val PATH_MEMORY_ROOT = "/api/memory"
    private const val PATH_MEMORY_SYNC = "/api/memory/sync"
    private const val PATH_INTEGRATIONS = "/api/integrations"
    private const val PATH_TOOL_SETTINGS = "/api/tool-settings"
    private const val PATH_WHATSAPP_LOGS = "/api/whatsapp/logs"
    private const val PATH_WHATSAPP_PREPARE = "/api/whatsapp/prepare"
    private const val PATH_BROWSER_AGENTS_STATUS = "/api/browser-agents/status"
    private const val PATH_DAILY_REPORT_TODAY = "/api/daily-report/today"

    const val DEFAULT_FAILOVER_TIMEOUT_MS = 4_800

    /**
     * Prevents accidental exposure of bearer/OAuth/JWT tokens inside UI errors or log messages.
     */
    fun redactSensitiveTokens(text: String): String {
        return text
            .replace(Regex("(?i)(bearer\\s+)[A-Za-z0-9._\\-]{8,}"), "$1[REDACTED]")
            .replace(Regex("(?i)(access_token|refresh_token|id_token|jwt|token)=([^&\\s]{6,})"), "$1=[REDACTED]")
            .replace(Regex("\\beyJ[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{6,}\\b"), "[REDACTED_JWT]")
            .replace(Regex("\\bya29\\.[A-Za-z0-9._\\-]{10,}\\b"), "[REDACTED_OAUTH]")
    }

    sealed interface BackendApiResult<out T> {
        data class Success<T>(
            val data: T,
            val httpCode: Int,
            val latencyMs: Long
        ) : BackendApiResult<T>

        data class Failure(
            val message: String,
            val httpCode: Int = 0,
            val latencyMs: Long = 0L,
            val isNetworkOrTimeout: Boolean = false
        ) : BackendApiResult<Nothing>
    }

    data class BackendOtpSendResponse(
        val success: Boolean,
        val message: String,
        val channel: String,
        val expiresInSeconds: Int = 300
    )

    data class BackendAuthTokenResponse(
        val jwtToken: String,
        val refreshToken: String,
        val uid: String,
        val identifier: String,
        val displayName: String,
        val provider: String,
        val expiresAtEpochMs: Long,
        val isOnboardingComplete: Boolean = true,
        val skipExtraScreens: Boolean = true
    )

    data class BackendHealthResponse(
        val healthy: Boolean,
        val status: String,
        val version: String,
        val serverTime: String,
        val httpCode: Int,
        val latencyMs: Long,
        val serverRole: String = "primary",
        val freeUsageRemainingPct: Double = 100.0,
        val quotaExhausted: Boolean = false,
        val secondaryConfigured: Boolean = false,
        val serverMonitorState: String = "sleeping",
        val sleepingEnginesCount: Int = 20
    )

    data class BackendServerConfig(
        val activeTextModel: String = "",
        val activeLiveModel: String = "",
        val requestTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
        val autoHealthCheckEnabled: Boolean = true,
        val autoFailoverEnabled: Boolean = true,
        val secondaryBaseUrl: String = "",
        val notes: String = ""
    )

    data class BackendEngineRunResponse(
        val ok: Boolean,
        val requiresApproval: Boolean,
        val approvalId: String = "",
        val approvalActionType: String = "",
        val approvalReason: String = "",
        val engineUsed: String = "master_controller",
        val engineStateAfter: String = "sleeping",
        val answerText: String = "",
        val servedByBaseUrl: String = "",
        val usedFailover: Boolean = false
    )

    data class BackendDesignCardDto(
        val id: String,
        val agentId: String,
        val agentName: String,
        val urduLabel: String,
        val category: String,
        val title: String,
        val summary: String,
        val assetPrompt: String,
        val specJson: String,
        val copyText: String,
        val mode: String
    )

    data class BackendDesignTeamResponse(
        val ok: Boolean,
        val frameworkUsed: String,
        val coreModel: String,
        val usedFailover: Boolean,
        val switchoverNote: String,
        val errorNote: String,
        val spokenSummary: String,
        val cards: List<BackendDesignCardDto>,
        val servedByBaseUrl: String
    )

    /**
     * Builds the ordered list of HTTPS base URLs to attempt, starting with the preferred server
     * and falling back to the alternate server (and automatically back again if the alternate fails).
     */
    fun buildFailoverOrder(
        primaryBaseUrl: String,
        secondaryBaseUrl: String,
        preferSecondary: Boolean
    ): List<String> {
        val primary = validateHttpsBaseUrl(primaryBaseUrl)
        val secondary = validateHttpsBaseUrl(secondaryBaseUrl)
        return if (preferSecondary) {
            listOfNotNull(secondary, primary).distinct()
        } else {
            listOfNotNull(primary, secondary).distinct()
        }
    }

    fun shouldFailoverOnFailure(failure: BackendApiResult.Failure): Boolean {
        return failure.isNetworkOrTimeout ||
            failure.httpCode == 402 ||
            failure.httpCode == 404 ||
            failure.httpCode == 405 ||
            failure.httpCode == 429 ||
            failure.httpCode == 502 ||
            failure.httpCode == 503 ||
            failure.httpCode == 504
    }

    /**
     * Validates that a custom or default backend base URL is strictly HTTPS, has a valid public
     * host, and carries no user-info/query/fragment injection.
     *
     * @return Normalized base URL without trailing slash, or null if invalid/unsafe.
     */
    fun validateHttpsBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https") return null
        if (!uri.rawUserInfo.isNullOrBlank()) return null
        if (!uri.rawQuery.isNullOrBlank() || !uri.rawFragment.isNullOrBlank()) return null

        val host = uri.host?.lowercase()?.trim() ?: return null
        if (host.isEmpty() || host.length > 253) return null
        if (isBlockedHostLiteral(host)) return null

        val port = uri.port
        if (port != -1 && (port !in 1..65535)) return null

        val portSegment = if (port != -1 && port != 443) ":$port" else ""
        val path = uri.rawPath.orEmpty().trimEnd('/')
        return "https://$host$portSegment$path"
    }

    fun clampTimeoutMs(rawTimeoutMs: Int): Int = rawTimeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)

    /**
     * Rejects localhost, loopback, link-local, wildcard, and RFC1918 private IPv4/IPv6 literals
     * to prevent SSRF if a user edits the backend URL in Server Management Control.
     */
    internal fun isBlockedHostLiteral(host: String): Boolean {
        val normalized = host.removePrefix("[").removeSuffix("]").lowercase()
        if (normalized == "localhost" ||
            normalized.endsWith(".localhost") ||
            normalized.endsWith(".local") ||
            normalized == "0.0.0.0" ||
            normalized == "::1" ||
            normalized == "::" ||
            normalized.startsWith("fe80:") ||
            normalized.startsWith("fc") ||
            normalized.startsWith("fd")
        ) {
            return true
        }
        val ipv4Match = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(normalized)
        if (ipv4Match != null) {
            val a = ipv4Match.groupValues[1].toIntOrNull() ?: return true
            val b = ipv4Match.groupValues[2].toIntOrNull() ?: return true
            val c = ipv4Match.groupValues[3].toIntOrNull() ?: return true
            val d = ipv4Match.groupValues[4].toIntOrNull() ?: return true
            if (a > 255 || b > 255 || c > 255 || d > 255) return true
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true
        }
        return false
    }

    /**
     * Additional DNS-resolution guard run off the main thread right before opening a socket.
     */
    private fun isResolvedHostSafe(host: String): Boolean {
        if (isBlockedHostLiteral(host)) return false
        return try {
            val addresses = InetAddress.getAllByName(host)
            addresses.all { addr ->
                !addr.isLoopbackAddress &&
                    !addr.isAnyLocalAddress &&
                    !addr.isLinkLocalAddress &&
                    !addr.isSiteLocalAddress &&
                    !addr.isMulticastAddress
            }
        } catch (_: Exception) {
            // Allow network request itself to report DNS/offline error cleanly.
            true
        }
    }

    suspend fun sendOtp(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        identifier: String,
        channel: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendOtpSendResponse> {
        val cleanId = identifier.trim()
        if (cleanId.isEmpty()) {
            return BackendApiResult.Failure("Please enter a valid +92 mobile number or email address.")
        }
        val cleanChannel = if (channel.equals("email", ignoreCase = true)) "email" else "sms"
        val payload = JSONObject().apply {
            put("identifier", cleanId)
            put("channel", cleanChannel)
            if (cleanChannel == "sms") put("phone", cleanId) else put("email", cleanId)
        }
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_OTP_SEND, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val json = resp.data
                val ok = json.optBoolean("success", true)
                val msg = json.optString("message").ifBlank {
                    if (cleanChannel == "sms") "OTP requested from backend." else "Email OTP requested from backend."
                }
                val expiresIn = json.optInt("expiresInSeconds", json.optInt("expires_in", 300)).coerceAtLeast(30)
                if (!ok) {
                    BackendApiResult.Failure(msg, resp.httpCode, resp.latencyMs)
                } else {
                    BackendApiResult.Success(
                        data = BackendOtpSendResponse(
                            success = true,
                            message = msg,
                            channel = cleanChannel,
                            expiresInSeconds = expiresIn
                        ),
                        httpCode = resp.httpCode,
                        latencyMs = resp.latencyMs
                    )
                }
            }
        }
    }

    suspend fun verifyOtp(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        identifier: String,
        otpCode: String,
        channel: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendAuthTokenResponse> {
        val cleanId = identifier.trim()
        val cleanCode = otpCode.filter { it.isDigit() }
        if (cleanId.isEmpty()) {
            return BackendApiResult.Failure("Missing mobile number or email address.")
        }
        if (cleanCode.length != 6) {
            return BackendApiResult.Failure("Please enter the 6-digit OTP code.")
        }
        val cleanChannel = if (channel.equals("email", ignoreCase = true)) "email" else "sms"
        val payload = JSONObject().apply {
            put("identifier", cleanId)
            put("otp", cleanCode)
            put("code", cleanCode)
            put("channel", cleanChannel)
            if (cleanChannel == "sms") put("phone", cleanId) else put("email", cleanId)
        }
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_OTP_VERIFY, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val parsed = parseAuthTokenResponse(
                    json = resp.data,
                    fallbackIdentifier = cleanId,
                    fallbackProvider = if (cleanChannel == "sms") "backend_phone_otp" else "backend_email_otp"
                )
                if (parsed == null) {
                    BackendApiResult.Failure(
                        message = "Backend responded without a valid session token.",
                        httpCode = resp.httpCode,
                        latencyMs = resp.latencyMs
                    )
                } else {
                    BackendApiResult.Success(parsed, resp.httpCode, resp.latencyMs)
                }
            }
        }
    }

    suspend fun refreshSession(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        refreshToken: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendAuthTokenResponse> {
        val cleanRefresh = refreshToken.trim()
        if (cleanRefresh.isEmpty()) {
            return BackendApiResult.Failure("Missing refresh token.")
        }
        val payload = JSONObject().apply {
            put("refreshToken", cleanRefresh)
            put("refresh_token", cleanRefresh)
        }
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_SESSION_REFRESH, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val parsed = parseAuthTokenResponse(
                    json = resp.data,
                    fallbackIdentifier = "",
                    fallbackProvider = "backend_session_refresh"
                )
                if (parsed == null) {
                    BackendApiResult.Failure(
                        message = "Refresh response did not contain a valid session token.",
                        httpCode = resp.httpCode,
                        latencyMs = resp.latencyMs
                    )
                } else {
                    BackendApiResult.Success(parsed, resp.httpCode, resp.latencyMs)
                }
            }
        }
    }

    suspend fun verifySession(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        jwtToken: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<Boolean> {
        val cleanToken = jwtToken.trim()
        if (cleanToken.isEmpty()) {
            return BackendApiResult.Failure("No active session token to verify.")
        }
        return when (val resp = executeJsonRequest("GET", baseUrl, PATH_SESSION_VERIFY, null, cleanToken, timeoutMs)) {
            is BackendApiResult.Success -> {
                val valid = resp.data.optBoolean("valid", resp.data.optBoolean("authenticated", true))
                BackendApiResult.Success(valid, resp.httpCode, resp.latencyMs)
            }
            is BackendApiResult.Failure -> {
                // Live Railway v2.0.9 verifies sessions via GET /api/auth/me instead of /api/auth/session/verify
                if (resp.httpCode == 404) {
                    when (val meResp = executeJsonRequest("GET", baseUrl, PATH_AUTH_ME, null, cleanToken, timeoutMs)) {
                        is BackendApiResult.Success -> {
                            val hasUser = meResp.data.optJSONObject("user") != null ||
                                meResp.data.optBoolean("ok", false) ||
                                meResp.data.optBoolean("authenticated", false)
                            BackendApiResult.Success(hasUser, meResp.httpCode, meResp.latencyMs)
                        }
                        is BackendApiResult.Failure -> meResp
                    }
                } else {
                    resp
                }
            }
        }
    }

    suspend fun logout(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        jwtToken: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<Boolean> {
        val cleanToken = jwtToken.trim()
        if (cleanToken.isEmpty()) return BackendApiResult.Success(true, 200, 0L)
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_LOGOUT, JSONObject(), cleanToken, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> BackendApiResult.Success(true, resp.httpCode, resp.latencyMs)
        }
    }

    /**
     * Pure-Kotlin health signal evaluator so non-JSON/empty HTTP 200 responses are strictly
     * rejected both at runtime and in fast JVM unit tests.
     */
    fun parseHealthFields(
        hasExplicitHealthField: Boolean,
        okFlag: Boolean,
        healthyFlag: Boolean,
        rawStatus: String,
        quotaExhausted: Boolean,
        httpCode: Int,
        latencyMs: Long,
        version: String = "",
        serverTime: String = "",
        serverRole: String = "primary",
        freeUsageRemainingPct: Double = 100.0,
        secondaryConfigured: Boolean = false,
        serverMonitorState: String = "sleeping",
        sleepingEnginesCount: Int = 20
    ): BackendHealthResponse {
        if (!hasExplicitHealthField) {
            return BackendHealthResponse(
                healthy = false,
                status = "NON_JSON_RESPONSE",
                version = "",
                serverTime = "",
                httpCode = httpCode,
                latencyMs = latencyMs,
                serverRole = "unknown"
            )
        }
        val statusText = rawStatus.ifBlank { if (okFlag) "ok" else "unknown" }
        val isQuotaOut = quotaExhausted || statusText.equals("quota_exhausted", true)
        val healthy = !isQuotaOut && (
            okFlag ||
                healthyFlag ||
                statusText.equals("ok", true) ||
                statusText.equals("healthy", true)
            )
        return BackendHealthResponse(
            healthy = healthy,
            status = statusText,
            version = version,
            serverTime = serverTime,
            httpCode = httpCode,
            latencyMs = latencyMs,
            serverRole = serverRole,
            freeUsageRemainingPct = freeUsageRemainingPct,
            quotaExhausted = isQuotaOut,
            secondaryConfigured = secondaryConfigured,
            serverMonitorState = serverMonitorState,
            sleepingEnginesCount = sleepingEnginesCount
        )
    }

    /**
     * Parses a backend /api/health JSON payload strictly so empty/non-JSON HTTP 200 responses
     * (such as SPA HTML fallbacks or un-deployed "Hello World!" Worker stubs) are never
     * falsely reported as healthy/ONLINE.
     */
    fun parseHealthJson(
        json: JSONObject,
        httpCode: Int,
        latencyMs: Long
    ): BackendHealthResponse = parseHealthFields(
        hasExplicitHealthField = json.has("ok") || json.has("status") || json.has("healthy"),
        okFlag = json.optBoolean("ok", false),
        healthyFlag = json.optBoolean("healthy", false),
        rawStatus = json.optString("status"),
        quotaExhausted = json.optBoolean("quotaExhausted", false),
        httpCode = httpCode,
        latencyMs = latencyMs,
        version = json.optString("version").ifBlank { json.optString("appVersion", "") },
        serverTime = json.optString("timestamp").ifBlank { json.optString("time", "") },
        serverRole = json.optString("serverRole", "primary"),
        freeUsageRemainingPct = json.optDouble("freeUsageRemainingPct", 100.0),
        secondaryConfigured = json.optBoolean("secondaryConfigured", false),
        serverMonitorState = json.optString("serverMonitorState", "sleeping"),
        sleepingEnginesCount = json.optInt("sleepingEnginesCount", 20)
    )

    suspend fun checkHealth(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<BackendHealthResponse> {
        return when (val resp = executeJsonRequest("GET", baseUrl, PATH_HEALTH, null, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                BackendApiResult.Success(
                    data = parseHealthJson(resp.data, resp.httpCode, resp.latencyMs),
                    httpCode = resp.httpCode,
                    latencyMs = resp.latencyMs
                )
            }
        }
    }

    suspend fun fetchServerMetrics(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_METRICS, null, null, timeoutMs)

    suspend fun fetchCooperationStatus(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_COOPERATE_STATUS, null, null, timeoutMs)

    suspend fun runEngineTaskWithFailover(
        primaryBaseUrl: String,
        secondaryBaseUrl: String,
        preferSecondary: Boolean,
        engine: String,
        prompt: String,
        actionType: String = "",
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS,
        bearerToken: String? = null
    ): BackendApiResult<BackendEngineRunResponse> {
        val candidates = buildFailoverOrder(primaryBaseUrl, secondaryBaseUrl, preferSecondary)
        if (candidates.isEmpty()) {
            return BackendApiResult.Failure("No valid HTTPS server URL configured.")
        }
        val payload = JSONObject().apply {
            if (engine.isNotBlank()) put("engine", engine)
            put("prompt", prompt)
            if (actionType.isNotBlank()) put("actionType", actionType)
        }
        var lastFailure: BackendApiResult.Failure = BackendApiResult.Failure("No server responded.")
        candidates.forEachIndexed { idx, base ->
            val path = if (engine.equals("server_monitor", ignoreCase = true) && actionType.isBlank()) {
                PATH_MONITOR_TEST
            } else {
                PATH_ENGINES_RUN
            }
            when (val resp = executeJsonRequest("POST", base, path, payload, bearerToken, timeoutMs)) {
                is BackendApiResult.Success -> {
                    val json = resp.data
                    val apprObj = json.optJSONObject("approval")
                    return BackendApiResult.Success(
                        data = BackendEngineRunResponse(
                            ok = json.optBoolean("ok", true),
                            requiresApproval = json.optBoolean("requiresApproval", false),
                            approvalId = apprObj?.optString("id").orEmpty(),
                            approvalActionType = apprObj?.optString("actionType").orEmpty(),
                            approvalReason = apprObj?.optString("reason").orEmpty(),
                            engineUsed = json.optString("engineUsed", engine.ifBlank { "master_controller" }),
                            engineStateAfter = json.optString("engineStateAfter", "sleeping"),
                            answerText = json.optString("answerText", "Yes sir, task completed."),
                            servedByBaseUrl = base,
                            usedFailover = idx > 0
                        ),
                        httpCode = resp.httpCode,
                        latencyMs = resp.latencyMs
                    )
                }
                is BackendApiResult.Failure -> {
                    lastFailure = resp
                    if (!shouldFailoverOnFailure(resp)) {
                        return resp
                    }
                }
            }
        }
        return lastFailure
    }

    suspend fun approvePendingAction(
        baseUrl: String,
        approvalId: String,
        confirmed: Boolean,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<String> {
        val payload = JSONObject().apply {
            put("approvalId", approvalId)
            put("confirmed", confirmed)
        }
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_ACTIONS_APPROVE, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val msg = resp.data.optString("answerText").ifBlank {
                    if (confirmed) "Yes sir, action confirmed." else "Yes sir, action cancelled."
                }
                BackendApiResult.Success(msg, resp.httpCode, resp.latencyMs)
            }
        }
    }

    suspend fun runDesignTeamWithFailover(
        primaryBaseUrl: String,
        secondaryBaseUrl: String,
        preferSecondary: Boolean,
        prompt: String,
        agentIds: List<String>? = null,
        preferredFramework: String = "google_adk",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendDesignTeamResponse> {
        val candidates = buildFailoverOrder(primaryBaseUrl, secondaryBaseUrl, preferSecondary)
        if (candidates.isEmpty()) {
            return BackendApiResult.Failure("No valid HTTPS backend configured.")
        }
        val payload = JSONObject().apply {
            put("prompt", prompt.trim())
            put("preferredFramework", preferredFramework)
            if (!agentIds.isNullOrEmpty()) {
                val arr = org.json.JSONArray()
                agentIds.forEach { arr.put(it) }
                put("agentIds", arr)
            }
        }
        var lastFailure: BackendApiResult.Failure? = null
        for ((idx, base) in candidates.withIndex()) {
            when (val res = executeJsonRequest("POST", base, PATH_DESIGN_RUN, payload, null, timeoutMs)) {
                is BackendApiResult.Success -> {
                    val json = res.data
                    val cardsArr = json.optJSONArray("designs") ?: org.json.JSONArray()
                    val cards = buildList {
                        for (i in 0 until cardsArr.length()) {
                            val obj = cardsArr.optJSONObject(i) ?: continue
                            add(
                                BackendDesignCardDto(
                                    id = obj.optString("id", "des_$i"),
                                    agentId = obj.optString("agentId", "designer_agent"),
                                    agentName = obj.optString("agentName", "Design Agent"),
                                    urduLabel = obj.optString("urduLabel", "ڈیزائن ایجنٹ"),
                                    category = obj.optString("category", "visual"),
                                    title = obj.optString("title", "Design"),
                                    summary = obj.optString("summary", ""),
                                    assetPrompt = obj.optString("assetPrompt", ""),
                                    specJson = obj.optString("specJson", "{}"),
                                    copyText = obj.optString("copyText", ""),
                                    mode = obj.optString("mode", "adk_blueprint")
                                )
                            )
                        }
                    }
                    val errsArr = json.optJSONArray("errors")
                    val errText = if (errsArr != null && errsArr.length() > 0) {
                        (0 until errsArr.length()).mapNotNull { errsArr.optString(it).takeIf(String::isNotBlank) }.joinToString(" | ")
                    } else ""
                    return BackendApiResult.Success(
                        data = BackendDesignTeamResponse(
                            ok = json.optBoolean("ok", cards.isNotEmpty()),
                            frameworkUsed = json.optString("frameworkUsed", preferredFramework),
                            coreModel = json.optString("coreModel", "gemini-3.5-flash-lite"),
                            usedFailover = idx > 0 || json.optBoolean("usedFailover", false),
                            switchoverNote = json.optString("switchoverNote", ""),
                            errorNote = errText,
                            spokenSummary = json.optString("spokenSummary", ""),
                            cards = cards,
                            servedByBaseUrl = base
                        ),
                        httpCode = res.httpCode,
                        latencyMs = res.latencyMs
                    )
                }
                is BackendApiResult.Failure -> {
                    lastFailure = res
                    if (!shouldFailoverOnFailure(res)) {
                        return res
                    }
                }
            }
        }
        return lastFailure ?: BackendApiResult.Failure("All backend servers failed for design team.")
    }

    data class RemoteEngineDescriptor(
        val id: String,
        val name: String,
        val serverLocation: String,
        val availability: String,
        val healthStatus: String,
        val remotelyAccessible: Boolean
    )

    data class BackendRegistrySnapshot(
        val serverRole: String,
        val ecosystemTotalCount: Int,
        val secondaryConfigured: Boolean,
        val secondaryHealthy: Boolean,
        val geminiConfigured: Boolean,
        val rdiStatus: String,
        val rFilterStatus: String,
        val engines: List<RemoteEngineDescriptor>
    )

    suspend fun fetchEngineRegistry(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<BackendRegistrySnapshot> {
        return when (val resp = executeJsonRequest("GET", baseUrl, PATH_REGISTRY, null, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val json = resp.data
                val arr = json.optJSONArray("engines") ?: org.json.JSONArray()
                val engines = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            RemoteEngineDescriptor(
                                id = obj.optString("id"),
                                name = obj.optString("name", obj.optString("id")),
                                serverLocation = obj.optString("serverLocation", "unknown"),
                                availability = obj.optString("availability", "unknown"),
                                healthStatus = obj.optString("healthStatus", "unknown"),
                                remotelyAccessible = obj.optBoolean("remotelyAccessible", false)
                            )
                        )
                    }
                }
                val integrations = json.optJSONObject("integrations")
                BackendApiResult.Success(
                    data = BackendRegistrySnapshot(
                        serverRole = json.optString("serverRole", "unknown"),
                        ecosystemTotalCount = json.optInt("ecosystemTotalCount", engines.size),
                        secondaryConfigured = json.optBoolean("secondaryConfigured", false),
                        secondaryHealthy = json.optBoolean("secondaryHealthy", false),
                        geminiConfigured = json.optBoolean("geminiConfigured", false),
                        rdiStatus = integrations?.optJSONObject("rdi")?.optString("status", "NOT_INSTALLED") ?: "NOT_INSTALLED",
                        rFilterStatus = integrations?.optJSONObject("rFilter")?.optString("status", "NOT_INSTALLED") ?: "NOT_INSTALLED",
                        engines = engines
                    ),
                    httpCode = resp.httpCode,
                    latencyMs = resp.latencyMs
                )
            }
        }
    }

    suspend fun fetchDiagnosticsSummary(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_DIAGNOSTICS_SUMMARY, null, null, timeoutMs)

    suspend fun borrowRemoteEngineWithFailover(
        serverUrls: List<String>,
        engine: String,
        prompt: String,
        taskId: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<BackendEngineRunResponse> {
        val validCandidates = serverUrls.mapNotNull { validateHttpsBaseUrl(it) }.distinct()
        if (validCandidates.isEmpty()) {
            return BackendApiResult.Failure("No valid HTTPS server URLs configured for borrowing.")
        }
        val payload = JSONObject().apply {
            put("engine", engine)
            put("prompt", prompt)
            put("taskId", taskId)
        }
        var lastFailure: BackendApiResult.Failure = BackendApiResult.Failure("No server responded.")
        validCandidates.forEachIndexed { idx, base ->
            when (val resp = executeJsonRequest("POST", base, PATH_BORROW_RUN, payload, null, timeoutMs)) {
                is BackendApiResult.Success -> {
                    val json = resp.data
                    val apprObj = json.optJSONObject("approval")
                    return BackendApiResult.Success(
                        data = BackendEngineRunResponse(
                            ok = json.optBoolean("ok", true),
                            requiresApproval = json.optBoolean("requiresApproval", false),
                            approvalId = apprObj?.optString("id").orEmpty(),
                            approvalActionType = apprObj?.optString("action").orEmpty(),
                            approvalReason = json.optString("combinedText").orEmpty(),
                            engineUsed = json.optString("engineUsed", engine),
                            engineStateAfter = "sleeping",
                            answerText = firstNonBlank(
                                json.optString("answerText"),
                                json.optString("output"),
                                json.optString("combinedText"),
                                "Task completed."
                            ),
                            servedByBaseUrl = base,
                            usedFailover = idx > 0
                        ),
                        httpCode = resp.httpCode,
                        latencyMs = resp.latencyMs
                    )
                }
                is BackendApiResult.Failure -> {
                    lastFailure = resp
                    if (!shouldFailoverOnFailure(resp)) {
                        return resp
                    }
                }
            }
        }
        return lastFailure
    }

    suspend fun fetchServerConfig(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        jwtToken: String?,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendServerConfig> {
        return when (val resp = executeJsonRequest("GET", baseUrl, PATH_SERVER_CONFIG, null, jwtToken, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val json = resp.data
                val configObj = json.optJSONObject("config") ?: json
                BackendApiResult.Success(
                    data = BackendServerConfig(
                        activeTextModel = configObj.optString("activeTextModel", ""),
                        activeLiveModel = configObj.optString("activeLiveModel", ""),
                        requestTimeoutMs = clampTimeoutMs(
                            configObj.optInt("requestTimeoutMs", DEFAULT_TIMEOUT_MS)
                        ),
                        autoHealthCheckEnabled = configObj.optBoolean("autoHealthCheckEnabled", true),
                        autoFailoverEnabled = configObj.optBoolean("autoFailoverEnabled", true),
                        secondaryBaseUrl = configObj.optString("secondaryBaseUrl", ""),
                        notes = configObj.optString("notes", "")
                    ),
                    httpCode = resp.httpCode,
                    latencyMs = resp.latencyMs
                )
            }
        }
    }

    suspend fun updateServerConfig(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        jwtToken: String?,
        config: BackendServerConfig,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendServerConfig> {
        val payload = JSONObject().apply {
            put("activeTextModel", config.activeTextModel)
            put("activeLiveModel", config.activeLiveModel)
            put("requestTimeoutMs", clampTimeoutMs(config.requestTimeoutMs))
            put("autoHealthCheckEnabled", config.autoHealthCheckEnabled)
            put("autoFailoverEnabled", config.autoFailoverEnabled)
            if (config.secondaryBaseUrl.isNotBlank()) {
                val validSec = validateHttpsBaseUrl(config.secondaryBaseUrl)
                if (validSec != null) put("secondaryBaseUrl", validSec)
            }
            if (config.notes.isNotBlank()) put("notes", config.notes.take(300))
        }
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_SERVER_CONFIG, payload, jwtToken, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val json = resp.data
                val configObj = json.optJSONObject("config") ?: json
                BackendApiResult.Success(
                    data = BackendServerConfig(
                        activeTextModel = configObj.optString("activeTextModel", config.activeTextModel),
                        activeLiveModel = configObj.optString("activeLiveModel", config.activeLiveModel),
                        requestTimeoutMs = clampTimeoutMs(
                            configObj.optInt("requestTimeoutMs", config.requestTimeoutMs)
                        ),
                        autoHealthCheckEnabled = configObj.optBoolean(
                            "autoHealthCheckEnabled",
                            config.autoHealthCheckEnabled
                        ),
                        autoFailoverEnabled = configObj.optBoolean("autoFailoverEnabled", config.autoFailoverEnabled),
                        secondaryBaseUrl = configObj.optString("secondaryBaseUrl", config.secondaryBaseUrl),
                        notes = configObj.optString("notes", config.notes)
                    ),
                    httpCode = resp.httpCode,
                    latencyMs = resp.latencyMs
                )
            }
        }
    }

    /**
     * Exposed as internal so Robolectric unit tests can verify JSON token parsing directly.
     */
    internal fun parseAuthTokenResponse(
        json: JSONObject,
        fallbackIdentifier: String,
        fallbackProvider: String
    ): BackendAuthTokenResponse? {
        val nested = json.optJSONObject("session") ?: json.optJSONObject("data")
        val jwt = firstNonBlank(
            json.optString("jwtToken"),
            json.optString("sessionToken"),
            json.optString("session_token"),
            json.optString("accessToken"),
            json.optString("access_token"),
            json.optString("token"),
            nested?.optString("jwtToken"),
            nested?.optString("sessionToken"),
            nested?.optString("session_token"),
            nested?.optString("accessToken"),
            nested?.optString("token")
        )
        if (jwt.isBlank()) return null

        val refresh = firstNonBlank(
            json.optString("refreshToken"),
            json.optString("refresh_token"),
            nested?.optString("refreshToken"),
            nested?.optString("refresh_token")
        )

        val userObj = json.optJSONObject("user") ?: nested?.optJSONObject("user")
        val identifier = firstNonBlank(
            userObj?.optString("identifier"),
            userObj?.optString("email"),
            userObj?.optString("phone"),
            json.optString("identifier"),
            fallbackIdentifier
        )
        val uid = firstNonBlank(
            userObj?.optString("uid"),
            userObj?.optString("id"),
            json.optString("uid"),
            if (identifier.isNotBlank()) "usr_${identifier.hashCode().toUInt()}" else ""
        )
        val displayName = firstNonBlank(
            userObj?.optString("displayName"),
            userObj?.optString("name"),
            json.optString("displayName"),
            identifier.substringBefore("@").ifBlank { "Azam Sir" }
        )
        val provider = firstNonBlank(
            json.optString("provider"),
            fallbackProvider
        )
        val expiresInSec = json.optLong("expiresInSeconds", json.optLong("expires_in", 3_600L)).coerceAtLeast(60L)
        val expiresAt = json.optLong("expiresAtEpochMs", 0L).takeIf { it > System.currentTimeMillis() }
            ?: (System.currentTimeMillis() + expiresInSec * 1_000L)

        return BackendAuthTokenResponse(
            jwtToken = jwt,
            refreshToken = refresh,
            uid = uid.ifBlank { "usr_azam" },
            identifier = identifier,
            displayName = displayName,
            provider = provider,
            expiresAtEpochMs = expiresAt,
            isOnboardingComplete = json.optBoolean("isOnboardingComplete", true),
            skipExtraScreens = json.optBoolean("skipExtraScreens", true)
        )
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private suspend fun executeJsonRequest(
        method: String,
        rawBaseUrl: String,
        path: String,
        body: JSONObject?,
        bearerToken: String?,
        timeoutMs: Int
    ): BackendApiResult<JSONObject> = withContext(Dispatchers.IO) {
        val validBase = validateHttpsBaseUrl(rawBaseUrl)
            ?: return@withContext BackendApiResult.Failure("Invalid backend URL. Use a public https:// address.")
        val safeTimeout = clampTimeoutMs(timeoutMs)
        val fullUrl = "$validBase$path"
        val started = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            val url = URL(fullUrl)
            if (!isResolvedHostSafe(url.host)) {
                return@withContext BackendApiResult.Failure("Blocked private or loopback backend host.")
            }
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = safeTimeout
                readTimeout = safeTimeout
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Rani-Client", "android")
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    val bytes = body.toString().toByteArray(StandardCharsets.UTF_8)
                    setFixedLengthStreamingMode(bytes.size)
                    outputStream.use { it.write(bytes) }
                }
            }
            val code = conn.responseCode
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val stream: InputStream? = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawText = stream?.use { readBounded(it, maxChars = 64 * 1024) }.orEmpty()
            val json = try {
                if (rawText.trim().startsWith("{")) JSONObject(rawText) else JSONObject()
            } catch (_: Exception) {
                JSONObject()
            }
            if (code in 200..299) {
                BackendApiResult.Success(json, code, latency)
            } else {
                val errMsg = firstNonBlank(
                    json.optString("error"),
                    json.optString("message"),
                    "Backend returned HTTP $code"
                )
                BackendApiResult.Failure(
                    message = redactSensitiveTokens(errMsg),
                    httpCode = code,
                    latencyMs = latency,
                    isNetworkOrTimeout = false
                )
            }
        } catch (e: java.net.SocketTimeoutException) {
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            BackendApiResult.Failure(
                message = "Backend timed out after ${safeTimeout / 1000}s ($validBase).",
                httpCode = 0,
                latencyMs = latency,
                isNetworkOrTimeout = true
            )
        } catch (e: java.io.IOException) {
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            BackendApiResult.Failure(
                message = "Backend unreachable (${e.javaClass.simpleName}).",
                httpCode = 0,
                latencyMs = latency,
                isNetworkOrTimeout = true
            )
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            BackendApiResult.Failure(
                message = e.localizedMessage?.take(140) ?: "Backend request failed.",
                httpCode = 0,
                latencyMs = latency,
                isNetworkOrTimeout = true
            )
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
                // Ignore disconnect error.
            }
        }
    }

    suspend fun fetchCollectiveMemoryStatus(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS,
        bearerToken: String? = null
    ): BackendApiResult<String> = withContext(Dispatchers.IO) {
        val cleanBase = validateHttpsBaseUrl(baseUrl)
            ?: return@withContext BackendApiResult.Failure("Invalid HTTPS backend URL.")
        val primary = getJsonEndpoint(
            baseUrl = cleanBase,
            path = "/api/memory/status",
            timeoutMs = timeoutMs,
            maxChars = 8192,
            bearerToken = bearerToken,
            parser = ::parseRemoteMemorySnapshotJson
        )
        if (primary is BackendApiResult.Success) {
            return@withContext BackendApiResult.Success(
                "REMOTE_${primary.data.overall}_(${primary.data.storageDriver})",
                primary.httpCode,
                primary.latencyMs
            )
        }
        val primaryFail = primary as BackendApiResult.Failure
        if (primaryFail.httpCode == 404) {
            // Live Railway v2.0.9 serves collective memory health at /api/mastermind/collective/status
            val v2 = getJsonEndpoint(
                baseUrl = cleanBase,
                path = PATH_MASTERMIND_COLLECTIVE_STATUS,
                timeoutMs = timeoutMs,
                maxChars = 16384,
                bearerToken = bearerToken,
                parser = ::parseRemoteMemorySnapshotJson
            )
            if (v2 is BackendApiResult.Success) {
                return@withContext BackendApiResult.Success(
                    "REMOTE_${v2.data.overall}_(${v2.data.storageDriver})",
                    v2.httpCode,
                    v2.latencyMs
                )
            }
            val v2Fail = v2 as BackendApiResult.Failure
            return@withContext BackendApiResult.Failure(
                message = v2Fail.message,
                httpCode = v2Fail.httpCode,
                latencyMs = v2Fail.latencyMs,
                isNetworkOrTimeout = v2Fail.isNetworkOrTimeout
            )
        }
        BackendApiResult.Failure(
            message = primaryFail.message,
            httpCode = primaryFail.httpCode,
            latencyMs = primaryFail.latencyMs,
            isNetworkOrTimeout = primaryFail.isNetworkOrTimeout
        )
    }

    data class RemoteMemorySnapshot(
        val overall: String,
        val storageDriver: String,
        val persistent: Boolean,
        val ltmActive: Int,
        val ltmPending: Int,
        val turns: Int,
        val contexts: Int,
        val reflections: Int,
        val openConflicts: Int,
        val orchestrations: Int,
        val timestamp: String
    )

    data class RemoteEngineEntry(
        val id: String,
        val name: String,
        val state: String,
        val runs: Int,
        val lastSummary: String
    )

    data class RemoteEnginesSnapshot(
        val policy: String,
        val totalEngines: Int,
        val activeEngines: List<String>,
        val sleepingEngines: List<String>,
        val engines: List<RemoteEngineEntry>
    )

    data class RemoteTeamTalkMessage(
        val id: String,
        val fromId: String,
        val toId: String,
        val kind: String,
        val text: String,
        val timestamp: String
    )

    data class RemoteTeamTalkSnapshot(
        val countBadge: String,
        val runningCount: Int,
        val totalCount: Int,
        val failedCount: Int,
        val messages: List<RemoteTeamTalkMessage>
    )

    fun parseRemoteMemorySnapshotJson(rawBody: String): RemoteMemorySnapshot? {
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            val json = JSONObject(trimmed)
            // Legacy schema: /api/memory/status
            if (json.has("storageDriver") && json.has("overall")) {
                val counts = json.optJSONObject("counts")
                return RemoteMemorySnapshot(
                    overall = json.optString("overall", "UNKNOWN"),
                    storageDriver = json.optString("storageDriver", "unknown"),
                    persistent = json.optBoolean("persistent", false),
                    ltmActive = counts?.optInt("ltmActive", 0) ?: 0,
                    ltmPending = counts?.optInt("ltmPending", 0) ?: 0,
                    turns = counts?.optInt("turns", 0) ?: 0,
                    contexts = counts?.optInt("contexts", 0) ?: 0,
                    reflections = counts?.optInt("reflections", 0) ?: 0,
                    openConflicts = counts?.optInt("openConflicts", 0) ?: 0,
                    orchestrations = counts?.optInt("orchestrations", 0) ?: 0,
                    timestamp = json.optString("timestamp", "")
                )
            }
            // Live Railway v2.0.9 schema: /api/mastermind/collective/status
            val layers = json.optJSONArray("layers")
            val storage = json.optJSONObject("storage")
            val pipeline = json.optJSONObject("pipeline")
            if (layers != null || storage != null || pipeline != null) {
                var ltmActive = 0
                var ltmPending = 0
                var turns = 0
                var contexts = 0
                var reflections = 0
                var openConflicts = 0
                if (layers != null) {
                    for (i in 0 until layers.length()) {
                        val layer = layers.optJSONObject(i) ?: continue
                        val m = layer.optJSONObject("metrics") ?: continue
                        when (layer.optString("id", "")) {
                            "long_term" -> {
                                ltmActive = m.optInt("approvedMemories", m.optInt("totalMemories", 0))
                                val total = m.optInt("totalMemories", ltmActive)
                                ltmPending = (total - ltmActive).coerceAtLeast(0)
                                openConflicts = m.optInt("unresolvedConflicts", 0)
                            }
                            "conversational" -> turns = m.optInt("totalTurns", 0)
                            "contextual" -> contexts = m.optInt("constraintsCount", 0)
                            "reasoning_reflection", "reasoning" -> reflections = m.optInt("reflectionsCount", m.optInt("verifiedLessons", 0))
                        }
                    }
                }
                val driver = when {
                    storage?.optBoolean("cloudFirestoreConnected", false) == true -> "firestore"
                    storage?.optBoolean("backupReady", false) == true -> "server_local_json"
                    !storage?.optString("mainDbFile", "").isNullOrBlank() -> "server_local_json"
                    else -> "railway_v2"
                }
                val statusLabel = when (json.optString("status", "").lowercase()) {
                    "done", "ok", "healthy", "active" -> "HEALTHY"
                    "degraded", "partial" -> "DEGRADED"
                    else -> json.optString("status", "UNKNOWN").uppercase()
                }
                return RemoteMemorySnapshot(
                    overall = statusLabel,
                    storageDriver = driver,
                    persistent = storage?.optBoolean("backupReady", false) == true ||
                        storage?.optBoolean("cloudFirestoreConnected", false) == true,
                    ltmActive = ltmActive,
                    ltmPending = ltmPending,
                    turns = turns,
                    contexts = contexts,
                    reflections = reflections,
                    openConflicts = openConflicts,
                    orchestrations = pipeline?.optInt("runsCount", 0) ?: 0,
                    timestamp = json.optString("checkedAt", json.optString("timestamp", ""))
                )
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun parseRemoteEnginesSnapshotJson(rawBody: String): RemoteEnginesSnapshot? {
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            val json = JSONObject(trimmed)
            val arr = json.optJSONArray("engines") ?: return null
            val engines = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    val stateVal = o.optString("state", o.optString("status", "sleeping"))
                    val runsVal = if (o.has("runs")) o.optInt("runs", 0) else o.optInt("wakeCount", 0)
                    val summaryVal = o.optString("lastSummary", "").ifBlank {
                        o.optString("lastError", "").takeIf { it.isNotBlank() && it != "null" }
                            ?: o.optString("lastStatus", "")
                    }
                    add(
                        RemoteEngineEntry(
                            id = id,
                            name = o.optString("name", id),
                            state = stateVal,
                            runs = runsVal,
                            lastSummary = summaryVal
                        )
                    )
                }
            }
            val activeArr = json.optJSONArray("activeEngines")
            val active = if (activeArr != null) {
                buildList {
                    for (i in 0 until activeArr.length()) {
                        activeArr.optString(i, "").takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            } else {
                engines.filter {
                    it.state.equals("active", true) ||
                        it.state.equals("running", true) ||
                        it.state.equals("awake", true)
                }.map { it.id }
            }
            val sleepingArr = json.optJSONArray("sleepingEngines")
            val sleeping = if (sleepingArr != null) {
                buildList {
                    for (i in 0 until sleepingArr.length()) {
                        sleepingArr.optString(i, "").takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            } else {
                engines.filter { it.id !in active }.map { it.id }
            }
            RemoteEnginesSnapshot(
                policy = json.optString("policy", "wake_only_needed_sleep_after_work"),
                totalEngines = json.optInt("totalEngines", engines.size),
                activeEngines = active,
                sleepingEngines = sleeping,
                engines = engines
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseRemoteTeamTalkSnapshotJson(rawBody: String): RemoteTeamTalkSnapshot? {
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            val json = JSONObject(trimmed)
            // Legacy schema: /api/team-talk
            if (json.has("totalCount") || json.has("countBadge")) {
                val msgArr = json.optJSONArray("messages")
                val msgs = buildList {
                    if (msgArr != null) {
                        for (i in 0 until minOf(msgArr.length(), 25)) {
                            val o = msgArr.optJSONObject(i) ?: continue
                            add(
                                RemoteTeamTalkMessage(
                                    id = o.optString("id", "btt_$i"),
                                    fromId = o.optString("fromId", "unknown"),
                                    toId = o.optString("toId", "ALL"),
                                    kind = o.optString("kind", "STATUS"),
                                    text = o.optString("text", ""),
                                    timestamp = o.optString("timestamp", "")
                                )
                            )
                        }
                    }
                }
                return RemoteTeamTalkSnapshot(
                    countBadge = json.optString("countBadge", "0 of 0 running"),
                    runningCount = json.optInt("runningCount", 0),
                    totalCount = json.optInt("totalCount", 0),
                    failedCount = json.optInt("failedCount", 0),
                    messages = msgs
                )
            }
            // Live Railway v2.0.9 schema: /api/command-centre/status
            val teamArr = json.optJSONArray("fiveCoreTeam") ?: return null
            var running = 0
            var failed = 0
            val msgs = buildList {
                for (i in 0 until teamArr.length()) {
                    val o = teamArr.optJSONObject(i) ?: continue
                    val state = o.optString("state", "sleeping").lowercase()
                    if (state == "running" || state == "active" || state == "working") running += 1
                    if (state == "error" || state == "failed") failed += 1
                    val lastMsg = o.optString("lastMessage", "").takeIf { it.isNotBlank() && it != "null" }
                    if (lastMsg != null) {
                        add(
                            RemoteTeamTalkMessage(
                                id = o.optString("id", "cc_$i"),
                                fromId = o.optString("id", "unknown"),
                                toId = "ALL",
                                kind = o.optString("roleLabel", "STATUS").uppercase(),
                                text = lastMsg,
                                timestamp = o.optString("updatedAt", json.optString("checkedAt", ""))
                            )
                        )
                    }
                }
            }
            val total = teamArr.length()
            RemoteTeamTalkSnapshot(
                countBadge = "$running of $total running",
                runningCount = running,
                totalCount = total,
                failedCount = failed,
                messages = msgs
            )
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <T> getJsonEndpoint(
        baseUrl: String,
        path: String,
        timeoutMs: Int,
        maxChars: Int,
        bearerToken: String? = null,
        parser: (String) -> T?
    ): BackendApiResult<T> = withContext(Dispatchers.IO) {
        val cleanBase = validateHttpsBaseUrl(baseUrl)
            ?: return@withContext BackendApiResult.Failure("Invalid HTTPS backend URL.")
        val started = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$cleanBase$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
                readTimeout = timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Rani-Client", "chhoti-rani-android")
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
                }
            }
            val code = conn.responseCode
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { readBounded(it, maxChars) }.orEmpty()
            if (code in 200..299) {
                val parsed = parser(body)
                if (parsed != null) {
                    return@withContext BackendApiResult.Success(parsed, code, latency)
                }
                return@withContext BackendApiResult.Failure(
                    message = "NON_JSON_OR_OLD_DEPLOY",
                    httpCode = code,
                    latencyMs = latency
                )
            }
            val errDetail = try {
                if (body.trim().startsWith("{")) {
                    val j = JSONObject(body)
                    redactSensitiveTokens(j.optString("error").ifBlank { j.optString("message") })
                } else ""
            } catch (_: Exception) { "" }
            BackendApiResult.Failure(
                message = errDetail.ifBlank { "HTTP $code" },
                httpCode = code,
                latencyMs = latency
            )
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            BackendApiResult.Failure(
                message = redactSensitiveTokens(e.localizedMessage?.take(120) ?: "Unreachable"),
                httpCode = 0,
                latencyMs = latency,
                isNetworkOrTimeout = true
            )
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    suspend fun checkStatusAlias(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<BackendHealthResponse> = when (
        val resp = executeJsonRequest("GET", baseUrl, PATH_STATUS, null, null, timeoutMs)
    ) {
        is BackendApiResult.Failure -> resp
        is BackendApiResult.Success -> BackendApiResult.Success(
            parseHealthJson(resp.data, resp.httpCode, resp.latencyMs),
            resp.httpCode,
            resp.latencyMs
        )
    }

    suspend fun checkAuthMe(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest(
        method = "GET",
        rawBaseUrl = baseUrl,
        path = PATH_AUTH_ME,
        body = null,
        bearerToken = bearerToken,
        timeoutMs = timeoutMs
    )

    suspend fun fetchRemoteMemoryLtm(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest(
        method = "GET",
        rawBaseUrl = baseUrl,
        path = PATH_MEMORY_LTM,
        body = null,
        bearerToken = bearerToken,
        timeoutMs = timeoutMs
    )

    suspend fun checkGmailOAuthStatus(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest(
        method = "GET",
        rawBaseUrl = baseUrl,
        path = PATH_GMAIL_STATUS,
        body = null,
        bearerToken = bearerToken,
        timeoutMs = timeoutMs
    )

    suspend fun listGmailInbox(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        query: String = "",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<JSONObject> {
        val safePath = if (query.isBlank()) PATH_GMAIL_INBOX
        else "$PATH_GMAIL_INBOX?q=${java.net.URLEncoder.encode(query.take(120), "UTF-8")}"
        return executeJsonRequest("GET", baseUrl, safePath, null, bearerToken, timeoutMs)
    }

    suspend fun sendGmailAuthorized(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        toEmail: String,
        subject: String,
        bodyText: String,
        userConfirmed: Boolean,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<JSONObject> {
        if (!userConfirmed) {
            return BackendApiResult.Failure("User authorization required before sending Gmail.")
        }
        if (toEmail.isBlank() || !toEmail.contains("@")) {
            return BackendApiResult.Failure("Invalid recipient email address.")
        }
        val payload = JSONObject().apply {
            put("to", toEmail.trim())
            put("subject", subject.trim())
            put("body", bodyText.trim())
            put("userConfirmed", true)
        }
        return executeJsonRequest("POST", baseUrl, PATH_GMAIL_SEND, payload, bearerToken, timeoutMs)
    }

    suspend fun checkWhatsAppCloudStatus(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest(
        method = "GET",
        rawBaseUrl = baseUrl,
        path = PATH_WHATSAPP_STATUS,
        body = null,
        bearerToken = bearerToken,
        timeoutMs = timeoutMs
    )

    suspend fun sendWhatsAppViaCloudApi(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        toPhone: String,
        message: String,
        userConfirmed: Boolean,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<JSONObject> {
        if (!userConfirmed) {
            return BackendApiResult.Failure("User authorization required before sending WhatsApp via Cloud API.")
        }
        val cleanPhone = toPhone.filter { it.isDigit() || it == '+' }
        if (cleanPhone.length < 7) {
            return BackendApiResult.Failure("Valid international phone number required for WhatsApp Cloud API.")
        }
        val payload = JSONObject().apply {
            put("to", cleanPhone)
            put("message", message.trim())
            put("userConfirmed", true)
        }
        return executeJsonRequest("POST", baseUrl, PATH_WHATSAPP_SEND, payload, bearerToken, timeoutMs)
    }

    suspend fun fetchRemoteMemorySnapshot(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS,
        bearerToken: String? = null
    ): BackendApiResult<RemoteMemorySnapshot> {
        val primary = getJsonEndpoint(
            baseUrl = baseUrl,
            path = "/api/memory/status",
            timeoutMs = timeoutMs,
            maxChars = 8192,
            bearerToken = bearerToken,
            parser = ::parseRemoteMemorySnapshotJson
        )
        if (primary is BackendApiResult.Failure && primary.httpCode == 404) {
            return getJsonEndpoint(
                baseUrl = baseUrl,
                path = PATH_MASTERMIND_COLLECTIVE_STATUS,
                timeoutMs = timeoutMs,
                maxChars = 16384,
                bearerToken = bearerToken,
                parser = ::parseRemoteMemorySnapshotJson
            )
        }
        return primary
    }

    suspend fun fetchRemoteEnginesSnapshot(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS,
        bearerToken: String? = null
    ): BackendApiResult<RemoteEnginesSnapshot> {
        val primary = getJsonEndpoint(
            baseUrl = baseUrl,
            path = PATH_ENGINES_STATUS,
            timeoutMs = timeoutMs,
            maxChars = 24576,
            bearerToken = bearerToken,
            parser = ::parseRemoteEnginesSnapshotJson
        )
        if (primary is BackendApiResult.Failure && primary.httpCode == 404) {
            return getJsonEndpoint(
                baseUrl = baseUrl,
                path = PATH_MASTERMIND_REGISTRY,
                timeoutMs = timeoutMs,
                maxChars = 24576,
                bearerToken = bearerToken,
                parser = ::parseRemoteEnginesSnapshotJson
            )
        }
        return primary
    }

    suspend fun fetchRemoteTeamTalkSnapshot(
        baseUrl: String,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS,
        bearerToken: String? = null
    ): BackendApiResult<RemoteTeamTalkSnapshot> {
        val primary = getJsonEndpoint(
            baseUrl = baseUrl,
            path = "/api/team-talk",
            timeoutMs = timeoutMs,
            maxChars = 16384,
            bearerToken = bearerToken,
            parser = ::parseRemoteTeamTalkSnapshotJson
        )
        if (primary is BackendApiResult.Failure && primary.httpCode == 404) {
            return getJsonEndpoint(
                baseUrl = baseUrl,
                path = PATH_COMMAND_CENTRE_STATUS,
                timeoutMs = timeoutMs,
                maxChars = 16384,
                bearerToken = bearerToken,
                parser = ::parseRemoteTeamTalkSnapshotJson
            )
        }
        return primary
    }

    suspend fun fetchPublicConfig(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest(
        method = "GET",
        rawBaseUrl = baseUrl,
        path = PATH_CONFIG_PUBLIC,
        body = null,
        bearerToken = null,
        timeoutMs = timeoutMs
    )

    suspend fun loginWithEmailPassword(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        email: String,
        password: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendAuthTokenResponse> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            return BackendApiResult.Failure("Email and password are required.")
        }
        val payload = JSONObject().apply {
            put("email", cleanEmail)
            put("password", password)
        }
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_AUTH_LOGIN, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val parsed = parseAuthTokenResponse(resp.data, cleanEmail, "railway_email_password")
                if (parsed == null) {
                    BackendApiResult.Failure("Backend responded without a session token.", resp.httpCode, resp.latencyMs)
                } else {
                    BackendApiResult.Success(parsed, resp.httpCode, resp.latencyMs)
                }
            }
        }
    }

    /**
     * Exchanges a verified Firebase ID token with Big Rani's Railway backend
     * (`POST /api/auth/firebase`) and returns the backend-issued session token.
     * Never logs or leaks the raw Firebase ID token in error messages.
     */
    suspend fun exchangeFirebaseIdToken(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        firebaseIdToken: String,
        fallbackIdentifier: String = "",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<BackendAuthTokenResponse> {
        val cleanIdToken = firebaseIdToken.trim()
        if (cleanIdToken.isBlank()) {
            return BackendApiResult.Failure("Firebase ID token is empty.")
        }
        val payload = JSONObject().put("idToken", cleanIdToken)
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_AUTH_FIREBASE, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val parsed = parseAuthTokenResponse(resp.data, fallbackIdentifier, "firebase_google")
                if (parsed == null) {
                    BackendApiResult.Failure(
                        "Backend /api/auth/firebase responded without a session token.",
                        resp.httpCode,
                        resp.latencyMs
                    )
                } else {
                    BackendApiResult.Success(parsed, resp.httpCode, resp.latencyMs)
                }
            }
        }
    }

    suspend fun startGuestSession(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        name: String = "Chhoti Rani",
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<BackendAuthTokenResponse> {
        val payload = JSONObject().put("name", name.trim().ifBlank { "Friend" })
        return when (val resp = executeJsonRequest("POST", baseUrl, PATH_AUTH_GUEST, payload, null, timeoutMs)) {
            is BackendApiResult.Failure -> resp
            is BackendApiResult.Success -> {
                val parsed = parseAuthTokenResponse(resp.data, "guest", "railway_guest")
                if (parsed == null) {
                    BackendApiResult.Failure("Guest auth returned no token.", resp.httpCode, resp.latencyMs)
                } else {
                    BackendApiResult.Success(parsed, resp.httpCode, resp.latencyMs)
                }
            }
        }
    }

    suspend fun fetchMasterMindStatus(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_MASTERMIND_STATUS, null, bearerToken, timeoutMs)

    suspend fun fetchMasterMindRegistry(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_MASTERMIND_REGISTRY, null, bearerToken, timeoutMs)

    suspend fun fetchMasterMindCollectiveStatus(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_MASTERMIND_COLLECTIVE_STATUS, null, bearerToken, timeoutMs)

    suspend fun fetchCommandCentreStatusLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_COMMAND_CENTRE_STATUS, null, bearerToken, timeoutMs)

    suspend fun fetchMemoriesLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_MEMORY_ROOT, null, bearerToken, timeoutMs)

    suspend fun syncMemoriesLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        memories: org.json.JSONArray,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<JSONObject> {
        val payload = JSONObject().put("memories", memories)
        return executeJsonRequest("POST", baseUrl, PATH_MEMORY_SYNC, payload, bearerToken, timeoutMs)
    }

    suspend fun executeMasterMindTask(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        agent: String,
        task: String,
        authorized: Boolean,
        customPrompt: String = "",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<JSONObject> {
        if (!authorized) {
            return BackendApiResult.Failure("Owner authorization required before executing Master Mind task.")
        }
        val payload = JSONObject().apply {
            put("agent", agent.trim())
            put("task", task.trim())
            put("authorized", true)
            if (customPrompt.isNotBlank()) put("customPrompt", customPrompt.trim())
        }
        return executeJsonRequest("POST", baseUrl, PATH_MASTERMIND_EXECUTE, payload, bearerToken, timeoutMs)
    }

    suspend fun fetchIntegrationsLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_INTEGRATIONS, null, bearerToken, timeoutMs)

    suspend fun fetchToolSettingsLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_TOOL_SETTINGS, null, bearerToken, timeoutMs)

    suspend fun fetchWhatsAppLogsLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_WHATSAPP_LOGS, null, bearerToken, timeoutMs)

    suspend fun prepareWhatsAppOnBackend(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        recipientQuery: String,
        phone: String,
        message: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): BackendApiResult<JSONObject> {
        val payload = JSONObject().apply {
            put("recipientQuery", recipientQuery.trim())
            put("phone", phone.trim())
            put("message", message.trim())
        }
        return executeJsonRequest("POST", baseUrl, PATH_WHATSAPP_PREPARE, payload, bearerToken, timeoutMs)
    }

    suspend fun fetchBrowserAgentsStatusLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_BROWSER_AGENTS_STATUS, null, bearerToken, timeoutMs)

    suspend fun fetchDailyReportTodayLive(
        baseUrl: String = DEFAULT_BACKEND_BASE_URL,
        bearerToken: String?,
        timeoutMs: Int = DEFAULT_FAILOVER_TIMEOUT_MS
    ): BackendApiResult<JSONObject> = executeJsonRequest("GET", baseUrl, PATH_DAILY_REPORT_TODAY, null, bearerToken, timeoutMs)

    private fun readBounded(stream: InputStream, maxChars: Int): String {
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
            val buf = CharArray(2048)
            while (sb.length < maxChars) {
                val n = reader.read(buf, 0, minOf(buf.size, maxChars - sb.length))
                if (n <= 0) break
                sb.append(buf, 0, n)
            }
        }
        return sb.toString()
    }
}
