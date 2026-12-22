package com.example.ai

import com.example.data.RaniLanguage
import com.google.firebase.ai.type.QuotaExceededException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.ceil

data class QuotaRetryInfo(
    val isQuotaError: Boolean,
    val retryDelaySeconds: Long = 0L,
    val hasExplicitRetryTime: Boolean = false,
    val rawMessage: String = ""
)

data class QuotaCooldownState(
    val totalSeconds: Long,
    val remainingSeconds: Long,
    val resumeAtEpochMs: Long,
    val resumeTimeText: String,
    val message: String,
    val hasExplicitRetryTime: Boolean
)

/**
 * Extracts rate-limit / quota status and explicit retry durations (e.g. "Please retry in 38.4s",
 * "retryDelay": "45s", "try again in 2m 10s", "Retry-After: 60") from Gemini / Firebase AI errors
 * and builds localized voice + on-screen cooldown messages.
 */
object QuotaErrorParser {

    private val QUOTA_KEYWORDS_REGEX = Regex(
        """\b429\b|quota|resource[_\s-]?exhausted|rate[_\s-]?limit|too\s+many\s+requests|please\s+retry\s+in|retryDelay|retry[_\s-]?after""",
        RegexOption.IGNORE_CASE
    )

    // Matches: "retryDelay": "42.5s" or retryDelay=42s
    private val JSON_RETRY_DELAY_SECONDS = Pattern.compile(
        """retry_?delay["\s:=]*(\d+(?:\.\d+)?)\s*s""",
        Pattern.CASE_INSENSITIVE
    )

    // Matches protobuf RetryInfo JSON: "retryDelay": { "seconds": 45 } or seconds: 45
    private val PROTO_RETRY_SECONDS = Pattern.compile(
        """retry_?delay[^}]{0,80}seconds["\s:=]+(\d+)""",
        Pattern.CASE_INSENSITIVE
    )

    // Matches natural language: "retry in 38.4239s", "retry in 1m 20s", "try again in 2 minutes", "wait 30 seconds"
    private val PHRASE_RETRY_DURATION = Pattern.compile(
        """(?:retry|try\s+again|wait|available|back)\s+(?:in|after)\s+(?:about\s+)?(?:(\d+)\s*(?:hours?|hrs?|h)\b\s*)?(?:(\d+)\s*(?:minutes?|mins?|m)\b\s*)?(?:(\d+(?:\.\d+)?)\s*(?:seconds?|secs?|s)\b)?""",
        Pattern.CASE_INSENSITIVE
    )

    // Matches "Retry-After: 45"
    private val HEADER_RETRY_AFTER = Pattern.compile(
        """retry-after\s*[:=]\s*(\d+)""",
        Pattern.CASE_INSENSITIVE
    )

    // Matches "Please retry in 1m20.5s" compact duration
    private val COMPACT_MS = Pattern.compile(
        """(?:retry|in|after)\s+(\d+)m(\d+(?:\.\d+)?)s""",
        Pattern.CASE_INSENSITIVE
    )

    fun parse(throwable: Throwable?): QuotaRetryInfo {
        if (throwable == null) return QuotaRetryInfo(isQuotaError = false)
        val combined = collectErrorChainMessages(throwable)
        val hasQuotaType = hasQuotaExceptionInChain(throwable)
        return parseFromText(combined, forceQuota = hasQuotaType)
    }

    fun parseFromText(rawText: String, forceQuota: Boolean = false): QuotaRetryInfo {
        val text = rawText.trim()
        val isQuota = forceQuota || QUOTA_KEYWORDS_REGEX.containsMatchIn(text)
        if (!isQuota) {
            return QuotaRetryInfo(isQuotaError = false, rawMessage = text)
        }

        val parsedSeconds = extractRetrySeconds(text)
        return if (parsedSeconds != null && parsedSeconds > 0L) {
            QuotaRetryInfo(
                isQuotaError = true,
                retryDelaySeconds = parsedSeconds.coerceIn(1L, 86_400L),
                hasExplicitRetryTime = true,
                rawMessage = text
            )
        } else {
            QuotaRetryInfo(
                isQuotaError = true,
                retryDelaySeconds = 60L,
                hasExplicitRetryTime = false,
                rawMessage = text
            )
        }
    }

