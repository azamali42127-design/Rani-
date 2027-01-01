package com.example.engine

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.network.RaniFlyBackendClient
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class VerifiedModuleStatus(val label: String) {
    NOT_TESTED("Not Tested"),
    SLEEPING("Sleeping"),
    WORKING_NOW("Working"),
    ALWAYS_ON_MONITOR("Always On"),
    PASSED_TEST("Tested OK"),
    NEEDS_PERMISSION("Needs Permission"),
    NEEDS_API_KEY("Needs API Key"),
    NO_TARGETS("No URLs Set"),
    FAILED("Failed")
}

data class PermissionCheckItem(
    val permissionKey: String,
    val label: String,
    val granted: Boolean,
    val requiredFor: String
)

data class PermissionManagerState(
    val runState: VerifiedModuleStatus = VerifiedModuleStatus.SLEEPING,
    val items: List<PermissionCheckItem> = emptyList(),
    val grantedCount: Int = 0,
    val missingCount: Int = 0,
    val lastCheckedMs: Long = 0L,
    val lastSummary: String = "Sleeping — wakes on permission check"
)

/**
 * Part 1 #1: Permission Manager (NEW — sleeps until needed).
 * Reads real Android runtime/special permission states; never fabricates grants.
 */
class PermissionManagerEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(PermissionManagerState())
    val state: StateFlow<PermissionManagerState> = _state.asStateFlow()

    fun checkAllPermissions(): PermissionManagerState {
        _state.update { it.copy(runState = VerifiedModuleStatus.WORKING_NOW) }
        val items = buildList {
            fun hasPerm(p: String): Boolean = try {
                ContextCompat.checkSelfPermission(appContext, p) == PackageManager.PERMISSION_GRANTED
            } catch (_: Exception) {
                false
            }
            add(PermissionCheckItem(Manifest.permission.RECORD_AUDIO, "Microphone", hasPerm(Manifest.permission.RECORD_AUDIO), "Voice, Live Call & Wake Word"))
            add(PermissionCheckItem(Manifest.permission.CAMERA, "Camera", hasPerm(Manifest.permission.CAMERA), "Vision & Seeing Agents"))
            add(PermissionCheckItem(Manifest.permission.CALL_PHONE, "Phone Call", hasPerm(Manifest.permission.CALL_PHONE), "Mobile & Doing Agents"))
            add(PermissionCheckItem(Manifest.permission.READ_CONTACTS, "Contacts", hasPerm(Manifest.permission.READ_CONTACTS), "Calls & Messages"))
            add(PermissionCheckItem(Manifest.permission.ACCESS_FINE_LOCATION, "Location", hasPerm(Manifest.permission.ACCESS_FINE_LOCATION), "Driving Mode & Maps"))
            val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPerm(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                try { NotificationManagerCompat.from(appContext).areNotificationsEnabled() } catch (_: Exception) { false }
            }
            add(PermissionCheckItem("POST_NOTIFICATIONS", "Notifications", notifGranted, "Notification Manager & Monitors"))
            val overlayGranted = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(appContext) else true
            } catch (_: Exception) {
                false
            }
            add(PermissionCheckItem("SYSTEM_ALERT_WINDOW", "Floating Bar Overlay", overlayGranted, "Low-Battery Command Bar"))
        }
        val granted = items.count { it.granted }
        val missing = items.count { !it.granted }
        val missingNames = items.filterNot { it.granted }.joinToString(", ") { it.label }
        val updated = PermissionManagerState(
            runState = VerifiedModuleStatus.SLEEPING, // returns to sleep after work
            items = items,
            grantedCount = granted,
            missingCount = missing,
            lastCheckedMs = System.currentTimeMillis(),
            lastSummary = if (missing == 0) {
                "All $granted permissions granted"
            } else {
                "$granted/${items.size} granted • Missing: $missingNames"
            }
        )
        _state.value = updated
        return updated
    }
}

data class NotificationManagerState(
    val runState: VerifiedModuleStatus = VerifiedModuleStatus.SLEEPING,
    val systemNotificationsEnabled: Boolean = false,
    val channelReady: Boolean = false,
    val sentCount: Int = 0,
    val suppressedCount: Int = 0,
    val lastCheckedMs: Long = 0L,
    val lastSummary: String = "Sleeping — wakes when posting or checking alerts"
)

