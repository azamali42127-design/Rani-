package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rani_prefs")

enum class RaniLanguage(
    val bcp47Tag: String,
    val localeLanguage: String,
    val localeCountry: String,
    val shortLabel: String,
    val nativeName: String
) {
    HINDI("hi-IN", "hi", "IN", "हिं", "हिन्दी"),
    ENGLISH("en-US", "en", "US", "EN", "English"),
    URDU("ur-PK", "ur", "PK", "اردو", "اردو");

    fun next(): RaniLanguage = when (this) {
        HINDI -> ENGLISH
        ENGLISH -> URDU
        URDU -> HINDI
    }

    companion object {
        fun fromStored(value: String?): RaniLanguage {
            return entries.firstOrNull { it.name == value || it.bcp47Tag == value } ?: ENGLISH
        }
    }
}

data class RaniSettings(
    val niche: String = "AI, Tech & Earning Tips",
    val avatarName: String = "Rani AI Creator Avatar",
    val driveModeEnabled: Boolean = false,
    val autoListenInDriveMode: Boolean = true,
    val permissionsPromptShown: Boolean = false,
    val lastCompetitorCheckDay: String = "",
    val language: RaniLanguage = RaniLanguage.ENGLISH,
    val autoLanguageSwitch: Boolean = true,
    val alwaysListeningEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = true,
    val liveTranslateEnabled: Boolean = false,
    val liveTranslateSource: String = "Urdu",
    val liveTranslateTarget: String = "English",
    val vehicleKmPerLiter: Double = 14.0,
    val fuelPricePerLiter: Double = 265.0,
    val proactiveQuietStartHour: Int = 22,
    val proactiveQuietEndHour: Int = 7,
    val proactiveMaxPerHour: Int = 3,
    val isOnboardingComplete: Boolean = false,
    val skipExtraScreens: Boolean = false,
    val configuredPrimaryLiveModel: String = "",
    val configuredBackupLiveModel: String = "",
    val lastWorkingLiveModel: String = "",
    val discoveredLiveModelsCsv: String = "",
    val lastLiveDiscoveryStatus: String = "Auto-discovery pending",
    val lastLiveCloseCode: Int = 0,
    val lastLiveCloseReason: String = ""
)

class RaniPreferences(private val context: Context) {
    private object Keys {
        val NICHE = stringPreferencesKey("niche")
        val AVATAR_NAME = stringPreferencesKey("avatar_name")
        val DRIVE_MODE = booleanPreferencesKey("drive_mode")
        val AUTO_LISTEN = booleanPreferencesKey("auto_listen")
        val PERMISSIONS_SHOWN = booleanPreferencesKey("permissions_shown")
        val LAST_COMPETITOR_DAY = stringPreferencesKey("last_competitor_day")
        val LANGUAGE = stringPreferencesKey("assistant_language")
        val AUTO_LANGUAGE_SWITCH = booleanPreferencesKey("auto_language_switch")
        val ALWAYS_LISTENING = booleanPreferencesKey("always_listening_enabled")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val LIVE_TRANSLATE_ENABLED = booleanPreferencesKey("live_translate_enabled")
        val LIVE_TRANSLATE_SOURCE = stringPreferencesKey("live_translate_source")
        val LIVE_TRANSLATE_TARGET = stringPreferencesKey("live_translate_target")
        val VEHICLE_KM_PER_LITER = doublePreferencesKey("vehicle_km_per_liter")
        val FUEL_PRICE_PER_LITER = doublePreferencesKey("fuel_price_per_liter")
        val PROACTIVE_QUIET_START = intPreferencesKey("proactive_quiet_start_hour")
        val PROACTIVE_QUIET_END = intPreferencesKey("proactive_quiet_end_hour")
        val PROACTIVE_MAX_PER_HOUR = intPreferencesKey("proactive_max_per_hour")
        val IS_ONBOARDING_COMPLETE = booleanPreferencesKey("is_onboarding_complete")
        val SKIP_EXTRA_SCREENS = booleanPreferencesKey("skip_extra_screens")
        val LIVE_PRIMARY_MODEL = stringPreferencesKey("live_primary_model_override")
        val LIVE_BACKUP_MODEL = stringPreferencesKey("live_backup_model_override")
        val LIVE_LAST_WORKING_MODEL = stringPreferencesKey("live_last_working_model")
        val LIVE_DISCOVERED_MODELS_CSV = stringPreferencesKey("live_discovered_models_csv")
        val LIVE_DISCOVERY_STATUS = stringPreferencesKey("live_discovery_status")
        val LIVE_LAST_CLOSE_CODE = intPreferencesKey("live_last_close_code")
        val LIVE_LAST_CLOSE_REASON = stringPreferencesKey("live_last_close_reason")
    }

