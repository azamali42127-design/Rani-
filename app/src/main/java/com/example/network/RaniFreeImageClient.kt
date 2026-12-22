package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.ai.StudioAspectRatio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

data class FreeImageResult(
    val bitmap: Bitmap,
    val providerId: String,
    val providerLabel: String,
    val englishPrompt: String
)

class FreeImageGenerationException(
    message: String,
    val attemptErrors: List<String>
) : Exception(message)

/**
 * Free multi-tier image generation pipeline (zero paid Gemini image models, zero keys in app code):
 * 1. Pollinations direct free URL (prompt in URL -> direct image bytes).
 * 2. Pollinations authenticated free API via our backend proxy (/api/image/generate) where
 *    POLLINATIONS_API_KEY lives strictly in server environment variables.
 * 3. AI Horde anonymous free backup (apikey 0000000000).
 */
object RaniFreeImageClient {

    private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
    private const val POLLINATIONS_DIRECT_TIMEOUT_MS = 18_000
    private const val SERVER_PROXY_TIMEOUT_MS = 22_000
    private const val AI_HORDE_TIMEOUT_MS = 12_000
    private const val AI_HORDE_POLL_INTERVAL_MS = 3_000L
    private const val AI_HORDE_MAX_WAIT_MS = 45_000L
    private const val AI_HORDE_BASE_URL = "https://stablehorde.net/api/v2"
    private const val AI_HORDE_ANONYMOUS_KEY = "0000000000"
    private const val CLIENT_AGENT = "RaniAI:1.8:android"

    fun computeDimensions(aspectRatio: StudioAspectRatio): Pair<Int, Int> {
        return when (aspectRatio) {
            StudioAspectRatio.SQUARE -> 768 to 768
            StudioAspectRatio.PORTRAIT -> 576 to 1024
            StudioAspectRatio.LANDSCAPE -> 1024 to 576
        }
    }

    fun computeHordeDimensions(aspectRatio: StudioAspectRatio): Pair<Int, Int> {
        // Keep anonymous queue dimensions <= 768 and multiples of 64 for faster completion.
        return when (aspectRatio) {
            StudioAspectRatio.SQUARE -> 512 to 512
            StudioAspectRatio.PORTRAIT -> 512 to 768
            StudioAspectRatio.LANDSCAPE -> 768 to 512
        }
    }

    fun containsNonAscii(text: String): Boolean = text.any { it.code > 127 }

