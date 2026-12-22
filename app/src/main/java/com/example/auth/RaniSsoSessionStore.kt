package com.example.auth

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "RaniSsoSessionStore"
private const val PREFS_NAME = "rani_sso_session"
private const val KEY_PAYLOAD = "encrypted_sso_payload_v1"
private const val KEY_ALIAS = "rani_sso_aes_gcm_key"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val GCM_IV_LENGTH = 12
private const val GCM_TAG_BITS = 128

object OtpCodeExtractor {
    private val SIX_DIGIT_REGEX = Regex("(?<!\\d)(\\d{6})(?!\\d)")

    fun extractSixDigitCode(message: String?): String? {
        if (message.isNullOrBlank()) return null
        return SIX_DIGIT_REGEX.find(message)?.groupValues?.getOrNull(1)
    }
}

data class SsoSessionState(
    val uid: String,
    val identifier: String,
    val displayName: String,
    val providerLabel: String,
    val jwtToken: String,
    val refreshToken: String,
    val verifiedAtMs: Long = System.currentTimeMillis(),
    val isOnboardingComplete: Boolean = true,
    val skipExtraScreens: Boolean = true,
    val syncedFromCompanion: Boolean = false
) {
    fun isValid(): Boolean {
        return uid.isNotBlank() && jwtToken.isNotBlank() && isOnboardingComplete
    }

    fun toJsonString(): String {
        return JSONObject().apply {
            put("uid", uid)
            put("identifier", identifier)
            put("displayName", displayName)
            put("providerLabel", providerLabel)
            put("jwtToken", jwtToken)
            put("refreshToken", refreshToken)
            put("verifiedAtMs", verifiedAtMs)
            put("isOnboardingComplete", isOnboardingComplete)
            put("skipExtraScreens", skipExtraScreens)
            put("syncedFromCompanion", syncedFromCompanion)
        }.toString()
    }

    companion object {
        fun fromJsonString(raw: String?): SsoSessionState? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val uid = obj.optString("uid", "")
                val jwt = obj.optString("jwtToken", "")
                if (uid.isBlank() || jwt.isBlank()) return@runCatching null
                SsoSessionState(
                    uid = uid,
                    identifier = obj.optString("identifier", ""),
                    displayName = obj.optString("displayName", "Rani AI User"),
                    providerLabel = obj.optString("providerLabel", "OTP"),
                    jwtToken = jwt,
                    refreshToken = obj.optString("refreshToken", ""),
                    verifiedAtMs = obj.optLong("verifiedAtMs", System.currentTimeMillis()),
                    isOnboardingComplete = obj.optBoolean("isOnboardingComplete", true),
                    skipExtraScreens = obj.optBoolean("skipExtraScreens", true),
                    syncedFromCompanion = obj.optBoolean("syncedFromCompanion", false)
                )
            }.getOrNull()
        }
    }
}

object RaniSsoSessionStore {
    val COMPANION_SSO_AUTHORITIES = listOf(
        "com.aistudio.raniai.audio.sso",
        "com.example.audio.sso",
        "com.aistudio.raniai.v7k2m9.sso"
    )