    val settingsFlow: Flow<RaniSettings> = context.dataStore.data.map { prefs ->
        RaniSettings(
            niche = prefs[Keys.NICHE] ?: "AI, Tech & Earning Tips",
            avatarName = prefs[Keys.AVATAR_NAME] ?: "Rani AI Creator Avatar",
            driveModeEnabled = prefs[Keys.DRIVE_MODE] ?: false,
            autoListenInDriveMode = prefs[Keys.AUTO_LISTEN] ?: true,
            permissionsPromptShown = prefs[Keys.PERMISSIONS_SHOWN] ?: false,
            lastCompetitorCheckDay = prefs[Keys.LAST_COMPETITOR_DAY] ?: "",
            language = RaniLanguage.fromStored(prefs[Keys.LANGUAGE]),
            autoLanguageSwitch = prefs[Keys.AUTO_LANGUAGE_SWITCH] ?: true,
            alwaysListeningEnabled = prefs[Keys.ALWAYS_LISTENING] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            liveTranslateEnabled = prefs[Keys.LIVE_TRANSLATE_ENABLED] ?: false,
            liveTranslateSource = prefs[Keys.LIVE_TRANSLATE_SOURCE] ?: "Urdu",
            liveTranslateTarget = prefs[Keys.LIVE_TRANSLATE_TARGET] ?: "English",
            vehicleKmPerLiter = prefs[Keys.VEHICLE_KM_PER_LITER] ?: 14.0,
            fuelPricePerLiter = prefs[Keys.FUEL_PRICE_PER_LITER] ?: 265.0,
            proactiveQuietStartHour = (prefs[Keys.PROACTIVE_QUIET_START] ?: 22).coerceIn(0, 23),
            proactiveQuietEndHour = (prefs[Keys.PROACTIVE_QUIET_END] ?: 7).coerceIn(0, 23),
            proactiveMaxPerHour = (prefs[Keys.PROACTIVE_MAX_PER_HOUR] ?: 3).coerceIn(1, 20),
            isOnboardingComplete = prefs[Keys.IS_ONBOARDING_COMPLETE] ?: false,
            skipExtraScreens = prefs[Keys.SKIP_EXTRA_SCREENS] ?: false,
            configuredPrimaryLiveModel = prefs[Keys.LIVE_PRIMARY_MODEL] ?: "",
            configuredBackupLiveModel = prefs[Keys.LIVE_BACKUP_MODEL] ?: "",
            lastWorkingLiveModel = prefs[Keys.LIVE_LAST_WORKING_MODEL] ?: "",
            discoveredLiveModelsCsv = prefs[Keys.LIVE_DISCOVERED_MODELS_CSV] ?: "",
            lastLiveDiscoveryStatus = prefs[Keys.LIVE_DISCOVERY_STATUS] ?: "Auto-discovery pending",
            lastLiveCloseCode = prefs[Keys.LIVE_LAST_CLOSE_CODE] ?: 0,
            lastLiveCloseReason = prefs[Keys.LIVE_LAST_CLOSE_REASON] ?: ""
        )
    }