    suspend fun generateFreeImage(
        englishPrompt: String,
        aspectRatio: StudioAspectRatio,
        backendUrls: List<String>,
        preferAiHordeFirst: Boolean = false
    ): FreeImageResult = withContext(Dispatchers.IO) {
        val cleanPrompt = englishPrompt.trim().take(500)
        if (cleanPrompt.isBlank()) {
            throw FreeImageGenerationException(
                "Prompt is empty.",
                listOf("Validation: empty image prompt")
            )
        }

        val (width, height) = computeDimensions(aspectRatio)
        val (hordeW, hordeH) = computeHordeDimensions(aspectRatio)
        val seed = Random.nextInt(1, 2_000_000_000)
        val errors = mutableListOf<String>()

        suspend fun tryPollinationsDirect(): FreeImageResult? {
            return try {
                val bmp = fetchPollinationsDirect(cleanPrompt, width, height, seed)
                FreeImageResult(
                    bitmap = bmp,
                    providerId = "pollinations_direct",
                    providerLabel = "Pollinations (Free URL)",
                    englishPrompt = cleanPrompt
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.add("Pollinations direct URL: ${e.message ?: "failed"}")
                null
            }
        }

        suspend fun tryPollinationsServerProxy(): FreeImageResult? {
            val cleanBackends = backendUrls
                .map { it.trim().trimEnd('/') }
                .filter { it.startsWith("https://", ignoreCase = true) }
                .distinct()
            if (cleanBackends.isEmpty()) {
                errors.add("Pollinations server API key: no HTTPS server configured")
                return null
            }
            var lastProxyErr = "unreachable"
            for (base in cleanBackends) {
                currentCoroutineContext().ensureActive()
                try {
                    val bmp = fetchPollinationsViaServer(base, cleanPrompt, width, height, seed)
                    return FreeImageResult(
                        bitmap = bmp,
                        providerId = "pollinations_api_key",
                        providerLabel = "Pollinations (Server Free Key)",
                        englishPrompt = cleanPrompt
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastProxyErr = e.message ?: "failed"
                }
            }
            errors.add("Pollinations server API key: $lastProxyErr")
            return null
        }

        suspend fun tryAiHordeAnonymous(): FreeImageResult? {
            return try {
                val bmp = fetchAiHordeAnonymous(cleanPrompt, hordeW, hordeH)
                FreeImageResult(
                    bitmap = bmp,
                    providerId = "ai_horde_anonymous",
                    providerLabel = "AI Horde (Free Backup)",
                    englishPrompt = cleanPrompt
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.add("AI Horde anonymous: ${e.message ?: "failed"}")
                null
            }
        }

        if (preferAiHordeFirst) {
            tryAiHordeAnonymous()?.let { return@withContext it }
            tryPollinationsDirect()?.let { return@withContext it }
            tryPollinationsServerProxy()?.let { return@withContext it }
        } else {
            tryPollinationsDirect()?.let { return@withContext it }
            tryPollinationsServerProxy()?.let { return@withContext it }
            tryAiHordeAnonymous()?.let { return@withContext it }
        }

        val summary = errors.joinToString(" | ")
        throw FreeImageGenerationException(
            "All free image methods failed — $summary",
            errors
        )
    }

    private fun fetchPollinationsDirect(
        englishPrompt: String,
        width: Int,
        height: Int,
        seed: Int
    ): Bitmap {
        val encoded = URLEncoder.encode(englishPrompt, "UTF-8").replace("+", "%20")
        val initialUrl =
            "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&nologo=true&enhance=true&seed=$seed"
        return downloadImageBytesWithSafeRedirects(initialUrl, POLLINATIONS_DIRECT_TIMEOUT_MS)
    }

    private fun fetchPollinationsViaServer(
        baseUrl: String,
        englishPrompt: String,
        width: Int,
        height: Int,
        seed: Int
    ): Bitmap {
        val endpoint = "$baseUrl/api/image/generate"
        val body = JSONObject()
            .put("prompt", englishPrompt)
            .put("width", width)
            .put("height", height)
            .put("seed", seed)
            .toString()

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = SERVER_PROXY_TIMEOUT_MS
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Rani-Client", CLIENT_AGENT)
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = readBodyText(if (code in 200..299) conn.inputStream else conn.errorStream)
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code !in 200..299 || json?.optBoolean("ok", false) != true) {
                val errMsg = json?.optString("error").orEmpty().ifBlank { "HTTP $code" }
                throw IllegalStateException(errMsg)
            }
            val b64 = json.optString("imageBase64").trim()
            if (b64.isBlank()) throw IllegalStateException("server returned empty imageBase64")
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            return decodeBitmapOrThrow(bytes, "Pollinations server image")
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetchAiHordeAnonymous(
        englishPrompt: String,
        width: Int,
        height: Int
    ): Bitmap {
        val payload = JSONObject()
            .put("prompt", englishPrompt)
            .put("nsfw", false)
            .put("censor_nsfw", true)
            .put("r2", true)
            .put(
                "params",
                JSONObject()
                    .put("width", width)
                    .put("height", height)
                    .put("steps", 20)
                    .put("n", 1)
                    .put("cfg_scale", 7.0)
            )
            .toString()

        val submitResp = postJson(
            url = "$AI_HORDE_BASE_URL/generate/async",
            jsonBody = payload,
            headers = mapOf(
                "apikey" to AI_HORDE_ANONYMOUS_KEY,
                "Client-Agent" to CLIENT_AGENT
            )
        )
        val requestId = submitResp.optString("id").trim()
        if (requestId.isBlank()) {
            val msg = submitResp.optString("message").ifBlank { "missing job id" }
            throw IllegalStateException(msg)
        }

        val deadline = System.currentTimeMillis() + AI_HORDE_MAX_WAIT_MS
        var lastWaitSeconds = -1
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            delay(AI_HORDE_POLL_INTERVAL_MS)
            val check = getJson(
                url = "$AI_HORDE_BASE_URL/generate/check/$requestId",
                headers = mapOf("Client-Agent" to CLIENT_AGENT)
            )
            if (check.optBoolean("faulted", false)) {
                throw IllegalStateException("generation faulted in queue")
            }
            lastWaitSeconds = check.optInt("wait_time", lastWaitSeconds)
            if (check.optBoolean("done", false)) {
                val status = getJson(
                    url = "$AI_HORDE_BASE_URL/generate/status/$requestId",
                    headers = mapOf("Client-Agent" to CLIENT_AGENT)
                )
                val gen = status.optJSONArray("generations")?.optJSONObject(0)
                    ?: throw IllegalStateException("empty generations list")
                val imgValue = gen.optString("img").trim()
                if (imgValue.isBlank()) throw IllegalStateException("empty image output")
                return if (imgValue.startsWith("https://", ignoreCase = true)) {
                    downloadImageBytesWithSafeRedirects(imgValue, AI_HORDE_TIMEOUT_MS)
                } else {
                    val rawBytes = Base64.decode(imgValue, Base64.DEFAULT)
                    decodeBitmapOrThrow(rawBytes, "AI Horde image")
                }
            }
        }
        val waitNote = if (lastWaitSeconds > 0) " (queue wait ~${lastWaitSeconds}s)" else ""
        throw IllegalStateException("timed out after ${AI_HORDE_MAX_WAIT_MS / 1000}s$waitNote")
    }

    private fun downloadImageBytesWithSafeRedirects(initialUrl: String, timeoutMs: Int): Bitmap {
        var currentUrl = initialUrl
        repeat(4) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                throw IllegalStateException("non-HTTPS redirect blocked")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "image/*")
                setRequestProperty("User-Agent", CLIENT_AGENT)
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location").orEmpty().trim()
                    if (loc.isBlank()) throw IllegalStateException("HTTP $code redirect missing Location")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                } else if (code in 200..299) {
                    val contentType = conn.contentType.orEmpty().substringBefore(';').trim().lowercase()
                    if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                        throw IllegalStateException("non-image response ($contentType)")
                    }
                    val bytes = readLimitedBytes(conn.inputStream, MAX_IMAGE_BYTES)
                    return decodeBitmapOrThrow(bytes, "downloaded image")
                } else {
                    throw IllegalStateException("HTTP $code")
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("too many redirects")
    }

