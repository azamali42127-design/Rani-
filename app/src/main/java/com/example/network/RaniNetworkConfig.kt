package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlin.math.min

private const val TAG = "RaniNetworkConfig"

/**
 * Network & Live Streaming reconnection configuration for RANI AI.
 * Handles WebSocket disconnections, Wi-Fi/5G handoffs, and server GoAway notices automatically.
 */
data class LiveNetworkConfig(
    val primaryLiveModel: String = DEFAULT_LIVE_AUDIO_MODEL,
    val fallbackLiveModel: String = SECONDARY_LIVE_AUDIO_MODEL,
    val secondaryLegacyLiveModel: String = LEGACY_LIVE_AUDIO_MODEL,
    val liveTranslateModel: String = DEFAULT_LIVE_AUDIO_MODEL,
    val liveTranslateFallbackModel: String = SECONDARY_LIVE_AUDIO_MODEL,
    val initialBackoffMs: Long = 1_000L,
    val maxBackoffMs: Long = 15_000L,
    val backoffMultiplier: Double = 2.0,
    val maxConsecutiveRetriesBeforeFallback: Int = 1,
    val enableSessionResumption: Boolean = true,
    val audioInputSampleRateHz: Int = 16_000,
    val audioOutputSampleRateHz: Int = 24_000,
    val videoFrameIntervalMs: Long = 1_000L,
    val connectTimeoutMs: Long = 20_000L
) {
    fun computeBackoffDelayMs(attempt: Int): Long {
        val safeAttempt = attempt.coerceIn(0, 8)
        var computed = initialBackoffMs.toDouble()
        repeat(safeAttempt) {
            computed *= backoffMultiplier
        }
        return min(computed.toLong(), maxBackoffMs)
    }

    fun resolveSessionModel(
        primaryOverride: String,
        fallbackOverride: String,
        liveTranslateActive: Boolean,
        useFallback: Boolean
    ): String {
        val candidate = if (useFallback) {
            if (liveTranslateActive) {
                fallbackOverride.ifBlank { liveTranslateFallbackModel }
            } else {
                fallbackOverride.ifBlank { fallbackLiveModel }
            }
        } else if (liveTranslateActive) {
            liveTranslateModel
        } else {
            primaryOverride.ifBlank { primaryLiveModel }
        }
        return coerceLiveAudioModel(candidate, coerceLiveAudioModel(primaryLiveModel))
    }

    fun isModelUnavailableOrQuotaError(errorMessage: String?, isQuotaError: Boolean): Boolean {
        if (isQuotaError) return true
        if (isServerClosedChannelError(errorMessage)) return true
        val lower = errorMessage.orEmpty().lowercase()
        return listOf(
            "not found",
            "404",
            "unsupported",
            "not supported",
            "unavailable",
            "unknown model",
            "deprecated",
            "retired",
            "shutdown",
            "bidi",
            "generatecontent",
            "quota",
            "resource_exhausted",
            "429"
        ).any { it in lower }
    }

    companion object {
        // Primary Live model set to gemini-3.1-flash-live-preview across all Live modes;
        // gemini-4-live and gemini-3.8-live remain ready as automatic backups.
        const val DEFAULT_LIVE_AUDIO_MODEL = "gemini-3.1-flash-live-preview"
        const val SECONDARY_LIVE_AUDIO_MODEL = "gemini-4-live"
        const val LEGACY_LIVE_AUDIO_MODEL = "gemini-3.8-live"
        const val DEFAULT_TEXT_CHAT_MODEL = "gemini-3.5-flash-lite"

        val VERIFIED_LIVE_AUDIO_MODELS: List<String> = listOf(
            DEFAULT_LIVE_AUDIO_MODEL,
            SECONDARY_LIVE_AUDIO_MODEL,
            LEGACY_LIVE_AUDIO_MODEL
        )

        fun isServerClosedChannelError(errorMessage: String?): Boolean {
            val lower = errorMessage.orEmpty().lowercase()
            if (lower.isBlank()) return false
            return listOf(
                "channel was closed",
                "closed by the server",
                "connection closed",
                "socket closed",
                "websocket",
                "broken pipe",
                "connection reset",
                "unexpected eof",
                "end of stream",
                "1006",
                "1011",
                "1012",
                "1002",
                "1003"
            ).any { it in lower }
        }

        fun buildLiveSessionDiagnostic(
            modelName: String,
            attempt: Int,
            minimalMode: Boolean,
            elapsedMs: Long,
            outgoingAudioChunks: Long,
            incomingAudioChunks: Long,
            rawError: String
        ): String {
            val lower = rawError.lowercase()
            val hint = when {
                "app check" in lower || "appcheck" in lower || "403" in lower || "permission_denied" in lower ->
                    "Check Firebase App Check registration & ensure Firebase AI Logic is enabled for this project."
                "401" in lower || "unauthenticated" in lower || "api_key_invalid" in lower ->
                    "Authentication rejected by Firebase/Gemini API. Verify google-services.json & project setup."
                "404" in lower || "not found" in lower || "unknown model" in lower ->
                    "Model '$modelName' is unavailable on this backend; fallback to $SECONDARY_LIVE_AUDIO_MODEL is required."
                "channel was closed" in lower || "closed by the server" in lower ->
                    "Server closed the WebSocket channel (common causes: App Check enforcement, AI Logic disabled on Firebase project, unsupported model/config, or proxy/network drop)."
                "timeout" in lower || "timed out" in lower ->
                    "WebSocket handshake timed out. Check internet stability and retry."
                else -> "Check internet connectivity, Firebase AI Logic status, and App Check."
            }
            val modeLabel = if (minimalMode) "clean audio-only" else "full multimodal"
            return "$rawError [model=$modelName, mode=$modeLabel, attempt=${attempt + 1}, elapsed=${elapsedMs}ms, outChunks=$outgoingAudioChunks, inChunks=$incomingAudioChunks] Hint: $hint"
        }

        fun sanitizeModelId(raw: String?): String {
            return raw.orEmpty()
                .trim()
                .removePrefix("models/")
                .removePrefix("publishers/google/models/")
                .trim()
        }

        /**
         * Returns true ONLY for Gemini Live models that support bi-directional real-time audio.
         * Explicitly rejects regular text/chat/image models such as gemini-3.5-flash-lite,
         * gemini-4-hydrogen, gemini-3.8-flash, or imagen models.
         */
        fun isAudioCapableLiveModel(rawModelId: String?): Boolean {
            val clean = sanitizeModelId(rawModelId).lowercase()
            if (clean.isBlank()) return false
            if (clean in VERIFIED_LIVE_AUDIO_MODELS) return true
            val blockedKeywords = listOf("flash-lite", "imagen", "embedding", "hydrogen", "tts")
            if (blockedKeywords.any { it in clean }) return false
            val liveAudioPattern = clean.contains("-live") || clean.contains("native-audio")
            return clean.startsWith("gemini-") && liveAudioPattern
        }

        fun coerceLiveAudioModel(
            rawModelId: String?,
            defaultModel: String = DEFAULT_LIVE_AUDIO_MODEL
        ): String {
            val clean = sanitizeModelId(rawModelId)
            return if (isAudioCapableLiveModel(clean)) clean else sanitizeModelId(defaultModel).ifBlank { DEFAULT_LIVE_AUDIO_MODEL }
        }

        fun isNonTransientLiveFatalError(errorMessage: String?): Boolean {
            val lower = errorMessage.orEmpty().lowercase()
            if (lower.isBlank()) return false
            val fatalPatterns = listOf(
                "app check",
                "appcheck",
                "api_key_invalid",
                "invalid api key",
                "unauthenticated",
                "permission_denied",
                "permission denied",
                "forbidden",
                "unauthorized",
                "401",
                "403",
                "404",
                "not found",
                "unknown model",
                "model not found",
                "not supported for bidigeneratecontent",
                "does not support",
                "unsupported model",
                "invalid argument",
                "invalid_argument",
                "bad request",
                "http 400",
                "code 400",
                "status 400",
                "status: 400",
                " 400",
                "1007",
                "1008"
            )
            return fatalPatterns.any { it in lower }
        }
    }
}

