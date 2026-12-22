package com.example.auth

data class AuthUserProfile(
    val uid: String,
    val displayName: String,
    val email: String?,
    val phoneNumber: String?,
    val providerLabel: String
)

object AuthInputValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val E164_REGEX = Regex("^\\+[1-9]\\d{6,14}$")

    fun isValidEmail(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotEmpty() && EMAIL_REGEX.matches(trimmed)
    }

    /**
     * Normalizes user-entered phone numbers with an optional selected country dial code (e.g. "+92", "+91", "+1")
     * into strict E.164 format (e.g. "+923001234567").
     */
    fun normalizePhoneToE164(rawPhone: String, countryDialCode: String = "+92"): String {
        val cleaned = rawPhone.trim().replace(Regex("[\\s\\-().]"), "")
        if (cleaned.isEmpty()) return ""
        return when {
            cleaned.startsWith("+") -> cleaned
            cleaned.startsWith("00") -> "+${cleaned.drop(2)}"
            cleaned.startsWith("0") -> {
                val dial = countryDialCode.trim().let { if (it.startsWith("+")) it else "+$it" }
                "$dial${cleaned.dropWhile { it == '0' }}"
            }
            else -> {
                val dial = countryDialCode.trim().let { if (it.startsWith("+")) it else "+$it" }
                "$dial$cleaned"
            }
        }
    }

    fun isValidE164Phone(phone: String): Boolean {
        return E164_REGEX.matches(phone.trim())
    }

    fun formatAuthError(rawMessage: String?, provider: String): String {
        val msg = rawMessage.orEmpty()
        return when {
            msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                msg.contains("not enabled", ignoreCase = true) -> {
                "$provider sign-in is not enabled yet in Firebase Console. Enable it under Authentication -> Sign-in method, or use Google Sign-In."
            }
            msg.contains("INVALID_PHONE_NUMBER", ignoreCase = true) -> {
                "Please enter a valid mobile number with country code (for example +923001234567 or +919876543210)."
            }
            msg.contains("INVALID_VERIFICATION_CODE", ignoreCase = true) ||
                msg.contains("SESSION_EXPIRED", ignoreCase = true) -> {
                "Invalid or expired OTP code. Please check the code or request a new OTP."
            }
            msg.contains("TOO_MANY_REQUESTS", ignoreCase = true) ||
                msg.contains("QUOTA_EXCEEDED", ignoreCase = true) -> {
                "Too many attempts right now. Please wait a bit before trying again."
            }
            msg.isNotBlank() -> msg
            else -> "$provider sign-in failed. Please try again."
        }
    }
}