    private fun decodeBitmapOrThrow(bytes: ByteArray, label: String): Bitmap {
        if (bytes.isEmpty()) throw IllegalStateException("$label was empty")
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("could not decode $label bytes")
    }

    private fun readLimitedBytes(stream: java.io.InputStream?, maxBytes: Int): ByteArray {
        if (stream == null) return ByteArray(0)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        stream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw IllegalStateException("image exceeded ${maxBytes / (1024 * 1024)} MB limit")
                }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    private fun readBodyText(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText().take(2_000_000) }
    }

    private fun postJson(url: String, jsonBody: String, headers: Map<String, String>): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = AI_HORDE_TIMEOUT_MS
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = readBodyText(if (code in 200..299) conn.inputStream else conn.errorStream)
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code !in 200..299) {
                val msg = json?.optString("message").orEmpty().ifBlank { "HTTP $code" }
                throw IllegalStateException(msg)
            }
            return json ?: throw IllegalStateException("invalid JSON response")
        } finally {
            conn.disconnect()
        }
    }

    private fun getJson(url: String, headers: Map<String, String>): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = AI_HORDE_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            val text = readBodyText(if (code in 200..299) conn.inputStream else conn.errorStream)
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code !in 200..299) {
                val msg = json?.optString("message").orEmpty().ifBlank { "HTTP $code" }
                throw IllegalStateException(msg)
            }
            return json ?: throw IllegalStateException("invalid JSON response")
        } finally {
            conn.disconnect()
        }
    }
}
