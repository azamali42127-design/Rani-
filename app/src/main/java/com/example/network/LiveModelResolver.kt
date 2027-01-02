package com.example.network

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Result of querying Google's live model catalog and combining it with persisted user settings.
 */
data class LiveModelDiscoveryResult(
    val primaryModel: String,
    val backupModel: String,
    val candidates: List<String>,
    val discoveredFromGoogle: List<String>,
    val usedGoogleCatalog: Boolean,
    val httpCode: Int,
    val statusMessage: String,
    val checkedAtMs: Long = System.currentTimeMillis()
)

/**
 * Real WebSocket handshake/setup probe result used to surface exact close codes & reasons
 * that Firebase AI Logic's LiveSession sometimes hides behind "Channel was closed by the server".
 */
data class LiveWebSocketCloseProbe(
    val modelName: String,
    val handshakeHttpStatus: String = "",
    val setupComplete: Boolean = false,
    val closeCode: Int? = null,
    val closeReason: String = "",
    val isServicePermissionDenied: Boolean = false,
    val errorSummary: String = ""
) {
    fun formatShort(): String = when {
        setupComplete -> "WebSocket setupComplete=true on $modelName"
        closeCode != null -> {
            val r = closeReason.ifBlank { "no reason text" }
            "Close $closeCode: $r"
        }
        handshakeHttpStatus.isNotBlank() && !handshakeHttpStatus.contains("101") ->
            "Handshake $handshakeHttpStatus"
        errorSummary.isNotBlank() -> errorSummary
        else -> "No close frame received"
    }
}

/**
 * Snapshot displayed on the Home screen Details card and copied with error reports.
 * Never holds raw API keys, auth tokens, or secrets.
 */
data class LiveModelDiagnostics(
    val primaryModel: String = LiveNetworkConfig.DEFAULT_LIVE_AUDIO_MODEL,
    val backupModel: String = LiveNetworkConfig.SECONDARY_LIVE_AUDIO_MODEL,
    val activeModel: String = LiveNetworkConfig.DEFAULT_LIVE_AUDIO_MODEL,
    val lastWorkingModel: String = "",
    val discoveredModels: List<String> = emptyList(),
    val voiceName: String = "Aoede",
    val responseModality: String = "AUDIO",
    val apiKeySource: String = "Firebase AI Logic (google-services.json)",
    val firebaseProject: String = "unknown",
    val discoveryStatus: String = "Auto-discovery pending",
    val lastCloseCode: Int? = null,
    val lastCloseReason: String = "",
    val lastProbeSummary: String = "",
    val lastCheckedAtMs: Long = 0L
) {
    fun formatForClipboard(): String = buildString {
        appendLine("=== Rani Live Audio Diagnostics ===")
        appendLine("Primary Model: $primaryModel")
        appendLine("Backup Model: $backupModel")
        appendLine("Active Attempt Model: $activeModel")
        appendLine("Last Working Model: ${lastWorkingModel.ifBlank { "None verified yet" }}")
        appendLine("Setup: responseModality=$responseModality, voice=$voiceName")
        appendLine("API Key Source: $apiKeySource")
        appendLine("Firebase Project: $firebaseProject")
        appendLine("Discovery: $discoveryStatus")
        if (discoveredModels.isNotEmpty()) {
            appendLine("Discovered Live Models: ${discoveredModels.joinToString(", ")}")
        }
        if (lastCloseCode != null || lastCloseReason.isNotBlank()) {
            appendLine("WebSocket Close: code=${lastCloseCode ?: "N/A"}, reason=${lastCloseReason.ifBlank { "none" }}")
        }
        if (lastProbeSummary.isNotBlank()) {
            appendLine("Probe Detail: $lastProbeSummary")
        }
    }.trim()
}

/**
 * Discovers audio-capable Gemini Live models dynamically from Google's ListModels API,
 * ranks them by version + remembered working model + user override, and probes the real
 * Firebase AI Logic Live WebSocket close code & reason without exposing any secret key.
 */
object LiveModelResolver {

    private const val LIST_MODELS_URL = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"
    private const val LIVE_WS_HOST = "firebasevertexai.googleapis.com"
    private const val LIVE_WS_PATH = "/ws/google.firebase.vertexai.v1beta.GenerativeService/BidiGenerateContent"
    private const val DEFAULT_TIMEOUT_MS = 8_000