data class NetworkReconnectEvent(
    val timestampMs: Long,
    val eventType: String,
    val transport: String,
    val detail: String
)

class RaniNetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isConnected = MutableStateFlow(checkCurrentConnectivity())
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _networkLabel = MutableStateFlow(resolveNetworkLabel())
    val networkLabel: StateFlow<String> = _networkLabel.asStateFlow()

    private val _totalDisconnects = MutableStateFlow(0)
    val totalDisconnects: StateFlow<Int> = _totalDisconnects.asStateFlow()

    private val _totalReconnects = MutableStateFlow(0)
    val totalReconnects: StateFlow<Int> = _totalReconnects.asStateFlow()

    private val _networkHandoffCount = MutableStateFlow(0)
    val networkHandoffCount: StateFlow<Int> = _networkHandoffCount.asStateFlow()

    private val _networkEvents = MutableStateFlow<List<NetworkReconnectEvent>>(emptyList())
    val networkEvents: StateFlow<List<NetworkReconnectEvent>> = _networkEvents.asStateFlow()

    @Volatile
    private var activeNetworkHandle: Long? = null

    private var registered = false

    private fun pushEvent(eventType: String, transport: String, detail: String) {
        val rec = NetworkReconnectEvent(
            timestampMs = System.currentTimeMillis(),
            eventType = eventType,
            transport = transport,
            detail = detail
        )
        _networkEvents.value = (listOf(rec) + _networkEvents.value).take(25)
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val wasOffline = !_isConnected.value
            val prevHandle = activeNetworkHandle
            val newHandle = network.networkHandle
            activeNetworkHandle = newHandle

            val label = resolveNetworkLabel()
            _isConnected.value = true
            _networkLabel.value = label

            if (wasOffline) {
                _totalReconnects.value += 1
                pushEvent("CONNECTED", label, "Network restored on $label — triggering auto-reconnect")
            } else if (prevHandle != null && prevHandle != newHandle) {
                _networkHandoffCount.value += 1
                pushEvent("HANDOFF", label, "Switched network transport to $label cleanly")
            }
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val usable = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val prevLabel = _networkLabel.value
            val newLabel = labelFromCapabilities(capabilities)
            _isConnected.value = usable || checkCurrentConnectivity()
            _networkLabel.value = newLabel
            if (prevLabel != newLabel && newLabel != "Offline") {
                pushEvent("TRANSPORT", newLabel, "Active route: $newLabel")
            }
        }

        override fun onLost(network: Network) {
            val stillConnected = checkCurrentConnectivity()
            val label = if (stillConnected) resolveNetworkLabel() else "Offline"
            val wasOnline = _isConnected.value
            _isConnected.value = stillConnected
            _networkLabel.value = label
            if (!stillConnected && wasOnline) {
                activeNetworkHandle = null
                _totalDisconnects.value += 1
                pushEvent("DISCONNECTED", "Offline", "Signal lost — waiting in background to auto-reconnect")
            }
        }

        override fun onUnavailable() {
            if (_isConnected.value) {
                _totalDisconnects.value += 1
            }
            activeNetworkHandle = null
            _isConnected.value = false
            _networkLabel.value = "Offline"
            pushEvent("UNAVAILABLE", "Offline", "No internet network available")
        }
    }

    init {
        register()
        pushEvent(
            eventType = if (_isConnected.value) "ARMED" else "OFFLINE",
            transport = _networkLabel.value,
            detail = "Background Network Auto-Reconnect armed (${_networkLabel.value})"
        )
    }

    fun recordSessionEvent(eventType: String, detail: String) {
        pushEvent(eventType, _networkLabel.value, detail)
    }

    private fun register() {
        if (registered || connectivityManager == null) return
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
            registered = true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register NetworkCallback", e)
        }
    }

    fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun resolveNetworkLabel(): String {
        val cm = connectivityManager ?: return "Online"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
        return labelFromCapabilities(caps)
    }

    private fun labelFromCapabilities(caps: NetworkCapabilities): String {
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "5G/Mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "Online"
            else -> "Offline"
        }
    }

    /**
     * Suspends until the device reports active internet connectivity,
     * allowing autoReconnect() to resume immediately when Wi-Fi/5G returns.
     */
    suspend fun awaitConnected() {
        if (checkCurrentConnectivity()) {
            _isConnected.value = true
            return
        }
        _isConnected.first { it }
        // Brief settle pause after radio handoff
        delay(350L)
    }

    fun release() {
        if (!registered || connectivityManager == null) return
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
            registered = false
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unregister NetworkCallback", e)
        }
    }
}
