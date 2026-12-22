package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import com.example.phone.PhoneActionExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Engine 8: Mobile Automation Engine
 * - Captures real device runtime state (battery, charging, volume %, flashlight, network, unread WhatsApp)
 * - Executes single phone controls and chained multi-step mobile routines (Morning, Night, Driving, Custom)
 */
class MobileAutomationEngine(
    context: Context,
    private val orchestrator: RaniOrchestratorEngine,
    private val onFlashlightChange: (Boolean) -> Unit,
    private val onToggleDriveMode: (Boolean) -> Unit,
    private val onRunLiveWeatherNews: () -> Unit,
    private val onReadWhatsApp: () -> Unit,
    private val onBanner: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(MobileAutomationState())
    val state: StateFlow<MobileAutomationState> = _state.asStateFlow()

    fun refreshDeviceSnapshot(
        flashlightOn: Boolean,
        networkLabel: String,
        unreadWhatsAppCount: Int
    ) {
        val batteryIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val volMax = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val volCur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8
        val volPct = ((volCur * 100f) / volMax).toInt().coerceIn(0, 100)

        _state.value = _state.value.copy(
            deviceSnapshot = DeviceRuntimeSnapshot(
                batteryPercent = batteryPct,
                isCharging = charging,
                mediaVolumePercent = volPct,
                flashlightOn = flashlightOn,
                networkLabel = networkLabel,
                unreadWhatsAppCount = unreadWhatsAppCount,
                capturedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun runRoutine(
        routineId: String,
        flashlightCurrentlyOn: Boolean,
        networkLabel: String,
        unreadWhatsAppCount: Int
    ) {
        if (_state.value.isRunningRoutine) return
        val normalized = routineId.trim().lowercase()
        scope.launch {
            val label = when {
                "night" in normalized || "sleep" in normalized -> "Night Sleep Routine"
                "driv" in normalized -> "Driving Prep Routine"
                else -> "Good Morning Routine"
            }
            _state.value = _state.value.copy(isRunningRoutine = true, activeRoutineName = label)

            val summary = when {
                "night" in normalized || "sleep" in normalized -> {
                    val fRes = PhoneActionExecutor.setFlashlight(appContext, false)
                    if (fRes.success) onFlashlightChange(false)
                    val vRes = PhoneActionExecutor.adjustMediaVolume(appContext, raise = false)
                    delay(250L)
                    val aRes = PhoneActionExecutor.setAlarm(appContext, "07:00", "Rani Morning Alarm")
                    "Torch OFF (${fRes.success}) • Volume lowered (${vRes.success}) • 07:00 Alarm (${aRes.success})"
                }
                "driv" in normalized -> {
                    onToggleDriveMode(true)
                    val mRes = PhoneActionExecutor.navigateGoogleMaps(appContext, "nearby fuel station")
                    "Drive Mode ON • Maps navigation launched (${mRes.success})"
                }
                else -> {
                    onRunLiveWeatherNews()
                    onReadWhatsApp()
                    val rRes = PhoneActionExecutor.setReminder(appContext, "30", "Morning Hydration & Priorities")
                    "Weather/News check started • WhatsApp read • 30m Reminder (${rRes.success})"
                }
            }

            val log = PhoneMacroLog(
                id = UUID.randomUUID().toString(),
                routineName = label,
                stepsSummary = summary,
                succeeded = true,
                timestampMs = System.currentTimeMillis()
            )
            _state.value = _state.value.copy(
                isRunningRoutine = false,
                activeRoutineName = "",
                logs = (listOf(log) + _state.value.logs).take(20)
            )
            refreshDeviceSnapshot(
                flashlightOn = if ("night" in normalized) false else flashlightCurrentlyOn,
                networkLabel = networkLabel,
                unreadWhatsAppCount = unreadWhatsAppCount
            )
            orchestrator.recordDelegation(
                targetEngine = RaniEngineId.MOBILE_AUTOMATION,
                instruction = "Run $label",
                outcomeSummary = summary,
                succeeded = true
            )
            onBanner("✓ $label completed")
        }
    }

    fun executeQuickPhoneAction(
        actionName: String,
        targetArg: String = "",
        flashlightCurrentlyOn: Boolean,
        networkLabel: String,
        unreadWhatsAppCount: Int
    ) {
        val norm = actionName.trim().lowercase()
        val res = when (norm) {
            "flashlight" -> {
                val next = !flashlightCurrentlyOn
                val r = PhoneActionExecutor.setFlashlight(appContext, next)
                if (r.success) onFlashlightChange(next)
                r
            }
            "volume_up" -> PhoneActionExecutor.adjustMediaVolume(appContext, raise = true)
            "volume_down" -> PhoneActionExecutor.adjustMediaVolume(appContext, raise = false)
            "wifi", "bluetooth", "display" -> PhoneActionExecutor.openDevicePanel(appContext, norm)
            "call" -> PhoneActionExecutor.makePhoneCall(appContext, targetArg)
            "maps" -> PhoneActionExecutor.navigateGoogleMaps(appContext, targetArg.ifBlank { "near me" })
            "alarm" -> PhoneActionExecutor.setAlarm(appContext, targetArg.ifBlank { "07:00" }, "Rani AI Alarm")
            "reminder" -> PhoneActionExecutor.setReminder(appContext, targetArg.ifBlank { "15" }, "Rani AI Reminder")
            else -> PhoneActionExecutor.openDevicePanel(appContext, "settings")
        }
        val log = PhoneMacroLog(
            id = UUID.randomUUID().toString(),
            routineName = "Quick Action: ${actionName.uppercase()}",
            stepsSummary = res.statusHindi,
            succeeded = res.success,
            timestampMs = System.currentTimeMillis()
        )
        _state.value = _state.value.copy(logs = (listOf(log) + _state.value.logs).take(20))
        refreshDeviceSnapshot(
            flashlightOn = if (norm == "flashlight" && res.success) !flashlightCurrentlyOn else flashlightCurrentlyOn,
            networkLabel = networkLabel,
            unreadWhatsAppCount = unreadWhatsAppCount
        )
        onBanner(res.statusHindi)
    }

    fun release() {
        scope.cancel()
    }
}