    /**
     * Parses a Google `v1beta/models` JSON response and returns audio-capable Live API model IDs.
     */
    fun parseBidiLiveModelsFromJson(jsonText: String): List<String> {
        if (jsonText.isBlank()) return emptyList()
        return try {
            val root = Json.parseToJsonElement(jsonText).jsonObject
            val arr = root["models"]?.jsonArray ?: return emptyList()
            val out = mutableListOf<String>()
            for (element in arr) {
                val obj = element.jsonObject
                val rawName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val modelId = LiveNetworkConfig.sanitizeModelId(rawName)
                if (modelId.isBlank()) continue
                val methodsArr = obj["supportedGenerationMethods"]?.jsonArray
                var supportsBidi = false
                if (methodsArr != null) {
                    for (methodEl in methodsArr) {
                        val method = methodEl.jsonPrimitive.contentOrNull.orEmpty()
                        if (method.equals("bidiGenerateContent", ignoreCase = true) ||
                            method.contains("bidi", ignoreCase = true)
                        ) {
                            supportsBidi = true
                            break
                        }
                    }
                }
                val isLiveAudioName = LiveNetworkConfig.isAudioCapableLiveModel(modelId)
                val lower = modelId.lowercase()
                val isBlocked = listOf("embedding", "imagen", "tts", "aqa", "bisect", "flash-lite").any { it in lower }
                if (!isBlocked && (supportsBidi || isLiveAudioName)) {
                    if (modelId !in out) out.add(modelId)
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Computes a sortable version score so newer Gemini Live models automatically outrank older ones
     * (e.g., gemini-5-live > gemini-4-live > gemini-3.8-live > gemini-3.1-flash-live-preview).
     */
    fun computeLiveModelRank(modelId: String): Int {
        val lower = LiveNetworkConfig.sanitizeModelId(modelId).lowercase()
        val versionMatch = Regex("""gemini-(\d+)(?:\.(\d+))?""").find(lower)
        val major = versionMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val minor = versionMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        var score = major * 1000 + minor * 100
        if ("-live" in lower) score += 40
        if ("native-audio" in lower) score += 20
        if ("preview" in lower || "exp" in lower) score -= 15
        if ("latest" in lower) score += 5
        return score
    }

    /**
     * Builds the ordered Live audio candidate list using:
     * 1) User-configured primary (if set and audio-capable)
     * 2) Last verified working model (if still valid)
     * 3) User-configured backup (if set and audio-capable)
     * 4) Dynamically discovered Google Live models sorted newest-first
     * 5) Verified built-in safety net models
     */
    fun buildRankedCandidates(
        discoveredFromGoogle: List<String>,
        configuredPrimary: String,
        configuredBackup: String,
        lastWorkingModel: String,
        fallbackSeeds: List<String> = LiveNetworkConfig.VERIFIED_LIVE_AUDIO_MODELS
    ): Pair<String, List<String>> {
        val cleanDiscovered = discoveredFromGoogle
            .map { LiveNetworkConfig.sanitizeModelId(it) }
            .filter { it.isNotBlank() && LiveNetworkConfig.isAudioCapableLiveModel(it) }
            .distinct()
            .sortedByDescending { computeLiveModelRank(it) }

        val cleanPrimary = LiveNetworkConfig.sanitizeModelId(configuredPrimary)
            .takeIf { it.isNotBlank() && LiveNetworkConfig.isAudioCapableLiveModel(it) }
        val cleanBackup = LiveNetworkConfig.sanitizeModelId(configuredBackup)
            .takeIf { it.isNotBlank() && LiveNetworkConfig.isAudioCapableLiveModel(it) }
        val cleanWorking = LiveNetworkConfig.sanitizeModelId(lastWorkingModel)
            .takeIf { it.isNotBlank() && LiveNetworkConfig.isAudioCapableLiveModel(it) }

        val ordered = linkedSetOf<String>()
        if (cleanPrimary != null) ordered.add(cleanPrimary)
        if (cleanWorking != null && (cleanDiscovered.isEmpty() || cleanWorking in cleanDiscovered || cleanPrimary == null)) {
            ordered.add(cleanWorking)
        }
        if (cleanBackup != null) ordered.add(cleanBackup)
        ordered.addAll(cleanDiscovered)
        if (cleanWorking != null) ordered.add(cleanWorking)
        fallbackSeeds
            .map { LiveNetworkConfig.sanitizeModelId(it) }
            .filter { it.isNotBlank() }
            .forEach { ordered.add(it) }

        val finalList = ordered.toList().ifEmpty { listOf(LiveNetworkConfig.DEFAULT_LIVE_AUDIO_MODEL) }
        val primary = finalList.first()
        val backup = when {
            cleanBackup != null && !cleanBackup.equals(primary, ignoreCase = true) -> cleanBackup
            finalList.size >= 2 -> finalList[1]
            else -> primary
        }
        return backup to finalList
    }

    fun isServicePermissionDenied(code: Int?, reason: String): Boolean {
        val lower = reason.lowercase()
        val permissionText = "permission denied on the service" in lower ||
            "access_denied" in lower ||
            "service_disabled" in lower ||
            "api_key_service_blocked" in lower ||
            "api key not valid" in lower ||
            "api_key_invalid" in lower ||
            "billing" in lower
        return permissionText || (code == 1008 && "permission denied" in lower)
    }

    fun redactSecret(text: String, secret: String): String {
        if (text.isBlank()) return text
        var out = text
        if (secret.length >= 8) {
            out = out.replace(secret, "[REDACTED_KEY]")
        }
        out = out.replace(Regex("key=[^&\\s\"']+"), "key=[REDACTED]")
        return out
    }

    suspend fun discoverLiveAudioModels(
        configuredPrimary: String,
        configuredBackup: String,
        lastWorkingModel: String,
        cachedModels: List<String> = emptyList()
    ): LiveModelDiscoveryResult = withContext(Dispatchers.IO) {
        val firebaseOpts = runCatching { FirebaseApp.getInstance().options }.getOrNull()
        val apiKey = firebaseOpts?.apiKey.orEmpty()
        var httpCode = 0
        var discovered = emptyList<String>()
        var statusMsg: String

        if (apiKey.isBlank()) {
            statusMsg = "No Firebase API key in google-services.json — using cached/verified list."
        } else {
            try {
                val conn = (URL(LIST_MODELS_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = DEFAULT_TIMEOUT_MS
                    readTimeout = DEFAULT_TIMEOUT_MS
                    setRequestProperty("x-goog-api-key", apiKey)
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    httpCode = conn.responseCode
                    val stream: InputStream? = if (httpCode in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (httpCode in 200..299) {
                        discovered = parseBidiLiveModelsFromJson(body)
                        statusMsg = if (discovered.isNotEmpty()) {
                            "Google ListModels OK (HTTP $httpCode): found ${discovered.size} Live audio model(s)"
                        } else {
                            "Google ListModels OK (HTTP $httpCode): no bidiGenerateContent model listed; using fallback list"
                        }
                    } else {
                        val safeBody = redactSecret(extractErrorMessage(body), apiKey).take(180)
                        statusMsg = "Google ListModels HTTP $httpCode: ${safeBody.ifBlank { "permission denied or unavailable" }}"
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                val safeMsg = redactSecret(e.localizedMessage ?: e.javaClass.simpleName, apiKey).take(160)
                statusMsg = "Google ListModels unreachable: $safeMsg"
            }
        }

        val catalogForRanking = when {
            discovered.isNotEmpty() -> discovered
            cachedModels.isNotEmpty() -> cachedModels
            else -> emptyList()
        }
        val (backup, candidates) = buildRankedCandidates(
            discoveredFromGoogle = catalogForRanking,
            configuredPrimary = configuredPrimary,
            configuredBackup = configuredBackup,
            lastWorkingModel = lastWorkingModel
        )
        LiveModelDiscoveryResult(
            primaryModel = candidates.first(),
            backupModel = backup,
            candidates = candidates,
            discoveredFromGoogle = discovered,
            usedGoogleCatalog = discovered.isNotEmpty(),
            httpCode = httpCode,
            statusMessage = statusMsg
        )
    }

    /**
     * Performs a direct TLS WebSocket handshake + minimal AUDIO-only setup frame against
     * Firebase AI Logic's Live endpoint to capture the exact server close code & close reason.
     */
    suspend fun probeWebSocketCloseReason(
        context: Context,
        modelName: String,
        timeoutMs: Int = 7_500
    ): LiveWebSocketCloseProbe = withContext(Dispatchers.IO) {
        val opts = runCatching { FirebaseApp.getInstance().options }.getOrNull()
        val apiKey = opts?.apiKey.orEmpty()
        val appId = opts?.applicationId.orEmpty()
        if (apiKey.isBlank()) {
            return@withContext LiveWebSocketCloseProbe(
                modelName = modelName,
                errorSummary = "Missing Firebase API key in google-services.json"
            )
        }
        val pkg = context.packageName
        val certSha1 = readAppSigningSha1(context).orEmpty()
        val cleanModel = LiveNetworkConfig.sanitizeModelId(modelName)

        var sslSocket: SSLSocket? = null
        try {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val socket = factory.createSocket(LIVE_WS_HOST, 443) as SSLSocket
            socket.soTimeout = timeoutMs
            socket.startHandshake()
            sslSocket = socket

            val keyBytes = ByteArray(16)
            SecureRandom().nextBytes(keyBytes)
            val wsKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Base64.getEncoder().encodeToString(keyBytes)
            } else {
                android.util.Base64.encodeToString(keyBytes, android.util.Base64.NO_WRAP)
            }

            val req = buildString {
                append("GET $LIVE_WS_PATH?key=$apiKey HTTP/1.1\r\n")
                append("Host: $LIVE_WS_HOST\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: $wsKey\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
                append("X-Android-Package: $pkg\r\n")
                if (certSha1.isNotBlank()) append("X-Android-Cert: $certSha1\r\n")
                if (appId.isNotBlank()) append("X-Firebase-AppId: $appId\r\n")
                append("x-goog-api-client: gl-kotlin/2.4.21-ai fire/18.1.0\r\n")
                append("\r\n")
            }
            val out = socket.outputStream
            val input = socket.inputStream
            out.write(req.toByteArray(Charsets.UTF_8))
            out.flush()

            val headerBuf = ByteArrayOutputStream()
            var prev3 = 0
            var prev2 = 0
            var prev1 = 0
            while (true) {
                val b = input.read()
                if (b == -1) break
                headerBuf.write(b)
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                    break
                }
                if (headerBuf.size() > 8192) break
                prev3 = prev2
                prev2 = prev1
                prev1 = b
            }
            val headerStr = headerBuf.toString("UTF-8")
            val statusLine = headerStr.lineSequence().firstOrNull().orEmpty().trim()
            if (!statusLine.contains("101")) {
                val avail = runCatching { input.available() }.getOrDefault(0).coerceAtMost(512)
                val bodyBytes = if (avail > 0) ByteArray(avail).also { input.read(it) } else ByteArray(0)
                val safeBody = redactSecret(String(bodyBytes, Charsets.UTF_8), apiKey).take(220)
                return@withContext LiveWebSocketCloseProbe(
                    modelName = cleanModel,
                    handshakeHttpStatus = statusLine.ifBlank { "No HTTP response" },
                    isServicePermissionDenied = isServicePermissionDenied(null, "$statusLine $safeBody"),
                    errorSummary = redactSecret("$statusLine $safeBody".trim(), apiKey)
                )
            }

            // Send minimal AUDIO-only setup frame matching Firebase AI Logic schema
            val setupJson = JSONObject().put(
                "setup",
                JSONObject()
                    .put("model", "models/$cleanModel")
                    .put(
                        "generationConfig",
                        JSONObject().put(
                            "responseModalities",
                            org.json.JSONArray().put("AUDIO")
                        )
                    )
            ).toString().toByteArray(Charsets.UTF_8)

            writeMaskedTextFrame(out, setupJson)
            out.flush()

            val frameResult = readFirstWebSocketFrame(input)
            return@withContext when {
                frameResult == null -> LiveWebSocketCloseProbe(
                    modelName = cleanModel,
                    handshakeHttpStatus = statusLine,
                    errorSummary = "Server closed TCP stream without WebSocket close frame"
                )
                frameResult.opcode == 8 -> {
                    val code = if (frameResult.payload.size >= 2) {
                        ((frameResult.payload[0].toInt() and 0xFF) shl 8) or
                            (frameResult.payload[1].toInt() and 0xFF)
                    } else null
                    val reasonRaw = if (frameResult.payload.size > 2) {
                        String(frameResult.payload, 2, frameResult.payload.size - 2, Charsets.UTF_8)
                    } else ""
                    val safeReason = redactSecret(reasonRaw, apiKey)
                    LiveWebSocketCloseProbe(
                        modelName = cleanModel,
                        handshakeHttpStatus = statusLine,
                        closeCode = code,
                        closeReason = safeReason,
                        isServicePermissionDenied = isServicePermissionDenied(code, safeReason),
                        errorSummary = "Close ${code ?: "unknown"}: ${safeReason.ifBlank { "no reason" }}"
                    )
                }
                frameResult.opcode == 1 || frameResult.opcode == 2 -> {
                    val text = redactSecret(String(frameResult.payload, Charsets.UTF_8), apiKey)
                    val ok = text.contains("setupComplete", ignoreCase = true)
                    LiveWebSocketCloseProbe(
                        modelName = cleanModel,
                        handshakeHttpStatus = statusLine,
                        setupComplete = ok,
                        errorSummary = if (ok) "setupComplete received" else text.take(220)
                    )
                }
                else -> LiveWebSocketCloseProbe(
                    modelName = cleanModel,
                    handshakeHttpStatus = statusLine,
                    errorSummary = "Received WebSocket opcode=${frameResult.opcode}"
                )
            }
        } catch (e: Exception) {
            val safe = redactSecret(e.localizedMessage ?: e.javaClass.simpleName, apiKey)
            return@withContext LiveWebSocketCloseProbe(
                modelName = cleanModel,
                errorSummary = "Probe failed: $safe"
            )
        } finally {
            try {
                sslSocket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private data class WsFrame(val opcode: Int, val payload: ByteArray)

    private fun writeMaskedTextFrame(out: java.io.OutputStream, payload: ByteArray) {
        val mask = ByteArray(4)
        SecureRandom().nextBytes(mask)
        val n = payload.size
        out.write(0x81) // FIN + text frame
        when {
            n < 126 -> out.write(0x80 or n)
            n < 65536 -> {
                out.write(0x80 or 126)
                out.write((n ushr 8) and 0xFF)
                out.write(n and 0xFF)
            }
            else -> {
                out.write(0x80 or 127)
                for (shift in 56 downTo 0 step 8) {
                    out.write(((n.toLong() ushr shift) and 0xFFL).toInt())
                }
            }
        }
        out.write(mask)
        val masked = ByteArray(n)
        for (i in 0 until n) {
            masked[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
        }
        out.write(masked)
    }

    private fun readFirstWebSocketFrame(input: InputStream): WsFrame? {
        val b0 = input.read()
        val b1 = input.read()
        if (b0 == -1 || b1 == -1) return null
        val opcode = b0 and 0x0F
        var len = (b1 and 0x7F).toLong()
        if (len == 126L) {
            val hi = input.read()
            val lo = input.read()
            if (hi == -1 || lo == -1) return null
            len = ((hi shl 8) or lo).toLong()
        } else if (len == 127L) {
            var v = 0L
            repeat(8) {
                val x = input.read()
                if (x == -1) return null
                v = (v shl 8) or x.toLong()
            }
            len = v
        }
        val safeLen = len.coerceIn(0L, 65_536L).toInt()
        val payload = ByteArray(safeLen)
        var offset = 0
        while (offset < safeLen) {
            val read = input.read(payload, offset, safeLen - offset)
            if (read <= 0) break
            offset += read
        }
        return WsFrame(opcode = opcode, payload = if (offset == safeLen) payload else payload.copyOf(offset))
    }

    private fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        return try {
            val err = JSONObject(body).optJSONObject("error")
            val status = err?.optString("status", "").orEmpty()
            val msg = err?.optString("message", "").orEmpty()
            listOf(status, msg).filter { it.isNotBlank() }.joinToString(" — ")
                .ifBlank { body.take(180) }
        } catch (_: Exception) {
            body.take(180)
        }
    }

    @Suppress("DEPRECATION")
    private fun readAppSigningSha1(context: Context): String? {
        return try {
            val pm = context.packageManager
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo ?: return null
                val certs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                certs.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(sigBytes)
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }
}