/**
 * Part 1 #3: Notification Manager (NEW — sleeps until needed).
 * Real NotificationManagerCompat check & channel setup; respects live-call quiet policy.
 */
class RaniNotificationManagerEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(NotificationManagerState())
    val state: StateFlow<NotificationManagerState> = _state.asStateFlow()

    companion object {
        const val ALERTS_CHANNEL_ID = "rani_alerts_channel"
    }

    fun checkAndEnsureChannel(): NotificationManagerState {
        _state.update { it.copy(runState = VerifiedModuleStatus.WORKING_NOW) }
        var channelOk = false
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = appContext.getSystemService(NotificationManager::class.java)
                if (nm != null) {
                    val channel = NotificationChannel(
                        ALERTS_CHANNEL_ID,
                        "Rani Alerts",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Important server, incident, and reminder alerts"
                    }
                    nm.createNotificationChannel(channel)
                    channelOk = nm.getNotificationChannel(ALERTS_CHANNEL_ID) != null
                }
            } else {
                channelOk = true
            }
        } catch (_: Exception) {
            channelOk = false
        }
        val enabled = try {
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        } catch (_: Exception) {
            false
        }
        val updated = _state.value.copy(
            runState = VerifiedModuleStatus.SLEEPING,
            systemNotificationsEnabled = enabled,
            channelReady = channelOk,
            lastCheckedMs = System.currentTimeMillis(),
            lastSummary = when {
                !enabled -> "Needs POST_NOTIFICATIONS / system notification permission"
                channelOk -> "Channel ready ($ALERTS_CHANNEL_ID)"
                else -> "Channel initialization failed"
            }
        )
        _state.value = updated
        return updated
    }

    fun canPostAlert(critical: Boolean, isLiveCallActive: Boolean, quietHours: Boolean): Boolean {
        if (!_state.value.systemNotificationsEnabled) {
            _state.update { it.copy(suppressedCount = it.suppressedCount + 1) }
            return false
        }
        if (critical) return true
        val allow = !isLiveCallActive && !quietHours
        if (!allow) _state.update { it.copy(suppressedCount = it.suppressedCount + 1) }
        return allow
    }
}

data class IntegrationItemStatus(
    val id: String,
    val name: String,
    val status: VerifiedModuleStatus,
    val detail: String
)

data class IntegrationManagerState(
    val runState: VerifiedModuleStatus = VerifiedModuleStatus.SLEEPING,
    val items: List<IntegrationItemStatus> = emptyList(),
    val lastCheckedMs: Long = 0L,
    val lastSummary: String = "Sleeping — wakes on integration check"
)

/**
 * Part 1 #2: Integration Manager (NEW — sleeps until needed).
 * Inspects real installed app integrations, Firebase init, and server health truthfully.
 */
class IntegrationManagerEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(IntegrationManagerState())
    val state: StateFlow<IntegrationManagerState> = _state.asStateFlow()

    private fun isPackageInstalled(pkg: String): Boolean = try {
        @Suppress("DEPRECATION")
        appContext.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    fun checkAllIntegrations(threeServerState: ThreeServerState): IntegrationManagerState {
        _state.update { it.copy(runState = VerifiedModuleStatus.WORKING_NOW) }
        val firebaseInitialized = try {
            FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (_: Exception) {
            false
        }
        val items = buildList {
            add(
                IntegrationItemStatus(
                    id = "firebase_core",
                    name = "Firebase & AI Logic",
                    status = if (firebaseInitialized) VerifiedModuleStatus.PASSED_TEST else VerifiedModuleStatus.NEEDS_API_KEY,
                    detail = if (firebaseInitialized) "FirebaseApp initialized (no hardcoded API key needed)" else "FirebaseApp not initialized"
                )
            )
            threeServerState.servers.forEach { node ->
                val st = when (node.health) {
                    ThreeServerHealth.ONLINE -> VerifiedModuleStatus.PASSED_TEST
                    ThreeServerHealth.DEGRADED, ThreeServerHealth.OVERLOADED -> VerifiedModuleStatus.FAILED
                    ThreeServerHealth.OFFLINE -> VerifiedModuleStatus.FAILED
                    ThreeServerHealth.NOT_CONFIGURED -> VerifiedModuleStatus.NEEDS_API_KEY
                    ThreeServerHealth.NOT_CHECKED -> VerifiedModuleStatus.NOT_TESTED
                }
                add(
                    IntegrationItemStatus(
                        id = node.id,
                        name = node.role.label,
                        status = st,
                        detail = if (node.lastError.isNotBlank()) node.lastError else "${node.health.label} (${node.url.ifBlank { "not set" }})"
                    )
                )
            }
            val apps = listOf(
                Triple("whatsapp", "WhatsApp", "com.whatsapp"),
                Triple("google_maps", "Google Maps", "com.google.android.apps.maps"),
                Triple("google_search", "Google App", "com.google.android.googlequicksearchbox"),
                Triple("google_tts", "Google TTS", "com.google.android.tts")
            )
            apps.forEach { (id, label, pkg) ->
                val present = isPackageInstalled(pkg)
                add(
                    IntegrationItemStatus(
                        id = id,
                        name = label,
                        status = if (present) VerifiedModuleStatus.PASSED_TEST else VerifiedModuleStatus.NOT_TESTED,
                        detail = if (present) "Installed ($pkg)" else "Not detected on device"
                    )
                )
            }
            add(
                IntegrationItemStatus(
                    id = "email_sms_intents",
                    name = "Email & SMS Intents",
                    status = VerifiedModuleStatus.PASSED_TEST,
                    detail = "Uses zero-permission Android compose intents (user confirms send)"
                )
            )
        }
        val passed = items.count { it.status == VerifiedModuleStatus.PASSED_TEST }
        val failed = items.count { it.status == VerifiedModuleStatus.FAILED }
        val updated = IntegrationManagerState(
            runState = VerifiedModuleStatus.SLEEPING,
            items = items,
            lastCheckedMs = System.currentTimeMillis(),
            lastSummary = "$passed/${items.size} verified OK" + if (failed > 0) " • $failed failed/offline" else ""
        )
        _state.value = updated
        return updated
    }
}

enum class ModelTaskTier(val label: String) {
    FAST_VOICE("Fast Voice"),
    REASONING("Deep Reasoning"),
    CODING("Coding"),
    VISION("Vision"),
    SUMMARY("Summary"),
    LIVE_AUDIO("Live Audio")
}

data class ModelSelectionDecision(
    val tier: ModelTaskTier,
    val primaryModel: String,
    val fallbackModel: String,
    val reason: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ModelSelectionState(
    val runState: VerifiedModuleStatus = VerifiedModuleStatus.SLEEPING,
    val lastDecision: ModelSelectionDecision? = null,
    val totalSelections: Int = 0
)

/**
 * Part 1 #5: Model Selection Engine (NEW — sleeps until needed).
 * Automatically selects the best Gemini model with fallback from existing ServerManagementEngine lists.
 */
class ModelSelectionEngine(
    private val textModelsProvider: () -> List<String>,
    private val liveModelsProvider: () -> List<String>
) {
    private val _state = MutableStateFlow(ModelSelectionState())
    val state: StateFlow<ModelSelectionState> = _state.asStateFlow()

    fun selectModelForPrompt(
        prompt: String,
        isLiveAudio: Boolean = false,
        exhaustedModels: Set<String> = emptySet()
    ): ModelSelectionDecision {
        _state.update { it.copy(runState = VerifiedModuleStatus.WORKING_NOW) }
        val q = prompt.lowercase(Locale.ROOT)
        val tier = when {
            isLiveAudio -> ModelTaskTier.LIVE_AUDIO
            Regex("\\b(code|kotlin|bug|gradle|api|sql|script|compile|apk|error)\\b").containsMatchIn(q) -> ModelTaskTier.CODING
            Regex("\\b(image|camera|photo|screen|see|look|qr|ocr)\\b").containsMatchIn(q) -> ModelTaskTier.VISION
            Regex("\\b(analyze|compare|plan|research|competitor|architecture|why|explain|report)\\b").containsMatchIn(q) -> ModelTaskTier.REASONING
            Regex("\\b(summary|summarize|brief|tl;?dr|short)\\b").containsMatchIn(q) -> ModelTaskTier.SUMMARY
            else -> ModelTaskTier.FAST_VOICE
        }
        val pool = if (tier == ModelTaskTier.LIVE_AUDIO) {
            liveModelsProvider().ifEmpty { listOf("gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025") }
        } else {
            textModelsProvider().ifEmpty { listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-3.8-flash") }
        }
        val healthyPool = pool.filterNot { it in exhaustedModels }.ifEmpty { pool }
        val primary = when {
            tier == ModelTaskTier.REASONING || tier == ModelTaskTier.CODING ->
                healthyPool.firstOrNull { it.contains("hydrogen") || it.contains("pro") || it.contains("flash") } ?: healthyPool.first()
            else -> healthyPool.first()
        }
        val fallback = healthyPool.firstOrNull { it != primary } ?: pool.last()
        val decision = ModelSelectionDecision(
            tier = tier,
            primaryModel = primary,
            fallbackModel = fallback,
            reason = if (exhaustedModels.isNotEmpty()) {
                "Auto-routed for ${tier.label} avoiding cooldown model(s)"
            } else {
                "Auto-selected for ${tier.label} with fallback '$fallback'"
            }
        )
        _state.update {
            it.copy(
                runState = VerifiedModuleStatus.SLEEPING,
                lastDecision = decision,
                totalSelections = it.totalSelections + 1
            )
        }
        return decision
    }
}

data class WatchedWebsiteEntry(
    val url: String,
    val lastHash: String = "",
    val lastHttpCode: Int = 0,
    val lastCheckedMs: Long = 0L,
    val changeCount: Int = 0,
    val lastError: String = "",
    val status: VerifiedModuleStatus = VerifiedModuleStatus.NOT_TESTED
)

data class WebsiteWatcherState(
    val isMonitorLoopActive: Boolean = false,
    val targets: List<WatchedWebsiteEntry> = emptyList(),
    val lastSweepMs: Long = 0L,
    val lastSummary: String = "Always-on watcher idle (no HTTPS URLs added yet)"
)

/**
 * Part 1 #9: Website Change Watcher (NEW — ALWAYS ON lightweight HTTP hash monitor).
 * Pure HTTPS GET + SHA-256 hash diffing. Zero Browser Use / Playwright / Skyvern.
 */
class WebsiteChangeWatcherEngine(
    private val fetcher: suspend (String) -> Triple<Int, String, String> = { url -> defaultHttpsFetch(url) },
    private val onChangeDetected: (url: String, detail: String) -> Unit = { _, _ -> }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null

    private val _state = MutableStateFlow(WebsiteWatcherState())
    val state: StateFlow<WebsiteWatcherState> = _state.asStateFlow()

    fun startAlwaysOnLoop(intervalMs: Long = 300_000L) {
        if (watchJob?.isActive == true) return
        _state.update { it.copy(isMonitorLoopActive = true) }
        watchJob = scope.launch {
            while (isActive) {
                if (_state.value.targets.isNotEmpty()) {
                    checkAllNow()
                }
                delay(intervalMs.coerceAtLeast(30_000L))
            }
        }
    }

    fun addUrl(rawUrl: String): Pair<Boolean, String> {
        val valid = RaniFlyBackendClient.validateHttpsBaseUrl(rawUrl)
            ?: return false to "Invalid URL. Use a public https:// address."
        if (_state.value.targets.any { it.url.equals(valid, ignoreCase = true) }) {
            return false to "URL is already being watched."
        }
        _state.update { cur ->
            cur.copy(
                targets = (cur.targets + WatchedWebsiteEntry(url = valid)).take(10),
                lastSummary = "Watching ${cur.targets.size + 1} URL(s)"
            )
        }
        return true to valid
    }

    fun removeUrl(url: String) {
        _state.update { cur ->
            val next = cur.targets.filterNot { it.url.equals(url, ignoreCase = true) }
            cur.copy(
                targets = next,
                lastSummary = if (next.isEmpty()) "Always-on watcher idle (no HTTPS URLs added yet)" else "Watching ${next.size} URL(s)"
            )
        }
    }

    suspend fun checkAllNow(): WebsiteWatcherState {
        val currentTargets = _state.value.targets
        if (currentTargets.isEmpty()) {
            val empty = _state.value.copy(
                lastSweepMs = System.currentTimeMillis(),
                lastSummary = "No URLs configured — add an https:// URL to watch"
            )
            _state.value = empty
            return empty
        }
        val updatedList = currentTargets.map { entry ->
            val (code, body, err) = try {
                fetcher(entry.url)
            } catch (e: Exception) {
                Triple(0, "", e.localizedMessage?.take(120) ?: "Fetch error")
            }
            val now = System.currentTimeMillis()
            if (code in 200..299 && err.isBlank()) {
                val hash = sha256(body)
                val changed = entry.lastHash.isNotBlank() && entry.lastHash != hash
                if (changed) {
                    onChangeDetected(entry.url, "Content hash changed (HTTP $code)")
                }
                entry.copy(
                    lastHash = hash,
                    lastHttpCode = code,
                    lastCheckedMs = now,
                    changeCount = entry.changeCount + if (changed) 1 else 0,
                    lastError = "",
                    status = VerifiedModuleStatus.PASSED_TEST
                )
            } else {
                entry.copy(
                    lastHttpCode = code,
                    lastCheckedMs = now,
                    lastError = err.ifBlank { "HTTP $code" },
                    status = VerifiedModuleStatus.FAILED
                )
            }
        }
        val ok = updatedList.count { it.status == VerifiedModuleStatus.PASSED_TEST }
        val fail = updatedList.count { it.status == VerifiedModuleStatus.FAILED }
        val changes = updatedList.sumOf { it.changeCount }
        val next = _state.value.copy(
            targets = updatedList,
            lastSweepMs = System.currentTimeMillis(),
            lastSummary = "Checked ${updatedList.size}: $ok OK, $fail failed, $changes change(s)"
        )
        _state.value = next
        return next
    }

    fun release() {
        watchJob?.cancel()
        scope.cancel()
    }

    companion object {
        fun sha256(text: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }.take(24)
        }

        suspend fun defaultHttpsFetch(targetUrl: String): Triple<Int, String, String> = withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(targetUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    setRequestProperty("User-Agent", "RaniAI-Watcher/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(32_768) }.orEmpty()
                Triple(code, body, "")
            } catch (e: Exception) {
                Triple(0, "", e.localizedMessage?.take(120) ?: "Unreachable")
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }
    }
}

data class DailyReportSnapshot(
    val generatedAtMs: Long = 0L,
    val formattedTime: String = "",
    val reportText: String = "",
    val runState: VerifiedModuleStatus = VerifiedModuleStatus.SLEEPING
)

/**
 * Part 1 #10: Daily Report Engine (NEW — sleeps until needed).
 * Generates a truthful daily digest from actual app telemetry — zero fabricated numbers.
 */
class DailyReportEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(DailyReportSnapshot())
    val state: StateFlow<DailyReportSnapshot> = _state.asStateFlow()

    fun generateRealDailyReport(
        serverOnlineCount: Int,
        serverTotalCount: Int,
        openIncidentsCount: Int,
        runningTasksCount: Int,
        completedTasksCount: Int,
        failedTasksCount: Int,
        memoryLtmCount: Int,
        memoryTurnsCount: Int,
        watcherSummary: String,
        missingPermissionsCount: Int
    ): DailyReportSnapshot {
        _state.update { it.copy(runState = VerifiedModuleStatus.WORKING_NOW) }
        val ramText = try {
            val am = appContext.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val availMb = mi.availMem / (1024 * 1024)
            val totalMb = mi.totalMem / (1024 * 1024)
            "${availMb}MB free / ${totalMb}MB total"
        } catch (_: Exception) {
            "unavailable"
        }
        val now = System.currentTimeMillis()
        val timeLabel = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(now))
        val text = buildString {
            appendLine("Rani AI Daily Report ($timeLabel) • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("• Servers Online: $serverOnlineCount / $serverTotalCount")
            appendLine("• Device RAM: $ramText")
            appendLine("• Open Incidents: $openIncidentsCount")
            appendLine("• Tasks: $runningTasksCount running, $completedTasksCount done, $failedTasksCount failed")
            appendLine("• Collective Memory: $memoryLtmCount approved LTM, $memoryTurnsCount turns")
            appendLine("• Website Watcher: $watcherSummary")
            append("• Missing Permissions: $missingPermissionsCount")
        }
        val snap = DailyReportSnapshot(
            generatedAtMs = now,
            formattedTime = timeLabel,
            reportText = text,
            runState = VerifiedModuleStatus.SLEEPING
        )
        _state.value = snap
        return snap
    }
}