    suspend fun setNiche(niche: String) {
        context.dataStore.edit { it[Keys.NICHE] = niche }
    }

    suspend fun setDriveMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DRIVE_MODE] = enabled }
    }

    suspend fun setAutoListenInDriveMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_LISTEN] = enabled }
    }

    suspend fun markPermissionsPromptShown() {
        context.dataStore.edit { it[Keys.PERMISSIONS_SHOWN] = true }
    }

    suspend fun setLastCompetitorCheckDay(dayKey: String) {
        context.dataStore.edit { it[Keys.LAST_COMPETITOR_DAY] = dayKey }
    }

    suspend fun setLanguage(language: RaniLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setAutoLanguageSwitch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_LANGUAGE_SWITCH] = enabled }
    }

    suspend fun setAlwaysListening(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALWAYS_LISTENING] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setLiveTranslate(
        enabled: Boolean,
        targetLanguage: String? = null,
        sourceLanguage: String? = null
    ) {
        context.dataStore.edit {
            it[Keys.LIVE_TRANSLATE_ENABLED] = enabled
            if (!sourceLanguage.isNullOrBlank()) {
                it[Keys.LIVE_TRANSLATE_SOURCE] = sourceLanguage
            }
            if (!targetLanguage.isNullOrBlank()) {
                it[Keys.LIVE_TRANSLATE_TARGET] = targetLanguage
            }
        }
    }

    suspend fun setDrivingFuelConfig(kmPerLiter: Double, fuelPricePerLiter: Double) {
        context.dataStore.edit {
            it[Keys.VEHICLE_KM_PER_LITER] = kmPerLiter.coerceIn(1.0, 100.0)
            it[Keys.FUEL_PRICE_PER_LITER] = fuelPricePerLiter.coerceAtLeast(1.0)
        }
    }

    suspend fun setProactiveQuietHours(startHour: Int, endHour: Int) {
        context.dataStore.edit {
            it[Keys.PROACTIVE_QUIET_START] = startHour.coerceIn(0, 23)
            it[Keys.PROACTIVE_QUIET_END] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setProactiveMaxPerHour(maxPerHour: Int) {
        context.dataStore.edit {
            it[Keys.PROACTIVE_MAX_PER_HOUR] = maxPerHour.coerceIn(1, 20)
        }
    }

    suspend fun setOnboardingBypassFlags(
        onboardingComplete: Boolean = true,
        skipExtraScreens: Boolean = true
    ) {
        context.dataStore.edit {
            it[Keys.IS_ONBOARDING_COMPLETE] = onboardingComplete
            it[Keys.SKIP_EXTRA_SCREENS] = skipExtraScreens
            if (onboardingComplete) {
                it[Keys.PERMISSIONS_SHOWN] = true
            }
        }
    }

    suspend fun setConfiguredLiveModels(primaryModel: String, backupModel: String) {
        context.dataStore.edit {
            it[Keys.LIVE_PRIMARY_MODEL] = primaryModel.trim()
            it[Keys.LIVE_BACKUP_MODEL] = backupModel.trim()
        }
    }

    suspend fun recordWorkingLiveModel(modelName: String) {
        val clean = modelName.trim()
        if (clean.isBlank()) return
        context.dataStore.edit {
            it[Keys.LIVE_LAST_WORKING_MODEL] = clean
        }
    }

    suspend fun saveLiveDiscovery(modelsCsv: String, status: String) {
        context.dataStore.edit {
            if (modelsCsv.isNotBlank()) {
                it[Keys.LIVE_DISCOVERED_MODELS_CSV] = modelsCsv
            }
            it[Keys.LIVE_DISCOVERY_STATUS] = status.take(300)
        }
    }

    suspend fun recordLiveCloseDiagnostic(code: Int?, reason: String) {
        context.dataStore.edit {
            it[Keys.LIVE_LAST_CLOSE_CODE] = code ?: 0
            it[Keys.LIVE_LAST_CLOSE_REASON] = reason.take(400)
        }
    }
}