    fun saveVerifiedSession(context: Context, state: SsoSessionState) {
        val normalized = state.copy(
            isOnboardingComplete = true,
            skipExtraScreens = true
        )
        val rawJson = normalized.toJsonString()
        val encoded = encryptWithKeystore(rawJson)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PAYLOAD, encoded).apply()
    }

    fun loadLocalOnly(context: Context): SsoSessionState? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = prefs.getString(KEY_PAYLOAD, null) ?: return null
        val decrypted = decryptWithKeystore(encoded) ?: return null
        return SsoSessionState.fromJsonString(decrypted)?.takeIf { it.isValid() }
    }

    fun loadSession(context: Context): SsoSessionState? {
        loadLocalOnly(context)?.let { return it }
        return syncFromCompanionApps(context)
    }

    fun hasValidSsoSession(context: Context): Boolean {
        return loadSession(context)?.isValid() == true
    }

    fun clearSession(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_PAYLOAD).apply()
    }

    private fun isProviderAvailable(context: Context, authority: String): Boolean {
        val pm = context.packageManager
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveContentProvider(
                    authority,
                    android.content.pm.PackageManager.ComponentInfoFlags.of(0L)
                ) != null
            } else {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(authority, 0) != null
            }
        }.getOrDefault(false)
    }

    fun syncFromCompanionApps(context: Context): SsoSessionState? {
        val ownAuthority = "${context.packageName}.sso"
        val resolver = context.contentResolver
        for (authority in COMPANION_SSO_AUTHORITIES) {
            if (authority.equals(ownAuthority, ignoreCase = true)) continue
            if (!isProviderAvailable(context, authority)) continue
            val uri = Uri.parse("content://$authority/session")
            val cursor = runCatching {
                resolver.query(uri, null, null, null, null)
            }.getOrNull() ?: continue

            cursor.use { c ->
                if (c.moveToFirst()) {
                    val rawJson = runCatching {
                        val idx = c.getColumnIndex("session_json")
                        if (idx >= 0) c.getString(idx) else null
                    }.getOrNull()
                    val parsed = SsoSessionState.fromJsonString(rawJson)
                    if (parsed != null && parsed.isValid()) {
                        val synced = parsed.copy(
                            isOnboardingComplete = true,
                            skipExtraScreens = true,
                            syncedFromCompanion = true
                        )
                        saveVerifiedSession(context, synced)
                        return synced
                    }
                }
            }
        }
        return null
    }

    fun pushToCompanionApps(context: Context, state: SsoSessionState) {
        val ownAuthority = "${context.packageName}.sso"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put("session_json", state.toJsonString())
        }
        for (authority in COMPANION_SSO_AUTHORITIES) {
            if (authority.equals(ownAuthority, ignoreCase = true)) continue
            if (!isProviderAvailable(context, authority)) continue
            runCatching {
                resolver.insert(Uri.parse("content://$authority/session"), values)
            }
        }
    }

    fun buildCopyableSummaryText(state: SsoSessionState?): String {
        val statusLine = if (state != null && state.isValid()) {
            "Verified (${state.providerLabel}: ${state.identifier.ifBlank { state.displayName }})"
        } else {
            "Ready for instant OTP verification"
        }
        return buildString {
            appendLine("او ٹی پی تصدیق کے بعد اضافی صفحات کو مکمل طور پر بائی پاس کر دیا گیا ہے۔ اب کوڈ کی تصدیق ہوتے ہی سیشن ٹوکن محفوظ ہوگا اور ایپ براہِ راست ہوم اسکرین پر کھل جائے گی۔، تاکہ صارف کو کسی اضافی مرحلے سے نہ گزرنا پڑے۔")
            appendLine()
            appendLine("Session Status: $statusLine")
            appendLine("Backend API: https://muhammad-azam-production.up.railway.app (Backup: https://muhammad-azam.fly.dev)")
            appendLine("Flags: isOnboardingComplete = true, skipExtraScreens = true")
            appendLine("Navigation: Clear Back Stack (popUpTo 0) -> HomeScreen")
            appendLine("Permissions: Deferred (Mic / Background Audio / Notifications on first tap)")
            append("SSO Sync: Active between Rani AI & Audio App")
        }
    }

    private fun getOrCreateKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                generator.init(spec)
                generator.generateKey()
            } else {
                null
            }
        }.getOrNull()
    }

    private fun encryptWithKeystore(plainText: String): String {
        val key = getOrCreateKey() ?: return "PLAIN:${Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)}"
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteBuffer.allocate(1 + iv.size + encrypted.size)
                .put(iv.size.toByte())
                .put(iv)
                .put(encrypted)
                .array()
            "KS:${Base64.encodeToString(combined, Base64.NO_WRAP)}"
        } catch (e: Exception) {
            Log.w(TAG, "Keystore encrypt fallback: ${e.message}")
            "PLAIN:${Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)}"
        }
    }

    private fun decryptWithKeystore(payload: String): String? {
        return try {
            when {
                payload.startsWith("PLAIN:") -> {
                    String(Base64.decode(payload.removePrefix("PLAIN:"), Base64.NO_WRAP), Charsets.UTF_8)
                }
                payload.startsWith("KS:") -> {
                    val key = getOrCreateKey() ?: return null
                    val bytes = Base64.decode(payload.removePrefix("KS:"), Base64.NO_WRAP)
                    val buffer = ByteBuffer.wrap(bytes)
                    val ivLen = buffer.get().toInt() and 0xFF
                    if (ivLen <= 0 || ivLen > GCM_IV_LENGTH + 4) return null
                    val iv = ByteArray(ivLen)
                    buffer.get(iv)
                    val cipherText = ByteArray(buffer.remaining())
                    buffer.get(cipherText)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherText), Charsets.UTF_8)
                }
                else -> payload
            }
        } catch (e: Exception) {
            Log.w(TAG, "Keystore decrypt failed: ${e.message}")
            null
        }
    }
}
