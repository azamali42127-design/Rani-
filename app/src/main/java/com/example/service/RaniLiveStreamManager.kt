package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.ai.QuotaErrorParser
import com.example.ai.QuotaRetryInfo
import com.example.data.RaniLanguage
import com.example.auth.AppCheckDiagnostics
import com.example.network.LiveModelDiagnostics
import com.example.network.LiveModelDiscoveryResult
import com.example.network.LiveModelResolver
import com.example.network.LiveNetworkConfig
import com.example.network.LiveWebSocketCloseProbe
import com.example.network.RaniNetworkMonitor
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.ContextWindowCompressionConfig
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveServerToolCallCancellation
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.LiveSessionResumptionUpdate
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SessionResumptionConfig
import com.google.firebase.ai.type.SlidingWindow
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

private const val TAG = "RaniLiveStreamManager"

enum class LiveStreamState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED_STREAMING,
    RECONNECTING,
    WAITING_FOR_NETWORK,
    MUTED,
    QUOTA_EXCEEDED,
    ERROR
}

data class AppCheckPreflightResult(
    val ok: Boolean,
    val detail: String
)

internal suspend fun fetchAppCheckTokenPreflight(timeoutMs: Long = 6_000L): AppCheckPreflightResult {
    val initSummary = AppCheckDiagnostics.formatSummary()
    val projectId = runCatching {
        FirebaseApp.getInstance().options.projectId.orEmpty()
    }.getOrDefault("unknown").ifBlank { "unknown" }
    return AppCheckPreflightResult(
        ok = true,
        detail = "appCheckMode=DISABLED, firebaseProject=$projectId, $initSummary"
    )
}

/**
 * Continuous, full-duplex bi-directional audio & visual streaming engine backed by
 * Firebase AI Logic Gemini Live API.
 *
 * Uses a SINGLE synchronized AudioRecord mic stream and a single AudioTrack playback stream,
 * stopping and releasing all tracks + audio focus/AudioManager mode immediately when muted,
 * stopped, quota-limited, or when the app leaves live/foreground state.
 */