    private fun extractRetrySeconds(text: String): Long? {
        JSON_RETRY_DELAY_SECONDS.matcher(text).let { m ->
            if (m.find()) {
                val secs = m.group(1)?.toDoubleOrNull()
                if (secs != null && secs > 0) return ceil(secs).toLong()
            }
        }

        PROTO_RETRY_SECONDS.matcher(text).let { m ->
            if (m.find()) {
                val secs = m.group(1)?.toLongOrNull()
                if (secs != null && secs > 0) return secs
            }
        }

        COMPACT_MS.matcher(text).let { m ->
            if (m.find()) {
                val mins = m.group(1)?.toLongOrNull() ?: 0L
                val secs = m.group(2)?.toDoubleOrNull() ?: 0.0
                val total = mins * 60L + ceil(secs).toLong()
                if (total > 0) return total
            }
        }

        PHRASE_RETRY_DURATION.matcher(text).let { m ->
            while (m.find()) {
                val hours = m.group(1)?.toLongOrNull() ?: 0L
                val mins = m.group(2)?.toLongOrNull() ?: 0L
                val secs = m.group(3)?.toDoubleOrNull()?.let { ceil(it).toLong() } ?: 0L
                val total = hours * 3600L + mins * 60L + secs
                if (total > 0L) return total
            }
        }

        HEADER_RETRY_AFTER.matcher(text).let { m ->
            if (m.find()) {
                val secs = m.group(1)?.toLongOrNull()
                if (secs != null && secs > 0) return secs
            }
        }

        return null
    }

    private fun hasQuotaExceptionInChain(t: Throwable): Boolean {
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is QuotaExceededException) return true
            cur = cur.cause
            depth++
        }
        return false
    }

    private fun collectErrorChainMessages(t: Throwable): String {
        val sb = StringBuilder()
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 6) {
            val msg = cur.message?.trim()
            if (!msg.isNullOrEmpty()) {
                if (sb.isNotEmpty()) sb.append(" | ")
                sb.append(msg)
            }
            cur = cur.cause
            depth++
        }
        return sb.toString()
    }

    fun formatDuration(seconds: Long, language: RaniLanguage): String {
        val safe = seconds.coerceAtLeast(1L)
        val mins = safe / 60L
        val remSecs = safe % 60L
        return when (language) {
            RaniLanguage.HINDI -> when {
                mins > 0 && remSecs > 0 -> "$mins मिनट $remSecs सेकंड"
                mins > 0 -> "$mins मिनट"
                else -> "$safe सेकंड"
            }
            RaniLanguage.ENGLISH -> when {
                mins > 0 && remSecs > 0 -> "$mins min $remSecs sec"
                mins > 0 -> "$mins minute${if (mins == 1L) "" else "s"}"
                else -> "$safe second${if (safe == 1L) "" else "s"}"
            }
            RaniLanguage.URDU -> when {
                mins > 0 && remSecs > 0 -> "$mins منٹ $remSecs سیکنڈ"
                mins > 0 -> "$mins منٹ"
                else -> "$safe سیکنڈ"
            }
        }
    }

    fun formatClockTime(epochMs: Long): String {
        val fmt = SimpleDateFormat("h:mm:ss a", Locale.US)
        return fmt.format(Date(epochMs))
    }

    fun buildCooldownMessage(
        remainingSeconds: Long,
        resumeAtEpochMs: Long,
        language: RaniLanguage
    ): String {
        val duration = formatDuration(remainingSeconds, language)
        val clock = formatClockTime(resumeAtEpochMs)
        return when (language) {
            RaniLanguage.HINDI ->
                "API कोटा सीमा पूरी हो गई है। आप $duration बाद ($clock बजे) फिर से बात कर सकते हैं।"
            RaniLanguage.ENGLISH ->
                "API quota reached. You can talk again in $duration (at $clock)."
            RaniLanguage.URDU ->
                "API کوٹہ حد پوری ہو گئی ہے۔ آپ $duration بعد ($clock بجے) دوبارہ بات کر سکتے ہیں۔"
        }
    }
}