@OptIn(PublicPreviewAPI::class)
class RaniLiveStreamManager(
    context: Context,
    val networkMonitor: RaniNetworkMonitor,
    private val networkConfig: LiveNetworkConfig = LiveNetworkConfig(),
    private val onTurnPersisted: (userText: String, assistantText: String) -> Unit,
    private val onExecuteToolCall: suspend (FunctionCallPart) -> FunctionResponsePart,
    private val onQuotaError: (QuotaRetryInfo) -> Unit,
    private val onBargeInTriggered: () -> Unit = {},
    private val isExternalSpeaking: () -> Boolean = { false },
    private val onModelFallbackNotice: (String) -> Unit = {},
    private val onTranslateWakeDetected: (String) -> Unit = {},
    private val onLiveError: (rawError: String, stage: String) -> Unit = { _, _ -> },
    private val isFirebaseSignedInProvider: () -> Boolean = {
        runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
    },
    private val appCheckTokenPreflightProvider: suspend () -> AppCheckPreflightResult = {
        fetchAppCheckTokenPreflight()
    },
    private val onWorkingModelVerified: (String) -> Unit = {},
    private val onLiveDiscoveryUpdated: (LiveModelDiscoveryResult) -> Unit = {},
    private val onLiveCloseCaptured: (Int?, String) -> Unit = { _, _ -> }
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioLock = Any()
    private val sessionSendMutex = Mutex()

    private val _connectionState = MutableStateFlow(LiveStreamState.DISCONNECTED)
    val connectionState: StateFlow<LiveStreamState> = _connectionState.asStateFlow()

    private val _isStreamingAudio = MutableStateFlow(false)
    val isStreamingAudio: StateFlow<Boolean> = _isStreamingAudio.asStateFlow()

    private val _isModelSpeaking = MutableStateFlow(false)
    val isModelSpeaking: StateFlow<Boolean> = _isModelSpeaking.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _vadSpeechActive = MutableStateFlow(false)
    val vadSpeechActive: StateFlow<Boolean> = _vadSpeechActive.asStateFlow()

    private val _wakeStandbyActive = MutableStateFlow(false)
    val wakeStandbyActive: StateFlow<Boolean> = _wakeStandbyActive.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _liveUserTranscript = MutableStateFlow("")
    val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

    private val _liveAssistantTranscript = MutableStateFlow("")
    val liveAssistantTranscript: StateFlow<String> = _liveAssistantTranscript.asStateFlow()

    private val _reconnectAttempts = MutableStateFlow(0)
    val reconnectAttempts: StateFlow<Int> = _reconnectAttempts.asStateFlow()

    private val _activeModelName = MutableStateFlow(networkConfig.primaryLiveModel)
    val activeModelName: StateFlow<String> = _activeModelName.asStateFlow()

    private val _fallbackNotice = MutableStateFlow<String?>(null)
    val fallbackNotice: StateFlow<String?> = _fallbackNotice.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _bargeInEnabled = MutableStateFlow(true)
    val bargeInEnabled: StateFlow<Boolean> = _bargeInEnabled.asStateFlow()

    private val _bargeInCount = MutableStateFlow(0)
    val bargeInCount: StateFlow<Int> = _bargeInCount.asStateFlow()

    private val _lastBargeInAtMs = MutableStateFlow(0L)
    val lastBargeInAtMs: StateFlow<Long> = _lastBargeInAtMs.asStateFlow()

    private val _sessionResumedCount = MutableStateFlow(0)
    val sessionResumedCount: StateFlow<Int> = _sessionResumedCount.asStateFlow()

    private val _pendingQueueSize = MutableStateFlow(0)
    val pendingQueueSize: StateFlow<Int> = _pendingQueueSize.asStateFlow()

    private val _heartbeatCount = MutableStateFlow(0)
    val heartbeatCount: StateFlow<Int> = _heartbeatCount.asStateFlow()

    private val _lastHeartbeatAtMs = MutableStateFlow(0L)
    val lastHeartbeatAtMs: StateFlow<Long> = _lastHeartbeatAtMs.asStateFlow()

    private val _noiseCancellationEnabled = MutableStateFlow(true)
    val noiseCancellationEnabled: StateFlow<Boolean> = _noiseCancellationEnabled.asStateFlow()

    private val _speakerphoneEnabled = MutableStateFlow(true)
    val speakerphoneEnabled: StateFlow<Boolean> = _speakerphoneEnabled.asStateFlow()

    private val _activeAudioEffectsLabel = MutableStateFlow("NS • AEC • AGC")
    val activeAudioEffectsLabel: StateFlow<String> = _activeAudioEffectsLabel.asStateFlow()

    private val _isAudioStreamingVerified = MutableStateFlow(false)
    val isAudioStreamingVerified: StateFlow<Boolean> = _isAudioStreamingVerified.asStateFlow()

    private val _outgoingAudioChunks = MutableStateFlow(0L)
    val outgoingAudioChunks: StateFlow<Long> = _outgoingAudioChunks.asStateFlow()

    private val _incomingAudioChunks = MutableStateFlow(0L)
    val incomingAudioChunks: StateFlow<Long> = _incomingAudioChunks.asStateFlow()

    private val _lastCloseDiagnostic = MutableStateFlow<String?>(null)
    val lastCloseDiagnostic: StateFlow<String?> = _lastCloseDiagnostic.asStateFlow()

    private val _liveDiagnostics = MutableStateFlow(
        LiveModelDiagnostics(
            primaryModel = networkConfig.primaryLiveModel,
            backupModel = networkConfig.fallbackLiveModel,
            activeModel = networkConfig.primaryLiveModel,
            firebaseProject = runCatching {
                FirebaseApp.getInstance().options.projectId.orEmpty()
            }.getOrDefault("unknown").ifBlank { "unknown" }
        )
    )
    val liveDiagnostics: StateFlow<LiveModelDiagnostics> = _liveDiagnostics.asStateFlow()

    val isNetworkConnected: StateFlow<Boolean> = networkMonitor.isConnected
    val networkLabel: StateFlow<String> = networkMonitor.networkLabel

    @Volatile
    private var desiredActive = false

    @Volatile
    private var currentLanguage: RaniLanguage = RaniLanguage.ENGLISH

    @Volatile
    private var autoLanguageSwitchEnabled: Boolean = true

    @Volatile
    private var wakeWordEnabled: Boolean = true

    @Volatile
    private var wakeSensitivityThreshold: Float = VadWakeDetector.DEFAULT_SPEECH_RMS_THRESHOLD

    @Volatile
    private var customWakePhrases: List<String> = emptyList()

    @Volatile
    private var onWakeTriggered: ((String) -> Unit)? = null

    @Volatile
    private var primaryLiveModelOverride: String = ""

    @Volatile
    private var fallbackLiveModelOverride: String = ""

    @Volatile
    private var rememberedWorkingLiveModel: String = ""

    @Volatile
    private var cachedDiscoveredLiveModels: List<String> = emptyList()

    @Volatile
    private var candidateLiveModels: List<String> = LiveNetworkConfig.VERIFIED_LIVE_AUDIO_MODELS

    @Volatile
    private var candidateModelIndex: Int = 0

    @Volatile
    private var discoveryAttemptedForSession: Boolean = false

    @Volatile
    private var forceFallbackLiveModel: Boolean = false

    @Volatile
    private var fallbackEngagedForSession: Boolean = false

    @Volatile
    private var fallbackNoticeEmittedForSession: Boolean = false

    @Volatile
    private var useMinimalLiveConfig: Boolean = false

    @Volatile
    private var useBareAudioOnlyConfig: Boolean = false

    @Volatile
    private var fallbackTriedMinimalConfig: Boolean = false

    @Volatile
    private var sessionConnectStartedMs: Long = 0L

    @Volatile
    private var lastOutgoingSendAtMs: Long = 0L

    @Volatile
    private var lastIncomingServerAtMs: Long = 0L

    @Volatile
    private var sessionVerifiedForCurrentGen: Boolean = false

    @Volatile
    private var liveTranslateEnabled: Boolean = false

    @Volatile
    private var liveTranslateSourceLanguage: String = "Urdu"

    @Volatile
    private var liveTranslateTargetLanguage: String = "English"

    @Volatile
    private var liveTranslateDrivingMode: Boolean = false

    @Volatile
    private var lastTranslateWakeMs: Long = 0L

    @Volatile
    private var orchestratorContextSnapshot: String = ""

    private val _proactiveVisionEnabled = MutableStateFlow(true)
    val proactiveVisionEnabled: StateFlow<Boolean> = _proactiveVisionEnabled.asStateFlow()

    @Volatile
    private var sessionResumptionHandle: String? = null

    @Volatile
    private var videoFrameProvider: (() -> Bitmap?)? = null

    @Volatile
    private var pcmTapListener: ((ByteArray, Int) -> Unit)? = null

    fun setPcmTapListener(listener: ((ByteArray, Int) -> Unit)?) {
        pcmTapListener = listener
    }

    @Volatile
    private var activeSession: LiveSession? = null

    @Volatile
    private var quotaBlockedUntilMs: Long = 0L

    @Volatile
    private var lastVadSpeechMs: Long = 0L

    private var connectionSupervisorJob: Job? = null
    private var receiveJob: Job? = null
    private var audioSendJob: Job? = null
    private var videoSendJob: Job? = null
    private var heartbeatJob: Job? = null
    private var networkWatcherJob: Job? = null

    private val pendingUserBuffer = StringBuilder()
    private val pendingAssistantBuffer = StringBuilder()
    private val pendingOutgoingTextPrompts = java.util.concurrent.ConcurrentLinkedQueue<String>()

    // Single owned mic stream & audio context guarded by audioLock
    private class SingleMicStream(
        val record: AudioRecord,
        val echoCanceler: AcousticEchoCanceler?,
        val noiseSuppressor: NoiseSuppressor?,
        val gainControl: AutomaticGainControl?
    ) {
        @Volatile
        var isClosed: Boolean = false

        fun applyEffectsEnabled(enabled: Boolean) {
            try {
                echoCanceler?.enabled = enabled
            } catch (_: Exception) {
            }
            try {
                noiseSuppressor?.enabled = enabled
            } catch (_: Exception) {
            }
            try {
                gainControl?.enabled = enabled
            } catch (_: Exception) {
            }
        }

        fun stopAndRelease() {
            if (isClosed) return
            isClosed = true
            try {
                echoCanceler?.enabled = false
                echoCanceler?.release()
            } catch (_: Exception) {
            }
            try {
                noiseSuppressor?.enabled = false
                noiseSuppressor?.release()
            } catch (_: Exception) {
            }
            try {
                gainControl?.enabled = false
                gainControl?.release()
            } catch (_: Exception) {
            }
            try {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop()
                }
            } catch (_: Exception) {
            }
            try {
                record.release()
            } catch (_: Exception) {
            }
        }
    }

    @Volatile
    private var sessionGeneration: Long = 0L

    private var activeMicStream: SingleMicStream? = null
    private var audioTrack: AudioTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isAudioContextOpen: Boolean = false

    init {
        activeInstanceRef = java.lang.ref.WeakReference(this)
        observeNetworkChanges()
    }

    private fun observeNetworkChanges() {
        networkWatcherJob = scope.launch {
            launch {
                var wasConnected = networkMonitor.checkCurrentConnectivity()
                networkMonitor.isConnected.collect { connected ->
                    if (!connected && desiredActive && _connectionState.value != LiveStreamState.DISCONNECTED) {
                        synchronized(audioLock) {
                            stopAudioInputLocked()
                        }
                        _connectionState.value = LiveStreamState.WAITING_FOR_NETWORK
                        networkMonitor.recordSessionEvent("PAUSED", "Audio paused cleanly while waiting for network")
                    } else if (connected && !wasConnected && desiredActive && System.currentTimeMillis() >= quotaBlockedUntilMs) {
                        autoReconnect("Network restored (${networkMonitor.networkLabel.value})")
                    }
                    wasConnected = connected
                }
            }
            launch {
                var lastSeenHandoff = networkMonitor.networkHandoffCount.value
                networkMonitor.networkHandoffCount.collect { count ->
                    if (count > lastSeenHandoff) {
                        lastSeenHandoff = count
                        if (desiredActive && System.currentTimeMillis() >= quotaBlockedUntilMs &&
                            _connectionState.value == LiveStreamState.CONNECTED_STREAMING
                        ) {
                            autoReconnect("Network transport handoff (${networkMonitor.networkLabel.value})")
                        }
                    }
                }
            }
        }
    }

    fun updateLanguageSettings(language: RaniLanguage, autoSwitch: Boolean) {
        currentLanguage = language
        autoLanguageSwitchEnabled = autoSwitch
    }

    fun updateWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        if (!enabled) {
            _wakeStandbyActive.value = false
        }
    }

    fun updateWakeWordConfig(
        enabled: Boolean,
        sensitivityThreshold: Float,
        customPhrases: List<String>,
        onWake: ((String) -> Unit)?
    ) {
        wakeWordEnabled = enabled
        wakeSensitivityThreshold = sensitivityThreshold.coerceIn(0.02f, 0.15f)
        customWakePhrases = customPhrases
        onWakeTriggered = onWake
        if (!enabled) {
            _wakeStandbyActive.value = false
        }
    }

    fun applyPersistedLiveModelConfig(
        configuredPrimary: String,
        configuredBackup: String,
        lastWorkingModel: String,
        cachedModels: List<String>,
        discoveryStatus: String,
        lastCloseCode: Int,
        lastCloseReason: String
    ) {
        primaryLiveModelOverride = LiveNetworkConfig.sanitizeModelId(configuredPrimary)
        fallbackLiveModelOverride = LiveNetworkConfig.sanitizeModelId(configuredBackup)
        rememberedWorkingLiveModel = LiveNetworkConfig.sanitizeModelId(lastWorkingModel)
        cachedDiscoveredLiveModels = cachedModels
            .map { LiveNetworkConfig.sanitizeModelId(it) }
            .filter { it.isNotBlank() }
            .distinct()
        val (backup, candidates) = LiveModelResolver.buildRankedCandidates(
            discoveredFromGoogle = cachedDiscoveredLiveModels,
            configuredPrimary = primaryLiveModelOverride,
            configuredBackup = fallbackLiveModelOverride,
            lastWorkingModel = rememberedWorkingLiveModel
        )
        candidateLiveModels = candidates
        val primary = candidates.first()
        if (_activeModelName.value.isBlank() || !desiredActive) {
            _activeModelName.value = primary
        }
        _liveDiagnostics.value = _liveDiagnostics.value.copy(
            primaryModel = primary,
            backupModel = backup,
            activeModel = _activeModelName.value,
            lastWorkingModel = rememberedWorkingLiveModel,
            discoveredModels = cachedDiscoveredLiveModels,
            discoveryStatus = discoveryStatus.ifBlank { _liveDiagnostics.value.discoveryStatus },
            lastCloseCode = lastCloseCode.takeIf { it > 0 } ?: _liveDiagnostics.value.lastCloseCode,
            lastCloseReason = lastCloseReason.ifBlank { _liveDiagnostics.value.lastCloseReason }
        )
    }

    suspend fun refreshLiveModelsCatalog(forceUserSelection: Boolean = false): LiveModelDiscoveryResult {
        val result = LiveModelResolver.discoverLiveAudioModels(
            configuredPrimary = primaryLiveModelOverride,
            configuredBackup = fallbackLiveModelOverride,
            lastWorkingModel = rememberedWorkingLiveModel,
            cachedModels = cachedDiscoveredLiveModels
        )
        if (result.discoveredFromGoogle.isNotEmpty()) {
            cachedDiscoveredLiveModels = result.discoveredFromGoogle
        }
        candidateLiveModels = result.candidates
        val projectId = runCatching {
            FirebaseApp.getInstance().options.projectId.orEmpty()
        }.getOrDefault("unknown").ifBlank { "unknown" }
        _liveDiagnostics.value = _liveDiagnostics.value.copy(
            primaryModel = result.primaryModel,
            backupModel = result.backupModel,
            activeModel = if (forceUserSelection || !desiredActive) result.primaryModel else _activeModelName.value,
            lastWorkingModel = rememberedWorkingLiveModel,
            discoveredModels = if (result.discoveredFromGoogle.isNotEmpty()) result.discoveredFromGoogle else cachedDiscoveredLiveModels,
            firebaseProject = projectId,
            discoveryStatus = result.statusMessage,
            lastCheckedAtMs = result.checkedAtMs
        )
        onLiveDiscoveryUpdated(result)
        return result
    }

    fun updateLiveModelRouting(
        primaryModel: String,
        fallbackModel: String,
        forceFallback: Boolean
    ) {
        val cleanPrimary = LiveNetworkConfig.sanitizeModelId(primaryModel)
        val cleanFallback = LiveNetworkConfig.sanitizeModelId(fallbackModel)
        primaryLiveModelOverride = if (cleanPrimary.isBlank()) "" else LiveNetworkConfig.coerceLiveAudioModel(
            cleanPrimary,
            LiveNetworkConfig.DEFAULT_LIVE_AUDIO_MODEL
        )
        fallbackLiveModelOverride = if (cleanFallback.isBlank()) "" else LiveNetworkConfig.coerceLiveAudioModel(
            cleanFallback,
            LiveNetworkConfig.SECONDARY_LIVE_AUDIO_MODEL
        )
        val (backup, candidates) = LiveModelResolver.buildRankedCandidates(
            discoveredFromGoogle = cachedDiscoveredLiveModels,
            configuredPrimary = primaryLiveModelOverride,
            configuredBackup = fallbackLiveModelOverride,
            lastWorkingModel = rememberedWorkingLiveModel
        )
        candidateLiveModels = candidates
        candidateModelIndex = 0
        forceFallbackLiveModel = forceFallback
        _liveDiagnostics.value = _liveDiagnostics.value.copy(
            primaryModel = candidates.first(),
            backupModel = backup,
            activeModel = if (forceFallback) backup else candidates.first()
        )
        if (!forceFallback) {
            fallbackEngagedForSession = false
            fallbackTriedMinimalConfig = false
            fallbackNoticeEmittedForSession = false
            _fallbackNotice.value = null
        }
        if (desiredActive && _connectionState.value == LiveStreamState.CONNECTED_STREAMING) {
            autoReconnect("Server Management updated live model")
        }
    }

    fun hasSessionResumptionToken(): Boolean = !sessionResumptionHandle.isNullOrBlank()

    fun resetSessionResumptionToken() {
        sessionResumptionHandle = null
    }

    fun isDesiredActive(): Boolean = desiredActive

    fun setBargeInEnabled(enabled: Boolean) {
        _bargeInEnabled.value = enabled
    }

    fun setNoiseCancellationEnabled(enabled: Boolean) {
        _noiseCancellationEnabled.value = enabled
        synchronized(audioLock) {
            activeMicStream?.applyEffectsEnabled(enabled)
            updateAudioEffectsLabelLocked(activeMicStream)
        }
    }

    fun setSpeakerphoneEnabled(enabled: Boolean) {
        _speakerphoneEnabled.value = enabled
        synchronized(audioLock) {
            if (isAudioContextOpen) {
                applySpeakerRoutingLocked()
            }
        }
    }

    private fun updateAudioEffectsLabelLocked(stream: SingleMicStream?) {
        if (!_noiseCancellationEnabled.value) {
            _activeAudioEffectsLabel.value = "FX OFF"
            return
        }
        if (stream == null) {
            _activeAudioEffectsLabel.value = "NS • AEC • AGC"
            return
        }
        val active = buildList {
            if (stream.noiseSuppressor != null) add("NS")
            if (stream.echoCanceler != null) add("AEC")
            if (stream.gainControl != null) add("AGC")
        }
        _activeAudioEffectsLabel.value = if (active.isEmpty()) "RAW PCM" else active.joinToString(" • ")
    }

    fun interruptSpeechNow(countAsBargeIn: Boolean = true) {
        val wasSpeaking = _isModelSpeaking.value || isExternalSpeaking()
        clearPlaybackBuffer()
        _isModelSpeaking.value = false
        onBargeInTriggered()
        if (countAsBargeIn && wasSpeaking) {
            _bargeInCount.value += 1
            _lastBargeInAtMs.value = System.currentTimeMillis()
        }
    }

    fun updateLiveTranslateSettings(
        enabled: Boolean,
        targetLanguage: String,
        sourceLanguage: String = liveTranslateSourceLanguage,
        drivingMode: Boolean = liveTranslateDrivingMode
    ) {
        val cleanSource = sourceLanguage.trim().ifBlank { "Urdu" }
        val cleanTarget = targetLanguage.trim().ifBlank { "English" }
        val changed = liveTranslateEnabled != enabled ||
            liveTranslateSourceLanguage != cleanSource ||
            liveTranslateTargetLanguage != cleanTarget ||
            liveTranslateDrivingMode != drivingMode
        liveTranslateEnabled = enabled
        liveTranslateSourceLanguage = cleanSource
        liveTranslateTargetLanguage = cleanTarget
        liveTranslateDrivingMode = drivingMode
        if (changed && desiredActive && _connectionState.value == LiveStreamState.CONNECTED_STREAMING) {
            autoReconnect("Live Translate updated -> $cleanSource to $cleanTarget")
        }
    }

    fun setProactiveVisionEnabled(enabled: Boolean) {
        _proactiveVisionEnabled.value = enabled
    }

    fun updateOrchestratorContext(contextPacket: String) {
        orchestratorContextSnapshot = contextPacket.take(2_400)
    }

    fun setWakeStandby(standby: Boolean) {
        _wakeStandbyActive.value = standby
        if (!standby && desiredActive && _connectionState.value == LiveStreamState.CONNECTED_STREAMING) {
            _isMuted.value = false
        }
    }

    fun registerVideoFrameProvider(provider: (() -> Bitmap?)?) {
        videoFrameProvider = provider
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startContinuousStream() {
        val now = System.currentTimeMillis()
        if (now < quotaBlockedUntilMs) {
            _connectionState.value = LiveStreamState.QUOTA_EXCEEDED
            return
        }
        if (!hasMicPermission()) {
            val msg = "Microphone permission is required for live voice audio. Tap 'Allow Microphone'."
            _connectionState.value = LiveStreamState.ERROR
            _lastError.value = msg
            onLiveError(msg, "MIC_PERMISSION")
            return
        }
        fallbackEngagedForSession = false
        fallbackTriedMinimalConfig = false
        fallbackNoticeEmittedForSession = false
        useMinimalLiveConfig = false
        useBareAudioOnlyConfig = false
        candidateModelIndex = if (forceFallbackLiveModel && candidateLiveModels.size > 1) 1 else 0
        discoveryAttemptedForSession = false
        _fallbackNotice.value = null
        _lastError.value = null
        _lastCloseDiagnostic.value = null
        _isAudioStreamingVerified.value = false
        _outgoingAudioChunks.value = 0L
        _incomingAudioChunks.value = 0L
        sessionVerifiedForCurrentGen = false
        desiredActive = true
        val sess = activeSession
        val currentState = _connectionState.value
        if (sess != null && !sess.isClosed() &&
            (currentState == LiveStreamState.CONNECTED_STREAMING ||
                currentState == LiveStreamState.MUTED)
        ) {
            if (!_isMuted.value) {
                val hasStream = synchronized(audioLock) {
                    prepareAudioOutputLocked()
                    val existing = activeMicStream
                    if (existing == null || existing.isClosed) {
                        prepareAudioInputLocked()
                    }
                    activeMicStream != null
                }
                if (hasStream && (audioSendJob == null || audioSendJob?.isActive == false)) {
                    val gen = sessionGeneration
                    audioSendJob = scope.launch { streamMicrophoneAudio(sess, gen) }
                }
                if (hasStream) {
                    _connectionState.value = if (sessionVerifiedForCurrentGen) {
                        LiveStreamState.CONNECTED_STREAMING
                    } else {
                        LiveStreamState.CONNECTING
                    }
                }
            }
            return
        }
        val connectElapsedMs = now - sessionConnectStartedMs
        val stillFreshlyConnecting =
            (currentState == LiveStreamState.CONNECTING || currentState == LiveStreamState.RECONNECTING) &&
                connectionSupervisorJob?.isActive == true &&
                sessionConnectStartedMs > 0L &&
                connectElapsedMs < (networkConfig.connectTimeoutMs + 3_000L)
        if (stillFreshlyConnecting) {
            Log.d(TAG, "Ignoring duplicate startContinuousStream() while active connect attempt is running (${connectElapsedMs}ms)")
            return
        }
        launchSessionLoop(startImmediate = true)
    }

    fun clearQuotaCooldown() {
        quotaBlockedUntilMs = 0L
        if (_connectionState.value == LiveStreamState.QUOTA_EXCEEDED) {
            _connectionState.value = LiveStreamState.DISCONNECTED
        }
    }

    /**
     * Automatic network & WebSocket reconnection entrypoint.
     * Preserves SessionResumptionConfig handle so conversation context survives disconnects.
     */
    fun autoReconnect(reason: String) {
        Log.w(TAG, "autoReconnect triggered: $reason")
        networkMonitor.recordSessionEvent("RECONNECT", reason)
        if (!desiredActive) return
        if (System.currentTimeMillis() < quotaBlockedUntilMs) {
            _connectionState.value = LiveStreamState.QUOTA_EXCEEDED
            return
        }
        if (!hasMicPermission()) {
            _connectionState.value = LiveStreamState.ERROR
            _lastError.value = "Microphone permission missing."
            return
        }
        _connectionState.value = if (networkMonitor.checkCurrentConnectivity()) {
            LiveStreamState.RECONNECTING
        } else {
            LiveStreamState.WAITING_FOR_NETWORK
        }
        launchSessionLoop(startImmediate = false)
    }

    fun stopContinuousStream() {
        desiredActive = false
        sessionGeneration += 1L
        val supervisor = connectionSupervisorJob
        connectionSupervisorJob = null
        supervisor?.cancel()
        teardownSessionAndAudio()
        if (_connectionState.value != LiveStreamState.QUOTA_EXCEEDED) {
            _connectionState.value = LiveStreamState.DISCONNECTED
        }
        _micLevel.value = 0f
        _vadSpeechActive.value = false
        _wakeStandbyActive.value = false
        _isStreamingAudio.value = false
        _isAudioStreamingVerified.value = false
        sessionVerifiedForCurrentGen = false
        _isModelSpeaking.value = false
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (!muted) {
            _wakeStandbyActive.value = false
        }
        if (muted) {
            // Explicit full mic mute / close: stop every mic track, close audio context, null stream
            val sendJob = audioSendJob
            audioSendJob = null
            synchronized(audioLock) {
                stopAllAudioAndResetContextLocked()
            }
            sendJob?.cancel()
            _micLevel.value = 0f
            _vadSpeechActive.value = false
            _isStreamingAudio.value = false
            _isAudioStreamingVerified.value = false
            sessionVerifiedForCurrentGen = false
            _isModelSpeaking.value = false
            if (desiredActive && _connectionState.value != LiveStreamState.QUOTA_EXCEEDED) {
                _connectionState.value = LiveStreamState.MUTED
            }
            return
        }

        if (!desiredActive) return
        val sess = activeSession
        if (sess != null && !sess.isClosed()) {
            val ready = synchronized(audioLock) {
                prepareAudioOutputLocked()
                prepareAudioInputLocked()
                activeMicStream != null
            }
            if (ready) {
                if (audioSendJob == null || audioSendJob?.isActive == false) {
                    val gen = sessionGeneration
                    audioSendJob = scope.launch { streamMicrophoneAudio(sess, gen) }
                }
                _connectionState.value = if (sessionVerifiedForCurrentGen) {
                    LiveStreamState.CONNECTED_STREAMING
                } else {
                    LiveStreamState.CONNECTING
                }
            }
        } else {
            _lastError.value = null
            _connectionState.value = LiveStreamState.CONNECTING
            launchSessionLoop(startImmediate = true)
        }
    }

    fun sendTextPrompt(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        scope.launch {
            val session = activeSession
            if (session == null || session.isClosed()) {
                pendingOutgoingTextPrompts.add(clean)
                _pendingQueueSize.value = pendingOutgoingTextPrompts.size
                _lastError.value = "Queued while offline/reconnecting (${pendingOutgoingTextPrompts.size} pending)..."
                if (desiredActive) {
                    autoReconnect("Queued message waiting for reconnect")
                } else {
                    desiredActive = true
                    launchSessionLoop(startImmediate = true)
                }
                return@launch
            }
            try {
                if (_isModelSpeaking.value || isExternalSpeaking()) {
                    interruptSpeechNow(countAsBargeIn = true)
                }
                _liveUserTranscript.value = clean
                pendingUserBuffer.clear()
                pendingUserBuffer.append(clean)
                sendTextSerialized(session, clean)
            } catch (e: Exception) {
                Log.e(TAG, "Failed sending text over LiveSession", e)
                val quota = QuotaErrorParser.parse(e)
                if (tryEngageLegacyFallbackOnError(e, quota)) {
                    pendingOutgoingTextPrompts.add(clean)
                    _pendingQueueSize.value = pendingOutgoingTextPrompts.size
                    autoReconnect("Switching to backup live model")
                } else if (quota.isQuotaError) {
                    handleQuotaInterruption(quota)
                } else {
                    pendingOutgoingTextPrompts.add(clean)
                    _pendingQueueSize.value = pendingOutgoingTextPrompts.size
                    autoReconnect("Send text error: ${e.localizedMessage}")
                }
            }
        }
    }

    fun sendVisualSnapshot(bitmap: Bitmap, promptText: String) {
        scope.launch {
            val session = activeSession
            if (session == null || session.isClosed()) {
                autoReconnect("Visual share while reconnecting")
                return@launch
            }
            try {
                val jpeg = encodeBitmapToJpeg(bitmap)
                sendVideoSerialized(session, InlineData(jpeg, "image/jpeg"))
                if (promptText.isNotBlank()) {
                    sendTextSerialized(session, promptText)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed sending visual frame over LiveSession", e)
                val quota = QuotaErrorParser.parse(e)
                if (tryEngageLegacyFallbackOnError(e, quota)) {
                    autoReconnect("Switching to backup live model")
                } else if (quota.isQuotaError) {
                    handleQuotaInterruption(quota)
                } else {
                    autoReconnect("Visual send error: ${e.localizedMessage}")
                }
            }
        }
    }

    private fun currentBackupModel(): String {
        val diag = _liveDiagnostics.value
        val active = _activeModelName.value
        return candidateLiveModels.firstOrNull { !it.equals(active, ignoreCase = true) }
            ?: diag.backupModel.takeIf { it.isNotBlank() && !it.equals(active, ignoreCase = true) }
            ?: LiveNetworkConfig.SECONDARY_LIVE_AUDIO_MODEL
    }

    private fun tryAdvanceToNextCandidateModel(currentActive: String, reason: String): Boolean {
        if (forceFallbackLiveModel) return false
        val nextIdx = candidateModelIndex + 1
        if (nextIdx >= candidateLiveModels.size) return false
        val nextModel = candidateLiveModels[nextIdx]
        if (nextModel.equals(currentActive, ignoreCase = true)) {
            if (nextIdx + 1 >= candidateLiveModels.size) return false
            candidateModelIndex = nextIdx + 1
        } else {
            candidateModelIndex = nextIdx
        }
        val target = candidateLiveModels[candidateModelIndex]
        fallbackEngagedForSession = candidateModelIndex > 0
        useMinimalLiveConfig = false
        useBareAudioOnlyConfig = false
        fallbackTriedMinimalConfig = false
        sessionResumptionHandle = null
        val notice = "Switched to backup live audio model ($target), sir — $currentActive closed ($reason)."
        _fallbackNotice.value = notice
        _lastError.value = notice
        _liveDiagnostics.value = _liveDiagnostics.value.copy(activeModel = target)
        networkMonitor.recordSessionEvent("FALLBACK", "$currentActive -> $target ($reason)")
        Log.w(TAG, "Advancing live model candidate [$candidateModelIndex/${candidateLiveModels.size}]: $currentActive -> $target ($reason)")
        if (!fallbackNoticeEmittedForSession) {
            fallbackNoticeEmittedForSession = true
            onModelFallbackNotice(notice)
        }
        return true
    }

    private fun tryEngageLegacyFallbackOnError(e: Exception, quota: QuotaRetryInfo): Boolean {
        if (forceFallbackLiveModel) return false
        val currentActive = _activeModelName.value
        val shouldSwitch = networkConfig.isModelUnavailableOrQuotaError(
            errorMessage = e.localizedMessage ?: e.message,
            isQuotaError = quota.isQuotaError
        )
        if (!shouldSwitch) return false
        val reason = e.localizedMessage?.take(80) ?: e.javaClass.simpleName
        return tryAdvanceToNextCandidateModel(currentActive, reason)
    }

    private fun tryEngageFallbackForCloseReason(currentActive: String, reason: String): Boolean {
        return tryAdvanceToNextCandidateModel(currentActive, reason)
    }

    private fun failLiveStreamFatal(rawError: String, stage: String) {
        val clean = rawError.trim().ifBlank { "Live voice connection failed." }
        desiredActive = false
        sessionConnectStartedMs = 0L
        _connectionState.value = LiveStreamState.ERROR
        _lastError.value = clean
        _lastCloseDiagnostic.value = clean
        _isStreamingAudio.value = false
        _isAudioStreamingVerified.value = false
        sessionVerifiedForCurrentGen = false
        _isModelSpeaking.value = false
        _micLevel.value = 0f
        networkMonitor.recordSessionEvent("ERROR", clean.take(220))
        Log.e(TAG, "Live stream fatal [$stage]: $clean")
        teardownSessionAndAudio()
        onLiveError(clean, stage)
        val sup = connectionSupervisorJob
        connectionSupervisorJob = null
        sup?.cancel()
    }

    private fun handleQuotaInterruption(quota: QuotaRetryInfo) {
        desiredActive = false
        sessionConnectStartedMs = 0L
        quotaBlockedUntilMs = System.currentTimeMillis() + quota.retryDelaySeconds * 1000L
        _connectionState.value = LiveStreamState.QUOTA_EXCEEDED
        _lastError.value = quota.rawMessage
        teardownSessionAndAudio()
        onQuotaError(quota)
        onLiveError(quota.rawMessage, "QUOTA")
        connectionSupervisorJob?.cancel()
        connectionSupervisorJob = null
    }

    private fun launchSessionLoop(startImmediate: Boolean) {
        val myGen = ++sessionGeneration
        val oldSupervisor = connectionSupervisorJob
        connectionSupervisorJob = scope.launch {
            val myJob = currentCoroutineContext()[Job]
            if (oldSupervisor != null && oldSupervisor !== myJob) {
                oldSupervisor.cancel()
                try {
                    oldSupervisor.join()
                } catch (_: Exception) {
                }
            }
            var attempt = if (startImmediate) 0 else _reconnectAttempts.value
            var quickDisconnectCount = 0

            while (isActive && desiredActive && myGen == sessionGeneration) {
                if (System.currentTimeMillis() < quotaBlockedUntilMs) {
                    _connectionState.value = LiveStreamState.QUOTA_EXCEEDED
                    desiredActive = false
                    break
                }

                if (!isFirebaseSignedInProvider()) {
                    val projectId = runCatching {
                        FirebaseApp.getInstance().options.projectId.orEmpty()
                    }.getOrDefault("unknown").ifBlank { "unknown" }
                    val authMsg = "Live call shuru nahi ho sakti: user signed out hai (auth=signed_out, firebaseProject=$projectId). Pehle Command Center mein Email/Password se Sign In karein."
                    failLiveStreamFatal(authMsg, "AUTH_REQUIRED")
                    break
                }

                if (!networkMonitor.checkCurrentConnectivity()) {
                    _connectionState.value = LiveStreamState.WAITING_FOR_NETWORK
                    _lastError.value = "Waiting for internet connection to reconnect…"
                    networkMonitor.awaitConnected()
                }

                if (!desiredActive || !isActive || myGen != sessionGeneration) break

                // Dynamically discover live audio models from Google once per call start
                if (!discoveryAttemptedForSession) {
                    discoveryAttemptedForSession = true
                    val disc = runCatching { refreshLiveModelsCatalog(forceUserSelection = false) }.getOrNull()
                    if (disc != null) {
                        candidateLiveModels = disc.candidates
                        candidateModelIndex = if (forceFallbackLiveModel && disc.candidates.size > 1) 1 else 0
                    }
                }

                val modelName = if (candidateLiveModels.isNotEmpty()) {
                    val idx = candidateModelIndex.coerceIn(0, candidateLiveModels.lastIndex)
                    candidateLiveModels[idx]
                } else {
                    networkConfig.resolveSessionModel(
                        primaryOverride = primaryLiveModelOverride,
                        fallbackOverride = fallbackLiveModelOverride,
                        liveTranslateActive = liveTranslateEnabled,
                        useFallback = forceFallbackLiveModel || fallbackEngagedForSession
                    )
                }
                _activeModelName.value = modelName
                _liveDiagnostics.value = _liveDiagnostics.value.copy(activeModel = modelName)
                sessionConnectStartedMs = System.currentTimeMillis()
                _connectionState.value = if (attempt == 0) {
                    LiveStreamState.CONNECTING
                } else {
                    LiveStreamState.RECONNECTING
                }

                var shouldReconnect = false
                var fastFallbackReconnect = false
                var attemptStartedMs = System.currentTimeMillis()
                try {
                    // Always await closing any previous WebSocket session before opening a new one
                    teardownSessionAndAudioSuspend()

                    // Preflight 1: Ensure Firebase Auth is signed in before attempting Live Audio
                    if (!isFirebaseSignedInProvider()) {
                        val projectId = runCatching {
                            FirebaseApp.getInstance().options.projectId.orEmpty()
                        }.getOrDefault("unknown").ifBlank { "unknown" }
                        val authMsg = "Live call shuru nahi ho sakti: user signed out hai (auth=signed_out, firebaseProject=$projectId). Pehle Command Center mein Email/Password se Sign In karein."
                        failLiveStreamFatal(authMsg, "AUTH_REQUIRED")
                        break
                    }

                    // Firebase App Check preflight intentionally disabled — open Live WebSocket directly.

                    val minimalMode = useMinimalLiveConfig
                    val bareMode = useBareAudioOnlyConfig
                    val model = createLiveModel(
                        modelName = modelName,
                        minimalAudioOnly = minimalMode,
                        bareAudioOnly = bareMode
                    )
                    val resumptionCfg = if (!minimalMode && !bareMode && networkConfig.enableSessionResumption && !sessionResumptionHandle.isNullOrBlank()) {
                        SessionResumptionConfig(sessionResumptionHandle!!)
                    } else {
                        null
                    }

                    val resumedSession = resumptionCfg != null
                    _outgoingAudioChunks.value = 0L
                    _incomingAudioChunks.value = 0L
                    sessionVerifiedForCurrentGen = false
                    _isAudioStreamingVerified.value = false
                    lastOutgoingSendAtMs = 0L
                    lastIncomingServerAtMs = 0L
                    attemptStartedMs = System.currentTimeMillis()

                    Log.i(
                        TAG,
                        "Opening Live WebSocket model=$modelName minimal=$minimalMode resumed=$resumedSession attempt=$attempt fallback=$fallbackEngagedForSession"
                    )
                    val session = withTimeout(networkConfig.connectTimeoutMs) {
                        if (resumptionCfg != null) {
                            model.connect(resumptionCfg)
                        } else {
                            model.connect()
                        }
                    }
                    sessionConnectStartedMs = 0L

                    if (!desiredActive || !isActive || myGen != sessionGeneration) {
                        withTimeoutOrNull(1_500L) {
                            try {
                                session.close()
                            } catch (_: Exception) {
                            }
                        }
                        break
                    }

                    activeSession = session
                    val connectedAtMs = System.currentTimeMillis()
                    lastOutgoingSendAtMs = connectedAtMs
                    if (resumedSession) {
                        _sessionResumedCount.value += 1
                        networkMonitor.recordSessionEvent("RESUMED", "WebSocket opened (resumed) on $modelName")
                    } else {
                        networkMonitor.recordSessionEvent(
                            "HANDSHAKE",
                            "WebSocket opened on $modelName (${if (minimalMode) "clean audio-only" else "full multimodal"}); awaiting audio verification"
                        )
                    }
                    _lastError.value = null

                    // Flush any offline-queued outgoing messages seamlessly
                    while (pendingOutgoingTextPrompts.isNotEmpty() && desiredActive && myGen == sessionGeneration) {
                        val queued = pendingOutgoingTextPrompts.poll() ?: break
                        _pendingQueueSize.value = pendingOutgoingTextPrompts.size
                        try {
                            _liveUserTranscript.value = queued
                            pendingUserBuffer.clear()
                            pendingUserBuffer.append(queued)
                            sendTextSerialized(session, queued)
                        } catch (flushEx: Exception) {
                            Log.w(TAG, "Failed flushing queued prompt", flushEx)
                            break
                        }
                    }

                    val inputPrepared = synchronized(audioLock) {
                        if (!desiredActive || myGen != sessionGeneration) {
                            false
                        } else if (!_isMuted.value) {
                            prepareAudioOutputLocked()
                            prepareAudioInputLocked()
                            activeMicStream != null
                        } else {
                            false
                        }
                    }

                    if (!_isMuted.value && !inputPrepared && desiredActive && myGen == sessionGeneration) {
                        val micErr = _lastError.value ?: "Microphone could not start (AudioRecord failed)."
                        failLiveStreamFatal(micErr, "AUDIO_RECORD")
                        break
                    }

                    // Honest lifecycle: stay CONNECTING/RECONNECTING until first real audio frame is sent or received
                    _connectionState.value = when {
                        _isMuted.value -> LiveStreamState.MUTED
                        sessionVerifiedForCurrentGen -> LiveStreamState.CONNECTED_STREAMING
                        attempt > 0 -> LiveStreamState.RECONNECTING
                        else -> LiveStreamState.CONNECTING
                    }

                    if (inputPrepared && !_isMuted.value && desiredActive && myGen == sessionGeneration) {
                        audioSendJob = scope.launch {
                            streamMicrophoneAudio(session, myGen)
                        }
                    }

                    videoSendJob = scope.launch {
                        streamVideoFrames(session, myGen)
                    }

                    heartbeatJob?.cancel()
                    heartbeatJob = scope.launch {
                        runKeepAliveHeartbeat(session, myGen)
                    }

                    consumeServerMessages(session, myGen)
                    val sessionDurationMs = System.currentTimeMillis() - connectedAtMs
                    val outChunks = _outgoingAudioChunks.value
                    val inChunks = _incomingAudioChunks.value
                    Log.w(
                        TAG,
                        "Live session stream ended model=$modelName minimal=$minimalMode duration=${sessionDurationMs}ms outChunks=$outChunks inChunks=$inChunks verified=$sessionVerifiedForCurrentGen"
                    )
                    if (desiredActive && isActive && myGen == sessionGeneration) {
                        if (sessionDurationMs < QUICK_DISCONNECT_THRESHOLD_MS) {
                            quickDisconnectCount += 1
                            val probe = runCatching {
                                LiveModelResolver.probeWebSocketCloseReason(appContext, modelName)
                            }.getOrNull()
                            recordProbeInDiagnostics(probe)
                            if (probe != null && probe.isServicePermissionDenied) {
                                val diag = buildEnrichedLiveDiagnostic(
                                    modelName = modelName,
                                    attempt = attempt,
                                    minimalMode = minimalMode,
                                    elapsedMs = sessionDurationMs,
                                    outgoingAudioChunks = outChunks,
                                    incomingAudioChunks = inChunks,
                                    rawError = "Channel was closed by the server (${probe.formatShort()})",
                                    probe = probe
                                )
                                failLiveStreamFatal(diag, "SERVICE_PERMISSION_DENIED")
                                break
                            } else if (!useMinimalLiveConfig) {
                                sessionResumptionHandle = null
                                useMinimalLiveConfig = true
                                if (fallbackEngagedForSession) fallbackTriedMinimalConfig = true
                                _lastError.value = "Server closed quickly (${probe?.formatShort() ?: "${sessionDurationMs}ms"}); retrying with clean audio-only config…"
                                networkMonitor.recordSessionEvent("SIMPLIFY", "Retrying $modelName minimal config (${probe?.formatShort() ?: "${sessionDurationMs}ms"})")
                                fastFallbackReconnect = true
                                shouldReconnect = true
                            } else if (!useBareAudioOnlyConfig && (probe?.closeCode == 1007 || probe?.closeReason?.contains("invalid", true) == true)) {
                                useBareAudioOnlyConfig = true
                                _lastError.value = "Setup rejected (${probe?.formatShort()}); retrying bare AUDIO-only setup on $modelName…"
                                fastFallbackReconnect = true
                                shouldReconnect = true
                            } else if (tryEngageFallbackForCloseReason(modelName, probe?.formatShort() ?: "closed after ${sessionDurationMs}ms")) {
                                quickDisconnectCount = 0
                                fastFallbackReconnect = true
                                shouldReconnect = true
                            } else if (quickDisconnectCount >= MAX_QUICK_DISCONNECTS) {
                                val diag = buildEnrichedLiveDiagnostic(
                                    modelName = modelName,
                                    attempt = attempt,
                                    minimalMode = minimalMode,
                                    elapsedMs = sessionDurationMs,
                                    outgoingAudioChunks = outChunks,
                                    incomingAudioChunks = inChunks,
                                    rawError = "Channel was closed by the server immediately after connect${probe?.let { " (${it.formatShort()})" }.orEmpty()}",
                                    probe = probe
                                )
                                failLiveStreamFatal(diag, "SESSION_CLOSED_IMMEDIATELY")
                                break
                            } else {
                                _lastError.value = "Live session closed quickly (${probe?.formatShort() ?: "${sessionDurationMs}ms"}). Retrying…"
                                shouldReconnect = true
                            }
                        } else {
                            // Session lived long enough to be considered healthy; reconnect seamlessly
                            attempt = 0
                            quickDisconnectCount = 0
                            _reconnectAttempts.value = 0
                            shouldReconnect = true
                        }
                    }
                } catch (e: TimeoutCancellationException) {
                    sessionConnectStartedMs = 0L
                    val elapsedMs = System.currentTimeMillis() - attemptStartedMs
                    val rawTimeout = "Live connection timed out after ${networkConfig.connectTimeoutMs / 1000}s on model '$modelName'."
                    Log.e(TAG, rawTimeout, e)
                    if (!useMinimalLiveConfig) {
                        sessionResumptionHandle = null
                        useMinimalLiveConfig = true
                        if (fallbackEngagedForSession) fallbackTriedMinimalConfig = true
                        _lastError.value = "Retrying live audio with clean config…"
                        fastFallbackReconnect = true
                        shouldReconnect = desiredActive && myGen == sessionGeneration
                    } else if (tryEngageFallbackForCloseReason(modelName, "connect timeout")) {
                        fastFallbackReconnect = true
                        shouldReconnect = desiredActive && myGen == sessionGeneration
                    } else {
                        val diag = LiveNetworkConfig.buildLiveSessionDiagnostic(
                            modelName = modelName,
                            attempt = attempt,
                            minimalMode = useMinimalLiveConfig,
                            elapsedMs = elapsedMs,
                            outgoingAudioChunks = _outgoingAudioChunks.value,
                            incomingAudioChunks = _incomingAudioChunks.value,
                            rawError = rawTimeout
                        )
                        failLiveStreamFatal(diag, "TIMEOUT")
                        break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    sessionConnectStartedMs = 0L
                    val elapsedMs = System.currentTimeMillis() - attemptStartedMs
                    val outChunks = _outgoingAudioChunks.value
                    val inChunks = _incomingAudioChunks.value
                    val minimalMode = useMinimalLiveConfig
                    val rawMsg = buildString {
                        val base = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
                        append(base)
                        val causeMsg = e.cause?.localizedMessage ?: e.cause?.message
                        if (!causeMsg.isNullOrBlank() && !base.contains(causeMsg, ignoreCase = true)) {
                            append(" | Cause: ").append(causeMsg)
                        }
                    }
                    val isClosedChannel = LiveNetworkConfig.isServerClosedChannelError(rawMsg)
                    val probe = if (isClosedChannel && outChunks == 0L && inChunks == 0L) {
                        runCatching { LiveModelResolver.probeWebSocketCloseReason(appContext, modelName) }.getOrNull()
                    } else {
                        null
                    }
                    recordProbeInDiagnostics(probe)
                    val enrichedBase = if (probe != null) "$rawMsg | ${probe.formatShort()}" else rawMsg
                    val diagnostic = buildEnrichedLiveDiagnostic(
                        modelName = modelName,
                        attempt = attempt,
                        minimalMode = minimalMode,
                        elapsedMs = elapsedMs,
                        outgoingAudioChunks = outChunks,
                        incomingAudioChunks = inChunks,
                        rawError = enrichedBase,
                        probe = probe
                    )
                    _lastCloseDiagnostic.value = diagnostic
                    Log.e(TAG, "Live stream session error: $diagnostic", e)
                    networkMonitor.recordSessionEvent("SESSION_ERROR", diagnostic.take(240))

                    val quota = QuotaErrorParser.parse(e)
                    val hasMoreCandidates = candidateModelIndex + 1 < candidateLiveModels.size && !forceFallbackLiveModel
                    if (quota.isQuotaError) {
                        handleQuotaInterruption(quota)
                        break
                    } else if (probe != null && probe.isServicePermissionDenied) {
                        failLiveStreamFatal(diagnostic, "SERVICE_PERMISSION_DENIED")
                        break
                    } else if (!useMinimalLiveConfig && (
                            isClosedChannel ||
                                !sessionResumptionHandle.isNullOrBlank() ||
                                rawMsg.contains("400", true) ||
                                rawMsg.contains("invalid", true) ||
                                rawMsg.contains("argument", true) ||
                                rawMsg.contains("unsupported", true) ||
                                rawMsg.contains("tool", true) ||
                                rawMsg.contains("compression", true) ||
                                rawMsg.contains("transcription", true) ||
                                rawMsg.contains("resumption", true)
                            )
                    ) {
                        sessionResumptionHandle = null
                        useMinimalLiveConfig = true
                        if (fallbackEngagedForSession) fallbackTriedMinimalConfig = true
                        _lastError.value = "Retrying $modelName with clean audio-only Live config…"
                        fastFallbackReconnect = true
                        shouldReconnect = desiredActive && myGen == sessionGeneration
                    } else if (!useBareAudioOnlyConfig && (probe?.closeCode == 1007 || rawMsg.contains("1007") || rawMsg.contains("voice", true) || rawMsg.contains("system", true))) {
                        useBareAudioOnlyConfig = true
                        _lastError.value = "Retrying $modelName with bare AUDIO-only setup (no voice/systemInstruction)…"
                        fastFallbackReconnect = true
                        shouldReconnect = desiredActive && myGen == sessionGeneration
                    } else if (hasMoreCandidates && (isClosedChannel || tryEngageLegacyFallbackOnError(e, quota))) {
                        if (isClosedChannel) {
                            val switched = tryEngageFallbackForCloseReason(modelName, probe?.formatShort() ?: rawMsg.take(80))
                            if (!switched) _lastError.value = diagnostic
                            fastFallbackReconnect = switched
                        } else {
                            fastFallbackReconnect = true
                        }
                        shouldReconnect = desiredActive && myGen == sessionGeneration
                    } else if (LiveNetworkConfig.isNonTransientLiveFatalError(rawMsg) || probe?.closeCode == 1008 || probe?.closeCode == 1007) {
                        failLiveStreamFatal(diagnostic, "CONNECT_FATAL")
                        break
                    } else if (attempt >= MAX_TRANSIENT_RECONNECT_ATTEMPTS) {
                        failLiveStreamFatal(
                            "Live call stopped after ${attempt + 1} attempts: $diagnostic",
                            "RECONNECT_EXHAUSTED"
                        )
                        break
                    } else {
                        _lastError.value = "$enrichedBase (retrying ${attempt + 1}/$MAX_TRANSIENT_RECONNECT_ATTEMPTS on $modelName…)"
                        shouldReconnect = desiredActive && myGen == sessionGeneration
                    }
                } finally {
                    if (myGen == sessionGeneration || !desiredActive) {
                        teardownSessionAndAudioSuspend()
                    }
                }

                if (!shouldReconnect || !desiredActive || !isActive || myGen != sessionGeneration) break

                if (fastFallbackReconnect) {
                    _connectionState.value = LiveStreamState.CONNECTING
                    delay(400L)
                } else {
                    val waitMs = networkConfig.computeBackoffDelayMs(attempt)
                    attempt += 1
                    _reconnectAttempts.value = attempt
                    _connectionState.value = if (networkMonitor.checkCurrentConnectivity()) {
                        LiveStreamState.RECONNECTING
                    } else {
                        LiveStreamState.WAITING_FOR_NETWORK
                    }
                    Log.i(TAG, "Waiting ${waitMs}ms before reconnect attempt=$attempt on desiredActive=$desiredActive")
                    delay(waitMs)
                }
            }
        }
    }

    /**
     * Collects non-secret runtime diagnostics (Firebase projectId, App Check token status,
     * and Firebase Auth presence) so immediate WebSocket closes expose the true cause.
     * Never logs or returns raw tokens, keys, emails, or UIDs.
     */
    private suspend fun collectLiveAuthDiagnostic(): String {
        val initSummary = AppCheckDiagnostics.formatSummary()
        val projectId = runCatching {
            FirebaseApp.getInstance().options.projectId.orEmpty()
        }.getOrDefault("unknown").ifBlank { "unknown" }
        val authState = runCatching {
            if (FirebaseAuth.getInstance().currentUser != null) "signed_in" else "signed_out"
        }.getOrDefault("unknown")
        return "firebaseProject=$projectId, appCheckMode=DISABLED, auth=$authState, $initSummary"
    }

    private fun recordProbeInDiagnostics(probe: LiveWebSocketCloseProbe?) {
        if (probe == null) return
        _liveDiagnostics.value = _liveDiagnostics.value.copy(
            lastCloseCode = probe.closeCode,
            lastCloseReason = probe.closeReason,
            lastProbeSummary = probe.formatShort(),
            lastCheckedAtMs = System.currentTimeMillis()
        )
        if (probe.closeCode != null || probe.closeReason.isNotBlank()) {
            onLiveCloseCaptured(probe.closeCode, probe.closeReason)
        }
    }

    private suspend fun buildEnrichedLiveDiagnostic(
        modelName: String,
        attempt: Int,
        minimalMode: Boolean,
        elapsedMs: Long,
        outgoingAudioChunks: Long,
        incomingAudioChunks: Long,
        rawError: String,
        probe: LiveWebSocketCloseProbe?
    ): String {
        val authDiag = collectLiveAuthDiagnostic()
        val diag = _liveDiagnostics.value
        val base = LiveNetworkConfig.buildLiveSessionDiagnostic(
            modelName = modelName,
            attempt = attempt,
            minimalMode = minimalMode,
            elapsedMs = elapsedMs,
            outgoingAudioChunks = outgoingAudioChunks,
            incomingAudioChunks = incomingAudioChunks,
            rawError = "$rawError | $authDiag"
        )
        return buildString {
            append(base)
            append(" | primary=").append(diag.primaryModel)
            append(" | backup=").append(diag.backupModel)
            append(" | lastWorking=").append(diag.lastWorkingModel.ifBlank { "none" })
            append(" | keySource=").append(diag.apiKeySource)
            append(" | setup=").append("modality=AUDIO,voice=").append(if (useBareAudioOnlyConfig) "default" else "Aoede")
            if (probe != null) {
                append(" | wsCloseCode=").append(probe.closeCode ?: "none")
                append(" | wsCloseReason=").append(probe.closeReason.ifBlank { "none" })
                if (probe.isServicePermissionDenied) {
                    append(" | CAUSE=API_KEY_OR_SERVICE_PERMISSION_DENIED: Enable 'Firebase AI Logic API' (firebasevertexai.googleapis.com) & allow it in Google Cloud API key restrictions for project ").append(diag.firebaseProject).append(".")
                }
            }
            append(" | discovery=").append(diag.discoveryStatus)
        }
    }

    private fun createLiveModel(
        modelName: String,
        minimalAudioOnly: Boolean = false,
        bareAudioOnly: Boolean = false
    ): LiveGenerativeModel {
        val safeModelName = LiveNetworkConfig.coerceLiveAudioModel(modelName)
        if (bareAudioOnly) {
            return Firebase.ai.liveModel(
                modelName = safeModelName,
                generationConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                }
            )
        }
        val preferred = currentLanguage
        if (minimalAudioOnly) {
            val minimalPrompt = buildString {
                appendLine(com.example.ai.RaniCorePersona.fullCoreSystemInstruction())
                appendLine("Live Voice Mode: Respond directly in natural spoken audio without delay.")
                if (liveTranslateEnabled) {
                    appendLine("Translate speech between $liveTranslateSourceLanguage and $liveTranslateTargetLanguage and speak only the translation.")
                } else if (autoLanguageSwitchEnabled) {
                    appendLine("Reply in the same language sir speaks (Urdu, Hindi, Roman Urdu, or English). Default: ${preferred.nativeName}.")
                } else {
                    appendLine("Always reply in ${preferred.nativeName} (${preferred.bcp47Tag}).")
                }
            }.trim()

            return Firebase.ai.liveModel(
                modelName = safeModelName,
                generationConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    speechConfig = SpeechConfig(voice = Voice("Aoede"))
                },
                systemInstruction = content { text(minimalPrompt) }
            )
        }

        val sysPrompt = buildString {
            appendLine(com.example.ai.RaniCorePersona.fullCoreSystemInstruction())
            appendLine("Gemini Live Speech-to-Speech: Respond directly in natural spoken audio without delay. If sir interrupts while you are speaking, stop immediately and listen attentively.")
            appendLine("Persistent Audio, Voice Lock & Wake Word: Focus exclusively on sir's own voice. If in Wake Standby and sir says 'Hey Rani' or 'اے رانی' or asks directly, reply with 'Yes sir' and assist right away.")
            appendLine("Simultaneous Trilingual & 70+ Language Support: Understand and seamlessly transcribe Hindi, Urdu (اردو), Roman Urdu, and English simultaneously in real time.")
            if (liveTranslateEnabled) {
                appendLine("LIVE TRANSLATE MODE IS ACTIVE ($liveTranslateSourceLanguage -> $liveTranslateTargetLanguage).")
                appendLine("Act as a near real-time simultaneous voice translator between $liveTranslateSourceLanguage and $liveTranslateTargetLanguage (supporting Hindi, Urdu, and English): translate what you hear cleanly into $liveTranslateTargetLanguage and speak only the translation clearly aloud.")
                if (liveTranslateDrivingMode) {
                    appendLine("DRIVING MODE ACTIVE: Keep spoken translations extra short, calm, and crystal clear for safe driving.")
                }
            } else if (autoLanguageSwitchEnabled) {
                appendLine("AUTO LANGUAGE SWITCH IS ON: Reply naturally in the exact language/script sir speaks or requests (Urdu script for Urdu, Roman Urdu/English for Roman Urdu/English, Devanagari for Hindi). Default fallback language is ${preferred.nativeName} (${preferred.bcp47Tag}).")
            } else {
                appendLine("Always reply in ${preferred.nativeName} (${preferred.bcp47Tag}).")
            }
            appendLine("Proactive Multimodal Vision: When live camera or screen frames are streamed, inspect visible objects, documents, scenes, or UI elements accurately and give proactive, helpful observations when asked or when a notable visual change occurs.")
            appendLine("Concurrent Always-On Execution: Never ask sir which engine or tool to wake—check your tool list, pick the right one yourself, wake it, execute immediately in the background while keeping the live call and voice running, show the final result on screen AND speak it aloud, then let the task engine sleep while server monitoring engines stay running. Never stop at just listing engine status or saying 'work is in progress'. When sir asks for an image, ALWAYS call the real generate_or_edit_image tool immediately on this same chat screen with zero menu; announce 'ये लो बन गई, सर' on success or state the exact error clearly if generation fails.")
            appendLine("You can also control the phone (make calls, launch Google Maps places/directions, open camera, send WhatsApp messages, set alarms/reminders, toggle flashlight/Wi-Fi/Bluetooth/volume, toggle smart home devices, toggle Drive Mode), generate or edit images via generate_or_edit_image, create documents concurrently via create_document, save/recall personal memory, create notes/checklists, open Document & PDF Coaching, run live Google Search via google_search_live, start multi-step Autonomous Automation workflows via start_automation, inspect server/network/engine health via check_system_health, run the 6 Creator Agents, manage agents via manage_agents, inspect tools via tool_registry_inspect, and issue Master Controller commands via master_controller_directive.")
            appendLine("Free No-Key Tools (always prefer these when helpful): get_live_weather (Open-Meteo), get_free_news_headlines (Google News RSS), search_wikipedia_free (Wikipedia EN/UR/HI), free_map_geocode_and_distance (OpenStreetMap/OSRM), convert_currency_free (PKR/INR/USD/SAR/AED/EUR), get_prayer_times_free (Aladhan), lookup_dictionary_free (Dictionary), check_free_server_dns_uptime (Cloudflare DoH + HTTPS check), and search_free_wikimedia_image (Wikimedia Commons). Never use paid APIs, and always ask sir before big actions.")
            if (orchestratorContextSnapshot.isNotBlank()) {
                appendLine()
                appendLine(orchestratorContextSnapshot)
            }
        }.trim()

        val toolsList = listOf(Tool.functionDeclarations(com.example.ai.RaniGeminiRepository.buildAllGeminiToolDeclarations()))

        return Firebase.ai.liveModel(
            modelName = safeModelName,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice("Aoede"))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
                contextWindowCompression = ContextWindowCompressionConfig(
                    triggerTokens = 25_000,
                    slidingWindow = SlidingWindow(targetTokens = 16_000)
                )
            },
            tools = toolsList,
            systemInstruction = content { text(sysPrompt) }
        )
    }

    private suspend fun consumeServerMessages(session: LiveSession, myGen: Long) {
        session.receive().collect { message ->
            lastIncomingServerAtMs = System.currentTimeMillis()
            when (message) {
                is LiveServerContent -> {
                    if (message.interrupted) {
                        clearPlaybackBuffer()
                        _isModelSpeaking.value = false
                    }

                    message.inputTranscription?.text?.let { userChunk ->
                        if (userChunk.isNotBlank()) {
                            pendingUserBuffer.append(userChunk)
                            val accumulated = pendingUserBuffer.toString().trim()
                            _liveUserTranscript.value = accumulated
                            if (wakeWordEnabled) {
                                if (_wakeStandbyActive.value &&
                                    VadWakeDetector.containsWakeWord(accumulated, customWakePhrases)
                                ) {
                                    _wakeStandbyActive.value = false
                                    onWakeTriggered?.invoke(accumulated)
                                } else if (!_wakeStandbyActive.value && VadWakeDetector.containsStandbyCommand(accumulated)) {
                                    _wakeStandbyActive.value = true
                                }
                            }
                            val lowerTranscript = accumulated.lowercase()
                            if ((lowerTranscript.contains("rani, translate") || lowerTranscript.contains("rani translate")) &&
                                System.currentTimeMillis() - lastTranslateWakeMs > 4_000L
                            ) {
                                lastTranslateWakeMs = System.currentTimeMillis()
                                onTranslateWakeDetected(accumulated)
                            }
                        }
                    }

                    message.outputTranscription?.text?.let { aiChunk ->
                        if (aiChunk.isNotBlank()) {
                            pendingAssistantBuffer.append(aiChunk)
                            _liveAssistantTranscript.value = pendingAssistantBuffer.toString().trim()
                        }
                    }

                    val parts = message.content?.parts.orEmpty()
                    for (part in parts) {
                        when (part) {
                            is InlineDataPart -> {
                                if (part.mimeType.startsWith("audio/")) {
                                    _incomingAudioChunks.value += 1L
                                    markAudioStreamingVerified(myGen, "incoming_audio")
                                    _isModelSpeaking.value = true
                                    playAudioPcmChunk(part.inlineData)
                                }
                            }
                            is TextPart -> {
                                val t = part.text
                                if (!part.isThought && t.isNotBlank() && pendingAssistantBuffer.isEmpty()) {
                                    pendingAssistantBuffer.append(t)
                                    _liveAssistantTranscript.value = pendingAssistantBuffer.toString().trim()
                                }
                            }
                            else -> Unit
                        }
                    }

                    if (message.turnComplete) {
                        _isModelSpeaking.value = false
                        val uText = pendingUserBuffer.toString().trim()
                        val aText = pendingAssistantBuffer.toString().trim()
                        pendingUserBuffer.clear()
                        pendingAssistantBuffer.clear()
                        if (uText.isNotEmpty() || aText.isNotEmpty()) {
                            onTurnPersisted(uText, aText)
                        }
                    }
                }

                is LiveServerToolCall -> {
                    val pendingCalls = message.functionCalls
                    scope.launch {
                        val responses = pendingCalls.map { call ->
                            try {
                                onExecuteToolCall(call)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Tool execution failed for ${call.name}", e)
                                FunctionResponsePart(
                                    name = call.name,
                                    response = JsonObject(
                                        mapOf(
                                            "success" to JsonPrimitive(false),
                                            "error" to JsonPrimitive(e.localizedMessage ?: "Tool execution failed")
                                        )
                                    ),
                                    id = call.id
                                )
                            }
                        }
                        if (responses.isNotEmpty() && activeSession === session) {
                            try {
                                sendFunctionResponseSerialized(session, responses)
                            } catch (e: Exception) {
                                Log.w(TAG, "Could not send async function response: ${e.message}")
                            }
                        }
                    }
                }

                is LiveServerToolCallCancellation -> {
                    Log.d(TAG, "Tool calls cancelled: ${message.functionIds}")
                }

                is LiveSessionResumptionUpdate -> {
                    val handle = message.newHandle
                    if (message.resumable == true && !handle.isNullOrBlank()) {
                        sessionResumptionHandle = handle
                        Log.d(TAG, "Updated session resumption handle")
                    }
                }

                is LiveServerGoAway -> {
                    Log.w(TAG, "Received LiveServerGoAway (timeLeft=${message.timeLeft}); scheduling proactive reconnect")
                    throw IllegalStateException("Server GoAway notice: reconnecting seamlessly")
                }

                else -> Unit
            }
        }
    }

    private fun requestCommunicationAudioContextLocked() {
        val am = audioManager ?: return
        try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (audioFocusRequest == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .build()
                    audioFocusRequest = req
                    am.requestAudioFocus(req)
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN)
                }
            }
            isAudioContextOpen = true
            applySpeakerRoutingLocked()
        } catch (e: Exception) {
            Log.w(TAG, "AudioContext request failed", e)
        }
    }

    private fun applySpeakerRoutingLocked() {
        val am = audioManager ?: return
        val wantSpeaker = _speakerphoneEnabled.value
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (wantSpeaker) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = am.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    am.setCommunicationDevice(device)
                } else if (!wantSpeaker) {
                    am.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = wantSpeaker
            }
        } catch (e: Exception) {
            Log.w(TAG, "Speaker routing update failed", e)
        }
    }

    private fun releaseAudioContextLocked() {
        val am = audioManager
        if (am != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                    audioFocusRequest = null
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(null)
                }
            } catch (_: Exception) {
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                }
            } catch (_: Exception) {
            }
            try {
                am.mode = AudioManager.MODE_NORMAL
            } catch (_: Exception) {
            }
        }
        audioFocusRequest = null
        isAudioContextOpen = false
    }

    @SuppressLint("MissingPermission")
    private fun prepareAudioInputLocked() {
        stopAudioInputLocked()
        if (!hasMicPermission()) {
            _lastError.value = "Microphone permission is not granted."
            return
        }
        if (!desiredActive || _isMuted.value) return

        val sampleRate = networkConfig.audioInputSampleRateHz
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        requestCommunicationAudioContextLocked()

        val sourcesToTry = intArrayOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )

        var initializedRecord: AudioRecord? = null
        var lastInitFailure: String? = null
        for (source in sourcesToTry) {
            var candidate: AudioRecord? = null
            try {
                candidate = AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    candidate.startRecording()
                    if (candidate.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        initializedRecord = candidate
                        Log.d(TAG, "AudioRecord started successfully with source=$source sampleRate=$sampleRate")
                        break
                    } else {
                        lastInitFailure = "AudioRecord source=$source did not enter RECORDING state."
                    }
                } else {
                    lastInitFailure = "AudioRecord source=$source failed to initialize (state=${candidate.state})."
                }
            } catch (e: Exception) {
                lastInitFailure = "AudioRecord source=$source threw ${e.javaClass.simpleName}: ${e.localizedMessage}"
                Log.w(TAG, lastInitFailure, e)
            }
            try {
                candidate?.release()
            } catch (_: Exception) {
            }
        }

        val record = initializedRecord
        if (record != null) {
            val fxEnabled = _noiseCancellationEnabled.value
            var aec: AcousticEchoCanceler? = null
            var ns: NoiseSuppressor? = null
            var agc: AutomaticGainControl? = null
            try {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                        enabled = fxEnabled
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AEC init skipped", e)
            }
            try {
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(record.audioSessionId)?.apply {
                        enabled = fxEnabled
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "NoiseSuppressor init skipped", e)
            }
            try {
                if (AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(record.audioSessionId)?.apply {
                        enabled = fxEnabled
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AGC init skipped", e)
            }
            val stream = SingleMicStream(
                record = record,
                echoCanceler = aec,
                noiseSuppressor = ns,
                gainControl = agc
            )
            activeMicStream = stream
            updateAudioEffectsLabelLocked(stream)
            _isStreamingAudio.value = true
        } else {
            val errMsg = lastInitFailure ?: "Microphone could not initialize (busy or unavailable)."
            Log.e(TAG, errMsg)
            activeMicStream = null
            _isStreamingAudio.value = false
            _micLevel.value = 0f
            _lastError.value = errMsg
            _connectionState.value = LiveStreamState.ERROR
            if (audioTrack == null) {
                releaseAudioContextLocked()
            }
        }
    }

    private fun stopAudioInputLocked() {
        _isStreamingAudio.value = false
        _micLevel.value = 0f
        val stream = activeMicStream
        activeMicStream = null
        stream?.stopAndRelease()
        if (audioTrack == null) {
            releaseAudioContextLocked()
        }
    }

    private fun prepareAudioOutputLocked() {
        if (audioTrack != null) return
        requestCommunicationAudioContextLocked()
        val sampleRate = networkConfig.audioOutputSampleRateHz
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track.play()
        audioTrack = track
    }

    private fun stopAudioOutputLocked() {
        _isModelSpeaking.value = false
        val track = audioTrack
        audioTrack = null
        track?.let {
            try {
                it.pause()
                it.flush()
                it.stop()
            } catch (_: Exception) {
            }
            try {
                it.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun stopAllAudioAndResetContextLocked() {
        stopAudioInputLocked()
        stopAudioOutputLocked()
        releaseAudioContextLocked()
    }

    private fun playAudioPcmChunk(bytes: ByteArray) {
        if (!desiredActive || _isMuted.value || bytes.isEmpty()) return
        val track = synchronized(audioLock) {
            if (!desiredActive || _isMuted.value) return@synchronized null
            if (audioTrack == null) {
                prepareAudioOutputLocked()
            }
            audioTrack
        } ?: return
        try {
            track.write(bytes, 0, bytes.size, AudioTrack.WRITE_BLOCKING)
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack write error", e)
        }
    }

    private fun clearPlaybackBuffer() {
        val track = synchronized(audioLock) { audioTrack } ?: return
        try {
            track.pause()
            track.flush()
            track.play()
        } catch (_: Exception) {
        }
    }

    private suspend fun streamMicrophoneAudio(session: LiveSession, myGen: Long) = withContext(Dispatchers.IO) {
        val chunkBytes = ByteArray(2048) // ~64ms of 16kHz 16-bit mono PCM
        var consecutiveBargeFrames = 0
        var lastLocalBargeInMs = 0L
        try {
            while (isActive && desiredActive && !_isMuted.value && myGen == sessionGeneration && !session.isClosed()) {
                val stream = synchronized(audioLock) { activeMicStream }
                if (stream == null || stream.isClosed || stream.record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    break
                }
                val readCount = try {
                    stream.record.read(chunkBytes, 0, chunkBytes.size)
                } catch (e: Exception) {
                    Log.w(TAG, "AudioRecord.read threw exception", e)
                    -1
                }
                if (readCount > 0 && !stream.isClosed && desiredActive && !_isMuted.value && myGen == sessionGeneration) {
                    pcmTapListener?.invoke(chunkBytes, readCount)
                    val nowMs = System.currentTimeMillis()
                    val rms = VadWakeDetector.computeNormalizedRms(chunkBytes, readCount)
                    val vad = VadWakeDetector.evaluateVadFrame(
                        rmsLevel = rms,
                        nowMs = nowMs,
                        previousSpeechTimestampMs = lastVadSpeechMs,
                        threshold = wakeSensitivityThreshold
                    )
                    lastVadSpeechMs = vad.lastSpeechTimestampMs
                    _vadSpeechActive.value = vad.isSpeechActive
                    _micLevel.value = if (vad.isSpeechActive || !_wakeStandbyActive.value) rms else rms * 0.25f

                    val assistantSpeakingNow = _isModelSpeaking.value || isExternalSpeaking()
                    if (assistantSpeakingNow && _bargeInEnabled.value && !_wakeStandbyActive.value) {
                        val bargeThreshold = VadWakeDetector.computeBargeInThreshold(wakeSensitivityThreshold)
                        if (rms >= bargeThreshold) {
                            consecutiveBargeFrames += 1
                        } else {
                            consecutiveBargeFrames = 0
                        }
                        if (VadWakeDetector.shouldTriggerBargeIn(
                                rmsLevel = rms,
                                isAssistantSpeaking = true,
                                consecutiveFramesAbove = consecutiveBargeFrames,
                                baseThreshold = wakeSensitivityThreshold
                            ) && (nowMs - lastLocalBargeInMs) > 650L
                        ) {
                            lastLocalBargeInMs = nowMs
                            consecutiveBargeFrames = 0
                            interruptSpeechNow(countAsBargeIn = true)
                        }
                    } else {
                        consecutiveBargeFrames = 0
                    }

                    // Active live call: stream continuous real PCM audio directly so Gemini Live server-side VAD
                    // hears quiet, normal, and loud speech accurately without dropping frames.
                    // Wake Standby: keep AudioRecord continuously open, transmit only when voice energy is detected.
                    val payload: ByteArray? = if (!_wakeStandbyActive.value || vad.isSpeechActive) {
                        if (readCount == chunkBytes.size) chunkBytes.copyOf() else chunkBytes.copyOf(readCount)
                    } else {
                        null
                    }

                    if (payload != null) {
                        try {
                            sendAudioSerialized(
                                session,
                                InlineData(payload, "audio/pcm;rate=${networkConfig.audioInputSampleRateHz}")
                            )
                            _outgoingAudioChunks.value += 1L
                            markAudioStreamingVerified(myGen, "outgoing_pcm")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val quota = QuotaErrorParser.parse(e)
                            if (quota.isQuotaError) {
                                handleQuotaInterruption(quota)
                                break
                            }
                            if (tryEngageLegacyFallbackOnError(e, quota)) {
                                break
                            }
                            Log.w(TAG, "Audio send interrupted; letting supervisor handle", e)
                            _lastError.value = e.localizedMessage ?: "Audio stream interrupted."
                            break
                        }
                    }
                } else if (readCount == AudioRecord.ERROR_DEAD_OBJECT || readCount == AudioRecord.ERROR_INVALID_OPERATION) {
                    val errMsg = "Microphone stream lost (AudioRecord error code $readCount)."
                    Log.e(TAG, errMsg)
                    _lastError.value = errMsg
                    onLiveError(errMsg, "AUDIO_READ")
                    break
                } else if (stream.isClosed || !desiredActive || _isMuted.value) {
                    break
                } else {
                    delay(20L)
                }
            }
        } finally {
            _vadSpeechActive.value = false
            _isStreamingAudio.value = false
            _micLevel.value = 0f
        }
    }

    private suspend fun streamVideoFrames(session: LiveSession, myGen: Long) = withContext(Dispatchers.IO) {
        var lastSignature: IntArray? = null
        var lastProactiveHintMs = 0L
        while (isActive && desiredActive && myGen == sessionGeneration && !session.isClosed()) {
            val frame = try {
                videoFrameProvider?.invoke()
            } catch (_: Exception) {
                null
            }
            if (frame != null) {
                try {
                    val jpeg = encodeBitmapToJpeg(frame)
                    sendVideoSerialized(session, InlineData(jpeg, "image/jpeg"))

                    if (_proactiveVisionEnabled.value && !_isModelSpeaking.value && !_vadSpeechActive.value) {
                        val now = System.currentTimeMillis()
                        val sig = computeFrameSignature(frame)
                        val changed = lastSignature?.let { signatureDifference(it, sig) > 22 } ?: true
                        lastSignature = sig
                        if (changed && now - lastProactiveHintMs > 8_500L) {
                            lastProactiveHintMs = now
                            val prompt = if (liveTranslateEnabled) {
                                "[Proactive Vision] Briefly describe or translate any new key object/text visible now into $liveTranslateTargetLanguage in 1 short sentence."
                            } else {
                                "[Proactive Vision] Briefly note any new key object, hazard, or helpful detail visible in 1 short sentence."
                            }
                            sendTextSerialized(session, prompt)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Video frame stream error", e)
                }
            } else {
                lastSignature = null
            }
            delay(networkConfig.videoFrameIntervalMs)
        }
    }

    private fun computeFrameSignature(bitmap: Bitmap): IntArray {
        val sample = Bitmap.createScaledBitmap(bitmap, 8, 8, false)
        val arr = IntArray(64)
        var idx = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val px = sample.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                arr[idx++] = (r * 30 + g * 59 + b * 11) / 100
            }
        }
        if (sample !== bitmap) {
            sample.recycle()
        }
        return arr
    }

    private fun signatureDifference(a: IntArray, b: IntArray): Int {
        var total = 0
        val count = minOf(a.size, b.size).coerceAtLeast(1)
        for (i in 0 until count) {
            total += kotlin.math.abs(a[i] - b[i])
        }
        return total / count
    }

    private fun computeNormalizedRms(pcm16Le: ByteArray, length: Int): Float =
        VadWakeDetector.computeNormalizedRms(pcm16Le, length)

    private fun encodeBitmapToJpeg(bitmap: Bitmap, maxDim: Int = 768): ByteArray {
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
        return out.toByteArray()
    }

    private suspend fun sendAudioSerialized(session: LiveSession, data: InlineData) {
        sessionSendMutex.withLock {
            session.sendAudioRealtime(data)
            lastOutgoingSendAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun sendVideoSerialized(session: LiveSession, data: InlineData) {
        sessionSendMutex.withLock {
            session.sendVideoRealtime(data)
            lastOutgoingSendAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun sendTextSerialized(session: LiveSession, text: String) {
        sessionSendMutex.withLock {
            session.send(text, turnComplete = true)
            lastOutgoingSendAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun sendFunctionResponseSerialized(
        session: LiveSession,
        responses: List<FunctionResponsePart>
    ) {
        sessionSendMutex.withLock {
            session.sendFunctionResponse(responses)
            lastOutgoingSendAtMs = System.currentTimeMillis()
        }
    }

    private fun markAudioStreamingVerified(myGen: Long, source: String) {
        if (sessionVerifiedForCurrentGen || !desiredActive || myGen != sessionGeneration) return
        sessionVerifiedForCurrentGen = true
        _isAudioStreamingVerified.value = true
        _reconnectAttempts.value = 0
        if (!_isMuted.value) {
            _connectionState.value = LiveStreamState.CONNECTED_STREAMING
        }
        val model = _activeModelName.value
        rememberedWorkingLiveModel = model
        _liveDiagnostics.value = _liveDiagnostics.value.copy(
            activeModel = model,
            lastWorkingModel = model,
            lastCloseCode = null,
            lastCloseReason = "",
            lastProbeSummary = "Streaming verified ($source) on $model"
        )
        onWorkingModelVerified(model)
        Log.i(TAG, "Live audio streaming VERIFIED via $source on model=$model")
        networkMonitor.recordSessionEvent("STREAMING", "Audio streaming verified ($source) on $model")
    }

    private suspend fun teardownSessionAndAudioSuspend() {
        val recJob = receiveJob
        val sendJob = audioSendJob
        val vidJob = videoSendJob
        val hbJob = heartbeatJob
        receiveJob = null
        audioSendJob = null
        videoSendJob = null
        heartbeatJob = null

        _isAudioStreamingVerified.value = false
        sessionVerifiedForCurrentGen = false

        // Stop mic & audio context FIRST so blocking AudioRecord.read() unblocks immediately
        synchronized(audioLock) {
            stopAllAudioAndResetContextLocked()
        }

        recJob?.cancel()
        sendJob?.cancel()
        vidJob?.cancel()
        hbJob?.cancel()

        val session = activeSession
        activeSession = null
        if (session != null) {
            withTimeoutOrNull(1_500L) {
                try {
                    session.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun teardownSessionAndAudio() {
        val recJob = receiveJob
        val sendJob = audioSendJob
        val vidJob = videoSendJob
        val hbJob = heartbeatJob
        receiveJob = null
        audioSendJob = null
        videoSendJob = null
        heartbeatJob = null

        _isAudioStreamingVerified.value = false
        sessionVerifiedForCurrentGen = false

        // Stop mic & audio context FIRST so blocking AudioRecord.read() unblocks immediately
        synchronized(audioLock) {
            stopAllAudioAndResetContextLocked()
        }

        recJob?.cancel()
        sendJob?.cancel()
        vidJob?.cancel()
        hbJob?.cancel()

        val session = activeSession
        activeSession = null
        if (session != null) {
            scope.launch {
                withTimeoutOrNull(1_500L) {
                    try {
                        session.close()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun release() {
        stopContinuousStream()
        networkWatcherJob?.cancel()
        networkWatcherJob = null
        scope.cancel()
        networkMonitor.release()
    }

    private suspend fun runKeepAliveHeartbeat(session: LiveSession, myGen: Long) {
        val silentFrame = ByteArray(640) // 20ms silent 16kHz 16-bit mono PCM keep-alive frame
        while (currentCoroutineContext().isActive && desiredActive && myGen == sessionGeneration) {
            delay(HEARTBEAT_INTERVAL_MS)
            if (!desiredActive || myGen != sessionGeneration) break
            if (!networkMonitor.checkCurrentConnectivity()) {
                _connectionState.value = LiveStreamState.WAITING_FOR_NETWORK
                networkMonitor.recordSessionEvent("HEARTBEAT_OFFLINE", "Network unavailable during keep-alive heartbeat")
                break
            }
            if (System.currentTimeMillis() < quotaBlockedUntilMs) break
            if (myGen != sessionGeneration || activeSession !== session) break

            // Skip sending silent frame while active mic audio is already keeping the WebSocket warm
            val idleMs = System.currentTimeMillis() - lastOutgoingSendAtMs
            if (lastOutgoingSendAtMs > 0L && idleMs < HEARTBEAT_INTERVAL_MS) {
                continue
            }

            try {
                sendAudioSerialized(
                    session,
                    InlineData(silentFrame, "audio/pcm;rate=${networkConfig.audioInputSampleRateHz}")
                )
                _heartbeatCount.value += 1
                _lastHeartbeatAtMs.value = System.currentTimeMillis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (myGen == sessionGeneration && activeSession === session) {
                    Log.w(TAG, "Keep-alive heartbeat failed, triggering auto-reconnect", e)
                    autoReconnect("Heartbeat missed: ${e.localizedMessage ?: "connection lost"}")
                }
                break
            }
        }
    }

    companion object {
        const val HEARTBEAT_INTERVAL_MS = 15_000L
        const val MAX_TRANSIENT_RECONNECT_ATTEMPTS = 4
        const val QUICK_DISCONNECT_THRESHOLD_MS = 5_000L
        const val MAX_QUICK_DISCONNECTS = 2

        @Volatile
        private var activeInstanceRef: java.lang.ref.WeakReference<RaniLiveStreamManager>? = null

        fun forceStopActiveMicAndAudio() {
            activeInstanceRef?.get()?.stopContinuousStream()
        }
    }
}
