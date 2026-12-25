package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.CompetitorEntity
import com.example.data.RaniLanguage
import com.example.data.ViralTopicEntity
import com.example.network.FreeImageResult
import com.example.network.RaniFreeImageClient
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "RaniGeminiRepo"
private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

private fun supportsThinkingLevel(modelName: String): Boolean {
    val normalized = modelName.trim().lowercase().removePrefix("models/")
    return normalized.startsWith("gemini-3") || normalized.startsWith("gemini-4")
}

private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 90_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class RaniGeminiRepository {

    @Volatile
    private var primaryTextModelName: String = PRIMARY_MODEL

    @Volatile
    private var fallbackTextModelName: String = FALLBACK_MODEL

    @Volatile
    private var forceFallbackMode: Boolean = false

    private val modelCache = java.util.concurrent.ConcurrentHashMap<String, GenerativeModel>()

    fun updateServerModelRouting(
        primaryModel: String,
        fallbackModel: String,
        forceFallback: Boolean
    ) {
        val cleanPrimary = com.example.network.LiveNetworkConfig.sanitizeModelId(primaryModel)
        val cleanFallback = com.example.network.LiveNetworkConfig.sanitizeModelId(fallbackModel)
        primaryTextModelName = if (cleanPrimary.isBlank() || com.example.network.LiveNetworkConfig.isAudioCapableLiveModel(cleanPrimary)) {
            PRIMARY_MODEL
        } else {
            cleanPrimary
        }
        fallbackTextModelName = if (cleanFallback.isBlank() || com.example.network.LiveNetworkConfig.isAudioCapableLiveModel(cleanFallback)) {
            FALLBACK_MODEL
        } else {
            cleanFallback
        }
        forceFallbackMode = forceFallback
    }

    fun getServerModelRouting(): Triple<String, String, Boolean> =
        Triple(primaryTextModelName, fallbackTextModelName, forceFallbackMode)

    private fun cachedModel(key: String, factory: (String) -> GenerativeModel): GenerativeModel {
        val modelId = if (forceFallbackMode && key.startsWith("primary:")) {
            fallbackTextModelName
        } else if (key.startsWith("primary:")) {
            primaryTextModelName
        } else {
            fallbackTextModelName
        }
        val cacheKey = "$key|$modelId"
        return modelCache.getOrPut(cacheKey) { factory(modelId) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if (NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        val firstModel = if (forceFallbackMode) fallback else primary
        var primaryFailure: Exception? = null
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(firstModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            primaryFailure = e
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            primaryFailure = e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (fallbackErr: CancellationException) {
            throw fallbackErr
        } catch (fallbackErr: Exception) {
            val primaryQuota = QuotaErrorParser.parse(primaryFailure)
            val fallbackQuota = QuotaErrorParser.parse(fallbackErr)
            if (primaryQuota.isQuotaError && (!fallbackQuota.isQuotaError || !fallbackQuota.hasExplicitRetryTime)) {
                throw IllegalStateException(
                    fallbackErr.message ?: primaryQuota.rawMessage,
                    primaryFailure
                )
            }
            throw fallbackErr
        }
    }

    private suspend fun streamStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        val raw = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (raw.isBlank()) {
            throw IllegalStateException("Empty response from AI model.")
        }
        return raw
    }

    private suspend fun streamStructuredMultimodalJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: Content
    ): String {
        val raw = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (raw.isBlank()) {
            throw IllegalStateException("Empty response from AI model.")
        }
        return raw
    }

    // -------------------------------------------------------------------------
    // 1. Multilingual Voice Assistant Intent & Conversational Reply (hi-IN / en-US / ur-PK)
    // -------------------------------------------------------------------------
    private val voiceIntentSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.enumeration(
                values = listOf("HINDI", "ENGLISH", "URDU"),
                description = "Language detected from the user's input or explicitly requested by the user (HINDI, ENGLISH, or URDU)."
            ),
            "spokenReply" to Schema.string(
                description = "Natural, warm, concise conversational reply in detectedLanguage (when auto-switch is ON) or the selected language (Hindi Devanagari for HINDI, English for ENGLISH, Urdu Perso-Arabic script for URDU), suitable for Text-to-Speech."
            ),
            "actionType" to Schema.enumeration(
                values = RaniActionType.entries.map { it.name },
                description = "The phone or AI agent action requested by the user."
            ),
            "actionTarget" to Schema.string(
                description = "Target for action: contact name/number for CALL_PHONE or SEND_WHATSAPP, destination for NAVIGATE_MAPS, HH:mm for SET_ALARM, minutes integer for SET_REMINDER, niche or topic for agents."
            ),
            "actionDetail" to Schema.string(
                description = "Extra detail: WhatsApp message text, alarm/reminder label, or additional context."
            )
        ),
        optionalProperties = listOf("actionTarget", "actionDetail")
    )

    private val voiceSystemInstruction = content {
        text(
            """
            ${RaniCorePersona.fullCoreSystemInstruction()}
            You support English (en-US), Hindi (hi-IN), Urdu (ur-PK), and Roman Urdu (Urdu written in Latin script like "Mera kaam yaad rakhna" or "Kal ka mausam batao").
            If AUTO_LANGUAGE_SWITCH is ON:
            - Automatically detect the user's language (ENGLISH, HINDI, or URDU, including Roman Urdu) from their speech, text, or audio, OR honor if they ask to switch languages (e.g. "speak in English", "Hindi mein bolo", "Urdu mein baat karo").
            - Set detectedLanguage to HINDI, ENGLISH, or URDU and write spokenReply in THAT detected language:
              - ENGLISH (or Roman Urdu when user types/speaks Roman Urdu): natural, concise English or Roman Urdu matching sir's style.
              - HINDI: natural, clear Hindi in Devanagari script.
              - URDU: natural, clear Urdu in Perso-Arabic Urdu script.
            If AUTO_LANGUAGE_SWITCH is OFF:
            - Keep detectedLanguage matching the selected reply language and reply in that selected language.
            Keep replies concise and easy to hear while hands-free, always calling the user "sir".
            Supported actions (fill actionType, actionTarget, actionDetail accurately):
            - Phone actions: CALL_PHONE, NAVIGATE_MAPS (local places, directions), OPEN_CAMERA, SEND_WHATSAPP, READ_WHATSAPP, SET_ALARM, SET_REMINDER, TOGGLE_DRIVE_MODE.
            - Images: Generating or editing images/photos ("tasveer banana", "photo edit karna", "Create / Edit Image" -> actionType = "OPEN_IMAGE_STUDIO" and actionTarget = exact image prompt).
            - Live Search: Weather, news, cricket, rates, local places -> actionType = "GOOGLE_SEARCH" and actionTarget = clear search query.
            - Personal Memory: "remember this", "yaad rakhna" -> SAVE_MEMORY (actionTarget = short title, actionDetail = full fact); "what did I ask you to remember", "meri memory dikhao" -> RECALL_MEMORY (actionTarget = keyword).
            - Notes & Checklists: "add to my checklist", "save note" -> ADD_NOTE_CHECKLIST (actionTarget = title/item, actionDetail = "checklist" or note body).
            - Device Controls: "turn on flashlight", "torch off", "volume up/down", "open wifi/bluetooth" -> DEVICE_CONTROL (actionTarget = "flashlight_on" / "flashlight_off" / "flashlight_toggle" / "volume_up" / "volume_down" / "wifi" / "bluetooth").
            - Smart Home: "turn on lights", "AC off" -> SMART_HOME_CONTROL (actionTarget = device name or "all", actionDetail = "on" / "off" / "toggle").
            - Docs & PDF Coach: "summarize PDF", "open document coach" -> OPEN_DOCS_COACH.
            - Autonomous Automation: "automate", "run workflow", "schedule daily task", "khudkar kaam chalao" -> START_AUTOMATION (actionTarget = task goal, actionDetail = optional interval minutes like "0", "15", "60", "1440").
            - Background Monitoring: "check server", "check internet", "system health", "engine status" -> CHECK_SYSTEM_HEALTH.
            - Creator 6-Agent Pipeline: "run all 6 agents", "creator pipeline chalao" -> RUN_CREATOR_PIPELINE (actionTarget = niche or topic).
            - Mobile Routine: "morning routine", "night routine", "driving routine" -> RUN_MOBILE_ROUTINE (actionTarget = "morning" / "night" / "driving").
            - Self Recovery: "fix errors", "self recovery", "khud theek karo" -> RUN_SELF_RECOVERY.
            - Driving Telemetry & Expenses:
              - "start trip", "start driving tracking", "safar shuru karo" -> START_DRIVING_TRIP (actionTarget = optional trip title).
              - "stop trip", "end trip", "safar khatam karo" -> STOP_DRIVING_TRIP.
              - "log fuel 2500", "toll tax 300", "maintenance 4500", "petrol dalwaya 2000" -> LOG_DRIVING_EXPENSE (actionTarget = category: "Fuel" / "Toll Tax" / "Maintenance" / "Parking / Other", actionDetail = numeric amount and optional notes separated by "|" e.g. "2500|Shell petrol").
              - "driving report", "mileage report", "safar aur kharch report" -> GET_DRIVING_REPORT.
            - Creator Agents: RUN_RESEARCHER_AGENT, RUN_COMPETITOR_AGENT, RUN_VIDEO_GENERATOR, SHOW_APPROVAL_AGENT, APPROVE_LATEST_VIDEO.
            - Agent Manager Engine: "pause all agents", "resume agents", "open agent manager", "dispatch agent <name>" -> AGENT_MANAGER_ACTION (actionTarget = "pause_all" / "resume_all" / "open" / agent name, actionDetail = optional task).
            - Tool Calling Engine: "open tool calling", "enable safe guard", "disable safe guard", "inspect tools", "run tool <name>", "gemini tool <prompt>" -> TOOL_CALLING_ACTION (actionTarget = "open" / "safe_on" / "safe_off" / "inspect" / "gemini_prompt" / tool name, actionDetail = prompt or argument).
            - Master Controller Engine: "master mode autonomous/balanced/safe/performance/eco/on_demand", "jab chalaye to chale baki band rahe", "bike mode", "bike karo", "emergency stop", "resume system", "master command <directive>" -> MASTER_CONTROL_ACTION (actionTarget = "on_demand" / "bike_mode" / "autonomous" / "balanced" / "safe" / "performance" / "eco" / "emergency_stop" / "resume" / "directive", actionDetail = directive text).
            For general questions, set actionType = "NONE".
            """.trimIndent()
        )
    }

    private fun createVoiceModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = voiceSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceIntentSchema
                maxOutputTokens = 4096
                if (supportsThinkingLevel(modelName)) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                }
            }
        )

    private val primaryVoiceModel by lazy {
        createVoiceModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackVoiceModel by lazy {
        createVoiceModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val voiceAudioSchema = Schema.obj(
        properties = mapOf(
            "userTranscript" to Schema.string(
                description = "Exact transcription of what the user spoke in the audio recording, in the language spoken."
            ),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("HINDI", "ENGLISH", "URDU"),
                description = "Language detected from the user's audio or explicitly requested (HINDI, ENGLISH, or URDU)."
            ),
            "spokenReply" to Schema.string(
                description = "Natural, warm, concise conversational reply in detectedLanguage (when auto-switch is ON) or the selected language (Hindi Devanagari for HINDI, English for ENGLISH, Urdu Perso-Arabic script for URDU), suitable for Text-to-Speech."
            ),
            "actionType" to Schema.enumeration(
                values = RaniActionType.entries.map { it.name },
                description = "The phone or AI agent action requested by the user."
            ),
            "actionTarget" to Schema.string(
                description = "Target for action: contact name/number for CALL_PHONE or SEND_WHATSAPP, destination for NAVIGATE_MAPS, HH:mm for SET_ALARM, minutes integer for SET_REMINDER, niche or topic for agents."
            ),
            "actionDetail" to Schema.string(
                description = "Extra detail: WhatsApp message text, alarm/reminder label, or additional context."
            )
        ),
        optionalProperties = listOf("actionTarget", "actionDetail")
    )

    private val primaryVoiceAudioModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            systemInstruction = voiceSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceAudioSchema
                maxOutputTokens = 4096
                if (supportsThinkingLevel(PRIMARY_MODEL)) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                }
            }
        )
    }

    private val fallbackVoiceAudioModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            systemInstruction = voiceSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceAudioSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun buildHistorySection(recentHistory: List<Content>): String = buildString {
        if (recentHistory.isNotEmpty()) {
            appendLine("Recent conversation:")
            recentHistory.takeLast(4).forEach { item ->
                val role = item.role ?: "user"
                val text = item.parts.filterIsInstance<TextPart>()
                    .joinToString(" ") { it.text }
                    .trim()
                if (text.isNotEmpty()) {
                    appendLine("- $role: $text")
                }
            }
        }
    }

    suspend fun processVoiceCommand(
        userSpeech: String,
        language: RaniLanguage,
        autoLanguageSwitch: Boolean = true,
        recentHistory: List<Content>,
        currentNiche: String,
        unreadWhatsAppCount: Int,
        pendingApprovalCount: Int,
        memoryContextPacket: String = ""
    ): VoiceIntentResult {
        val langLabel = when (language) {
            RaniLanguage.HINDI -> "Hindi (hi-IN, Devanagari script)"
            RaniLanguage.ENGLISH -> "English (en-US)"
            RaniLanguage.URDU -> "Urdu (ur-PK, Urdu script)"
        }
        val contextPrompt = buildString {
            appendLine("AUTO_LANGUAGE_SWITCH: ${if (autoLanguageSwitch) "ON" else "OFF"}")
            appendLine("Current selected language: $langLabel")
            appendLine("Context: user niche=\"$currentNiche\", unread WhatsApp=$unreadWhatsAppCount, pending approvals=$pendingApprovalCount.")
            if (memoryContextPacket.isNotBlank()) {
                appendLine(memoryContextPacket)
            }
            append(buildHistorySection(recentHistory))
            appendLine("User said: \"$userSpeech\"")
        }

        val jsonStr = streamStructuredJson(primaryVoiceModel, fallbackVoiceModel, contextPrompt)
        return parseVoiceIntentJson(jsonStr, fallbackLanguage = language, inputHintText = userSpeech)
    }

    suspend fun processAudioCommand(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        language: RaniLanguage,
        autoLanguageSwitch: Boolean = true,
        recentHistory: List<Content>,
        currentNiche: String,
        unreadWhatsAppCount: Int,
        pendingApprovalCount: Int,
        memoryContextPacket: String = ""
    ): VoiceIntentResult {
        val langLabel = when (language) {
            RaniLanguage.HINDI -> "Hindi (hi-IN, Devanagari script)"
            RaniLanguage.ENGLISH -> "English (en-US)"
            RaniLanguage.URDU -> "Urdu (ur-PK, Urdu script)"
        }
        val contextPrompt = buildString {
            appendLine("AUTO_LANGUAGE_SWITCH: ${if (autoLanguageSwitch) "ON" else "OFF"}")
            appendLine("Current selected language: $langLabel")
            appendLine("Context: user niche=\"$currentNiche\", unread WhatsApp=$unreadWhatsAppCount, pending approvals=$pendingApprovalCount.")
            if (memoryContextPacket.isNotBlank()) {
                appendLine(memoryContextPacket)
            }
            append(buildHistorySection(recentHistory))
            appendLine("Listen carefully to the user's attached audio recording, transcribe it into userTranscript, detect the spoken language into detectedLanguage, detect any phone or agent action, and reply naturally.")
        }

        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(contextPrompt)
        }
        val jsonStr = streamStructuredMultimodalJson(primaryVoiceAudioModel, fallbackVoiceAudioModel, promptContent)
        return parseVoiceIntentJson(jsonStr, fallbackLanguage = language)
    }

    suspend fun processLiveCallTurn(
        userSpeech: String? = null,
        audioBytes: ByteArray? = null,
        mimeType: String = "audio/mp4",
        cameraFrame: Bitmap? = null,
        screenFrame: Bitmap? = null,
        language: RaniLanguage,
        autoLanguageSwitch: Boolean = true,
        recentHistory: List<Content>,
        currentNiche: String,
        unreadWhatsAppCount: Int,
        pendingApprovalCount: Int
    ): VoiceIntentResult {
        val langLabel = when (language) {
            RaniLanguage.HINDI -> "Hindi (hi-IN, Devanagari script)"
            RaniLanguage.ENGLISH -> "English (en-US)"
            RaniLanguage.URDU -> "Urdu (ur-PK, Urdu script)"
        }
        val hasCamera = cameraFrame != null
        val hasScreen = screenFrame != null
        val contextPrompt = buildString {
            appendLine("AUTO_LANGUAGE_SWITCH: ${if (autoLanguageSwitch) "ON" else "OFF"}")
            appendLine("Current selected language: $langLabel")
            appendLine("Mode: LIVE CALL with Rani AI (cameraShared=$hasCamera, screenShared=$hasScreen).")
            appendLine("Context: user niche=\"$currentNiche\", unread WhatsApp=$unreadWhatsAppCount, pending approvals=$pendingApprovalCount.")
            append(buildHistorySection(recentHistory))
            if (!userSpeech.isNullOrBlank()) {
                appendLine("User said during live call: \"$userSpeech\"")
            } else if (audioBytes != null) {
                appendLine("Transcribe the attached voice audio into userTranscript and respond naturally.")
            } else {
                appendLine("The user shared their live camera or screen and tapped Analyze. Describe clearly what you see and offer helpful next-step advice in $langLabel.")
            }
            if (hasCamera) {
                appendLine("Live Camera frame is attached.")
            }
            if (hasScreen) {
                appendLine("Live Shared Screen frame is attached.")
            }
        }

        val promptContent = content {
            cameraFrame?.let { image(scaleBitmapForVision(it)) }
            screenFrame?.let { image(scaleBitmapForVision(it)) }
            if (audioBytes != null) {
                inlineData(audioBytes, mimeType)
            }
            text(contextPrompt)
        }

        val jsonStr = streamStructuredMultimodalJson(primaryVoiceAudioModel, fallbackVoiceAudioModel, promptContent)
        return parseVoiceIntentJson(jsonStr, fallbackLanguage = language, inputHintText = userSpeech.orEmpty())
    }

    private fun scaleBitmapForVision(bitmap: Bitmap, maxDim: Int = 1024): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun parseVoiceIntentJson(
        jsonStr: String,
        fallbackLanguage: RaniLanguage,
        inputHintText: String = ""
    ): VoiceIntentResult {
        val json = JSONObject(jsonStr)
        val reply = json.optString("spokenReply").ifBlank {
            when (fallbackLanguage) {
                RaniLanguage.HINDI -> "ठीक है!"
                RaniLanguage.ENGLISH -> "Got it!"
                RaniLanguage.URDU -> "ٹھیک ہے!"
            }
        }
        val actionStr = json.optString("actionType", RaniActionType.NONE.name)
        val actionType = RaniActionType.entries.firstOrNull { it.name == actionStr } ?: RaniActionType.NONE
        val target = json.optString("actionTarget", "")
        val detail = json.optString("actionDetail", "")
        val transcript = json.optString("userTranscript", "")
        val rawLang = json.optString("detectedLanguage", "")
        val parsedLang = RaniLanguage.entries.firstOrNull { it.name.equals(rawLang, ignoreCase = true) }
            ?: detectLanguageFromText(transcript.ifBlank { inputHintText })
        return VoiceIntentResult(
            spokenReply = reply,
            actionType = actionType,
            actionTarget = target,
            actionDetail = detail,
            userTranscript = transcript,
            detectedLanguage = parsedLang
        )
    }

    private fun detectLanguageFromText(sample: String): RaniLanguage? {
        if (sample.isBlank()) return null
        val hasArabic = sample.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        if (hasArabic) return RaniLanguage.URDU
        val hasDevanagari = sample.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return RaniLanguage.HINDI
        val hasLatin = sample.any { it in 'A'..'Z' || it in 'a'..'z' }
        if (hasLatin) return RaniLanguage.ENGLISH
        return null
    }

    // -------------------------------------------------------------------------
    // 1b. Live Google Search Grounding (Weather, Live News, Cricket, Rates, Info)
    // -------------------------------------------------------------------------
    private fun createGoogleSearchModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content {
                text(
                    """
                    You are Rani AI's Live Google Search Engine.
                    ALWAYS use Google Search grounding to retrieve fresh, real-time facts (today's weather, temperature, rain forecast, live news headlines, sports scores, fuel/gold/market rates, exchange rates, or current events).
                    Present the live answer clearly and concisely so it reads cleanly in cards and sounds natural via Text-to-Speech.
                    Match the user's language (Hindi Devanagari for HINDI, English for ENGLISH, Urdu Perso-Arabic script for URDU) when AUTO_LANGUAGE_SWITCH is ON, or use the specified language.
                    Include exact numbers, temperatures, dates, or latest updates found via search without inventing details.
                    """.trimIndent()
                )
            },
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                if (supportsThinkingLevel(modelName)) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                }
            }
        )

    private val primaryGoogleSearchModel by lazy {
        createGoogleSearchModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackGoogleSearchModel by lazy {
        createGoogleSearchModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    suspend fun runLiveGoogleSearch(
        query: String,
        language: RaniLanguage,
        autoLanguageSwitch: Boolean = true
    ): LiveSearchResult {
        val cleanQuery = query.trim()
        val langLabel = when (language) {
            RaniLanguage.HINDI -> "Hindi (Devanagari script)"
            RaniLanguage.ENGLISH -> "English"
            RaniLanguage.URDU -> "Urdu (Perso-Arabic script)"
        }
        val prompt = buildString {
            appendLine("AUTO_LANGUAGE_SWITCH: ${if (autoLanguageSwitch) "ON" else "OFF"}")
            appendLine("Preferred fallback language: $langLabel")
            appendLine("Use live Google Search now to answer accurately and up-to-date:")
            append(cleanQuery)
        }

        val collectedSources = LinkedHashMap<String, SearchSource>()
        val collectedQueries = LinkedHashSet<String>()

        val answer = runWithFallback(primaryGoogleSearchModel, fallbackGoogleSearchModel) { model ->
            collectedSources.clear()
            collectedQueries.clear()
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
                val metadata = chunk.candidates.firstOrNull()?.groundingMetadata
                if (metadata != null) {
                    metadata.webSearchQueries.forEach { q ->
                        if (q.isNotBlank()) collectedQueries.add(q.trim())
                    }
                    metadata.groundingChunks.forEach { gChunk ->
                        val web = gChunk.web
                        val uri = web?.uri.orEmpty()
                        if (uri.isNotBlank()) {
                            val domain = web?.domain.orEmpty()
                            val title = web?.title.orEmpty().ifBlank { domain.ifBlank { uri } }
                            collectedSources[uri] = SearchSource(
                                title = title,
                                uri = uri,
                                domain = domain
                            )
                        }
                    }
                }
            }
            buffer.toString().trim()
        }

        if (answer.isBlank()) {
            throw IllegalStateException("Live Google Search returned an empty answer.")
        }

        val detected = if (autoLanguageSwitch) {
            detectLanguageFromText(cleanQuery) ?: detectLanguageFromText(answer) ?: language
        } else {
            language
        }

        return LiveSearchResult(
            query = cleanQuery,
            answerText = answer,
            sources = collectedSources.values.toList(),
            webSearchQueries = collectedQueries.toList(),
            detectedLanguage = detected
        )
    }

    // -------------------------------------------------------------------------
    // 2. Agent 1: Researcher Agent (Deep Niche Research & Viral Topics)
    // -------------------------------------------------------------------------
    private val researchSchema = Schema.obj(
        properties = mapOf(
            "topics" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Catchy Hindi/Hinglish viral video title"),
                        "hook" to Schema.string(description = "First 3-second spoken Hindi hook"),
                        "viralScore" to Schema.integer(description = "Estimated virality score from 70 to 99"),
                        "audience" to Schema.string(description = "Target viewer segment in Hindi"),
                        "whyViral" to Schema.string(description = "Brief reason why this topic will trend now in Hindi")
                    )
                ),
                description = "5 high-potential viral video topics"
            )
        )
    )

    private fun createJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        tokens: Int = 8192
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = tokens
            if (supportsThinkingLevel(modelName)) {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        }
    )

    private val primaryResearchModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, researchSchema, 8192)
    }
    private val fallbackResearchModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, researchSchema, 8192)
    }

    suspend fun runResearcherAgent(niche: String): List<ViralTopicEntity> {
        val prompt = """
            आप Rani AI की Researcher Agent हैं।
            निश (Niche): "$niche"
            इस निश के लिए 5 सबसे ज़्यादा वायरल होने वाले शॉर्ट-फॉर्म/यूट्यूब वीडियो टॉपिक्स ढूँढें।
            सभी टाइटल, हुक, ऑडियंस और कारण आसान और दमदार हिंदी में लिखें।
        """.trimIndent()

        val jsonStr = streamStructuredJson(primaryResearchModel, fallbackResearchModel, prompt)
        val json = JSONObject(jsonStr)
        val arr = json.getJSONArray("topics")
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ViralTopicEntity(
                niche = niche,
                title = obj.getString("title"),
                hook = obj.getString("hook"),
                viralScore = obj.optInt("viralScore", 88).coerceIn(1, 100),
                audience = obj.optString("audience", "हिंदी क्रिएटर्स"),
                whyViral = obj.optString("whyViral", "ट्रेंडिंग टॉपिक")
            )
        }
    }

    // -------------------------------------------------------------------------
    // 3. Agent 2: Competitor Analysis Agent
    // -------------------------------------------------------------------------
    private val competitorSchema = Schema.obj(
        properties = mapOf(
            "reports" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "competitorName" to Schema.string(),
                        "topFormat" to Schema.string(description = "Their winning content format in Hindi"),
                        "contentGap" to Schema.string(description = "What they are missing in Hindi"),
                        "todayCounterMove" to Schema.string(description = "Actionable counter-video idea for today in Hindi")
                    )
                )
            )
        )
    )

    private val primaryCompetitorModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, competitorSchema, 8192)
    }
    private val fallbackCompetitorModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, competitorSchema, 8192)
    }

    suspend fun runCompetitorAgent(
        niche: String,
        competitors: List<CompetitorEntity>
    ): List<CompetitorEntity> {
        val namesList = competitors.joinToString(", ") { "${it.name} (${it.platform})" }
        val prompt = """
            आप Rani AI की Daily Competitor Analysis Agent हैं।
            यूज़र का निश: "$niche"
            कॉम्पिटिटर्स: $namesList
            प्रत्येक कॉम्पिटिटर के लिए आज का विश्लेषण हिंदी में दें: उनकी मुख्य स्ट्रेटेजी (topFormat), कंटेंट गैप (contentGap), और आज यूज़र को कौन सा बेहतर वीडियो बनाना चाहिए (todayCounterMove)।
        """.trimIndent()

        val jsonStr = streamStructuredJson(primaryCompetitorModel, fallbackCompetitorModel, prompt)
        val arr = JSONObject(jsonStr).getJSONArray("reports")
        val now = System.currentTimeMillis()
        return competitors.mapIndexed { index, existing ->
            val obj = if (index < arr.length()) arr.getJSONObject(index) else null
            if (obj != null) {
                existing.copy(
                    latestInsight = obj.optString("topFormat", existing.latestInsight),
                    contentGap = obj.optString("contentGap", existing.contentGap),
                    counterMove = obj.optString("todayCounterMove", existing.counterMove),
                    lastCheckedAt = now
                )
            } else {
                existing.copy(lastCheckedAt = now)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. Agent 3: Video Generator Agent (AI Avatar Script & Storyboard)
    // -------------------------------------------------------------------------
    private val videoGenSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(),
            "durationSeconds" to Schema.integer(),
            "avatarOutfitAndMood" to Schema.string(description = "AI Avatar look, lighting, and energy in Hindi"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timestamp" to Schema.string(description = "e.g. 0:00 - 0:05"),
                        "spokenHindiLine" to Schema.string(description = "Exact Hindi voiceover line for AI avatar"),
                        "avatarAction" to Schema.string(description = "Gesture/expression for the AI avatar"),
                        "visualOverlay" to Schema.string(description = "On-screen text/B-roll prompt")
                    )
                )
            )
        )
    )

    private val primaryVideoGenModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, videoGenSchema, 8192)
    }
    private val fallbackVideoGenModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, videoGenSchema, 8192)
    }

    suspend fun runVideoGeneratorAgent(
        topic: String,
        avatarStyle: String
    ): GeneratedVideoBlueprint {
        val prompt = """
            आप Rani AI की Video Generator Agent हैं।
            टॉपिक: "$topic"
            AI अवतार: "$avatarStyle"
            45 से 60 सेकंड का एक हाई-रिटेंशन Reels/Shorts वीडियो ब्लूप्रिंट और पूरा हिंदी स्क्रिप्ट तैयार करें।
            4 से 5 स्पष्ट सीन बनाएं जिनमें AI अवतार के हाव-भाव, विज़ुअल ओवरले और दमदार हिंदी डायलॉग हों।
        """.trimIndent()

        val jsonStr = streamStructuredJson(primaryVideoGenModel, fallbackVideoGenModel, prompt)
        val json = JSONObject(jsonStr)
        val scenesArr = json.optJSONArray("scenes") ?: JSONArray()
        val scenes = (0 until scenesArr.length()).map { i ->
            val s = scenesArr.getJSONObject(i)
            VideoScene(
                timestamp = s.optString("timestamp", "0:${i * 12}"),
                spokenHindiLine = s.getString("spokenHindiLine"),
                avatarAction = s.optString("avatarAction", "मुस्कुराते हुए कैमरे की ओर देखें"),
                visualOverlay = s.optString("visualOverlay", "मुख्य बिंदु टेक्स्ट")
            )
        }
        val fullScript = scenes.joinToString("\n\n") { "[${it.timestamp}] ${it.spokenHindiLine}" }
        return GeneratedVideoBlueprint(
            title = json.optString("title", topic),
            durationSeconds = json.optInt("durationSeconds", 50),
            avatarOutfitAndMood = json.optString("avatarOutfitAndMood", "आत्मविश्वास भरा प्रेजेंटर लुक"),
            scenes = scenes,
            fullHindiScript = fullScript
        )
    }

    /**
     * Converts Urdu, Hindi, or Roman Urdu/Hindi prompts into a clear English image-generation prompt
     * using the existing text model so free image generators understand every request accurately.
     * Falls back safely to the original prompt if translation fails or times out.
     */
    suspend fun translatePromptToEnglish(rawPrompt: String): String {
        val trimmed = rawPrompt.trim()
        if (trimmed.isBlank()) return "vibrant high-detail digital artwork with rich lighting"
        val instruction = """
            Translate and refine the following image request into ONE clear, concise English image-generation prompt (under 65 words).
            If it is already in clear English, keep its meaning intact and clean up minor typos only.
            Return ONLY the English prompt text — no quotes, no prefixes, no explanations.

            Request: $trimmed
        """.trimIndent()
        return try {
            withTimeout(10_000L) {
                val translated = runWithFallback(
                    cachedModel("primary:img_prompt_en") { id -> Firebase.ai.generativeModel(modelName = id) },
                    cachedModel("fallback:img_prompt_en") { id -> Firebase.ai.generativeModel(modelName = id) }
                ) { model ->
                    model.generateContent(instruction).text?.trim().orEmpty()
                }
                translated
                    .removeSurrounding("\"")
                    .removeSurrounding("'")
                    .lineSequence()
                    .firstOrNull { it.isNotBlank() }
                    ?.trim()
                    ?.take(450)
                    ?.ifBlank { trimmed }
                    ?: trimmed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Prompt English translation skipped, using original: ${e.message}")
            trimmed
        }
    }

    suspend fun generateFreeStudioImage(
        prompt: String,
        aspectRatio: StudioAspectRatio,
        modelChoice: StudioImageModelChoice = StudioImageModelChoice.POLLINATIONS_FREE,
        resolutionTier: StudioResolutionTier = StudioResolutionTier.RES_1K,
        editMode: StudioEditMode = StudioEditMode.STANDARD,
        backendUrls: List<String> = emptyList()
    ): FreeImageResult {
        val rawInstruction = buildString {
            when (editMode) {
                StudioEditMode.REMOVE_BG -> {
                    append(prompt.ifBlank { "clean isolated subject" })
                    append(", plain solid white studio background, sharp subject edges")
                }
                StudioEditMode.ISOLATE_OBJECT -> {
                    append(prompt.ifBlank { "isolated main object" })
                    append(", centered on clean plain light background")
                }
                StudioEditMode.UPSCALE_8K -> {
                    append(prompt.ifBlank { "high detail studio artwork" })
                    append(", crisp sharp details, clean lighting")
                }
                StudioEditMode.STYLE_MATCH, StudioEditMode.STANDARD -> {
                    append(
                        prompt.ifBlank {
                            "vibrant high-detail digital artwork with rich lighting and crisp composition"
                        }
                    )
                }
            }
        }.trim()

        val englishPrompt = translatePromptToEnglish(rawInstruction)
        val freeResult = RaniFreeImageClient.generateFreeImage(
            englishPrompt = englishPrompt,
            aspectRatio = aspectRatio,
            backendUrls = backendUrls,
            preferAiHordeFirst = modelChoice == StudioImageModelChoice.AI_HORDE_FREE
        )

        val processedCutout = if (editMode == StudioEditMode.REMOVE_BG || editMode == StudioEditMode.ISOLATE_OBJECT) {
            ImageLayerCompositor.removeEdgeBackdropToTransparent(freeResult.bitmap)
        } else {
            freeResult.bitmap
        }

        val targetPx = if (editMode == StudioEditMode.UPSCALE_8K) {
            StudioResolutionTier.RES_8K.targetLongEdgePx
        } else {
            resolutionTier.targetLongEdgePx
        }
        val finalBitmap = if (targetPx > 1024 && maxOf(processedCutout.width, processedCutout.height) < targetPx) {
            ImageLayerCompositor.upscaleBitmapToTarget(processedCutout, minOf(targetPx, 2048))
        } else {
            processedCutout
        }
        return freeResult.copy(bitmap = finalBitmap)
    }

    suspend fun generateOrEditStudioImage(
        prompt: String,
        attachedImages: List<Bitmap>,
        aspectRatio: StudioAspectRatio,
        modelChoice: StudioImageModelChoice = StudioImageModelChoice.POLLINATIONS_FREE,
        resolutionTier: StudioResolutionTier = StudioResolutionTier.RES_1K,
        editMode: StudioEditMode = StudioEditMode.STANDARD,
        subjectReference: Bitmap? = null,
        styleReference: Bitmap? = null,
        lockSubjectConsistency: Boolean = true,
        backendUrls: List<String> = emptyList()
    ): Bitmap {
        return generateFreeStudioImage(
            prompt = prompt,
            aspectRatio = aspectRatio,
            modelChoice = modelChoice,
            resolutionTier = resolutionTier,
            editMode = editMode,
            backendUrls = backendUrls
        ).bitmap
    }

    suspend fun generateDocumentContent(
        title: String,
        instructions: String,
        language: RaniLanguage
    ): String {
        val docPrompt = """
            Create a clean, structured document titled "$title".
            Instructions: ${instructions.ifBlank { title }}
            Language preference: ${language.nativeName}.
            Format with clear headings and bullet points ready to save or share.
        """.trimIndent()
        return runWithFallback(
            cachedModel("primary:doc") { id -> Firebase.ai.generativeModel(modelName = id) },
            cachedModel("fallback:doc") { id -> Firebase.ai.generativeModel(modelName = id) }
        ) { model ->
            model.generateContent(docPrompt).text?.trim().orEmpty()
        }
    }

    private val primaryVisionAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                if (supportsThinkingLevel(PRIMARY_MODEL)) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                }
            }
        )
    }

    private val fallbackVisionAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun analyzeStudioImages(
        prompt: String,
        images: List<Bitmap>,
        language: RaniLanguage,
        autoLanguageSwitch: Boolean
    ): String {
        val langHint = when (language) {
            RaniLanguage.HINDI -> "Hindi"
            RaniLanguage.ENGLISH -> "English"
            RaniLanguage.URDU -> "Urdu"
        }
        val instruction = prompt.trim().ifBlank {
            "Inspect all key objects, text, style, and details in this image, and suggest 2 precision edits."
        }
        val fullPrompt = buildString {
            appendLine("AUTO_LANGUAGE_SWITCH: ${if (autoLanguageSwitch) "ON" else "OFF"}")
            appendLine("Fallback reply language: $langHint")
            append(instruction)
        }
        val payload = content {
            images.take(3).forEach { bmp ->
                image(scaleBitmapForVision(bmp, 1024))
            }
            text(fullPrompt)
        }
        return streamStructuredMultimodalJson(primaryVisionAnalysisModel, fallbackVisionAnalysisModel, payload).trim()
    }

    suspend fun inspectVisualFrame(
        frame: Bitmap,
        prompt: String,
        language: RaniLanguage,
        liveTranslateTarget: String? = null
    ): String {
        val targetLang = liveTranslateTarget?.takeIf { it.isNotBlank() } ?: language.nativeName
        val instruction = buildString {
            appendLine("Perform detailed visual object inspection on this live frame.")
            appendLine("Identify objects, visible text, brand labels, potential issues, and next helpful action.")
            appendLine("Reply concisely (2-4 spoken sentences) in $targetLang.")
            if (prompt.isNotBlank()) {
                appendLine("User question: $prompt")
            }
        }
        val payload = content {
            image(scaleBitmapForVision(frame, 1280))
            text(instruction)
        }
        return streamStructuredMultimodalJson(primaryVisionAnalysisModel, fallbackVisionAnalysisModel, payload).trim()
    }

    // -------------------------------------------------------------------------
    // Multimodal Document / PDF / Image Analyzer & Step-by-Step Interactive Coach
    // -------------------------------------------------------------------------
    private val documentCoachSchema = Schema.obj(
        properties = mapOf(
            "summaryOrAnswer" to Schema.string(
                description = "Clear summary, extracted key insights, or direct answer to the user's question about the document or image."
            ),
            "translatedText" to Schema.string(
                description = "Accurate translation into the requested target language when mode is TRANSLATE, or key translated takeaway otherwise."
            ),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "stepNumber" to Schema.integer(),
                        "title" to Schema.string(description = "Short actionable step title"),
                        "instruction" to Schema.string(description = "Clear interactive coaching explanation for this step")
                    )
                ),
                description = "Actionable step-by-step coaching plan derived from the PDF, document, or image."
            )
        ),
        optionalProperties = listOf("translatedText")
    )

    private val primaryDocCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = documentCoachSchema
                maxOutputTokens = 8192
                if (supportsThinkingLevel(PRIMARY_MODEL)) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                }
            }
        )
    }

    private val fallbackDocCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = documentCoachSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun analyzeDocumentOrImage(
        fileName: String,
        fileBytes: ByteArray?,
        mimeType: String?,
        bitmap: Bitmap?,
        mode: DocumentAnalysisMode,
        targetLanguageLabel: String,
        userQuestion: String
    ): DocumentAnalysisResult {
        val instruction = buildString {
            appendLine("You are Rani AI's Multimodal Document & Step-by-Step Coach.")
            appendLine("Document/File: \"$fileName\"")
            appendLine("Requested Mode: ${mode.name}")
            appendLine("Target Language for summary/translation/coaching: $targetLanguageLabel")
            when (mode) {
                DocumentAnalysisMode.SUMMARIZE ->
                    appendLine("Provide a crisp executive summary in summaryOrAnswer plus 3-5 helpful action steps.")
                DocumentAnalysisMode.TRANSLATE ->
                    appendLine("Translate the key content faithfully into $targetLanguageLabel in translatedText, and summarize briefly in summaryOrAnswer.")
                DocumentAnalysisMode.COACH ->
                    appendLine("Break this document or visual down into 4 to 7 progressive, interactive step-by-step coaching steps so the user can master or complete it step by step.")
                DocumentAnalysisMode.ASK_QA ->
                    appendLine("Answer the user's question accurately grounded ONLY in the attached document/image, and list relevant next steps.")
            }
            if (userQuestion.isNotBlank()) {
                appendLine("User follow-up question / focus: \"$userQuestion\"")
            }
        }

        val payload = content {
            if (bitmap != null) {
                image(scaleBitmapForVision(bitmap, 1280))
            } else if (fileBytes != null && fileBytes.isNotEmpty()) {
                if (mimeType.orEmpty().startsWith("text/")) {
                    val decoded = fileBytes.toString(Charsets.UTF_8).take(80_000)
                    text("--- DOCUMENT TEXT CONTENT ($fileName) ---\n$decoded")
                } else if (!mimeType.isNullOrBlank()) {
                    inlineData(fileBytes, mimeType)
                }
            }
            text(instruction)
        }

        val jsonStr = streamStructuredMultimodalJson(primaryDocCoachModel, fallbackDocCoachModel, payload)
        val json = JSONObject(jsonStr)
        val stepsArr = json.optJSONArray("steps") ?: JSONArray()
        val parsedSteps = (0 until stepsArr.length()).map { idx ->
            val obj = stepsArr.getJSONObject(idx)
            DocumentCoachStep(
                stepNumber = obj.optInt("stepNumber", idx + 1),
                title = obj.optString("title", "Step ${idx + 1}"),
                instruction = obj.optString("instruction", "")
            )
        }
        return DocumentAnalysisResult(
            fileName = fileName,
            mode = mode,
            summaryOrAnswer = json.optString("summaryOrAnswer").trim(),
            translatedText = json.optString("translatedText").trim(),
            steps = parsedSteps
        )
    }

    suspend fun generateAvatarSceneThumbnail(
        topicTitle: String,
        backendUrls: List<String> = emptyList()
    ): Bitmap {
        val rawPrompt =
            "vibrant 9:16 vertical social media video thumbnail featuring an Indian AI content creator avatar in modern studio lighting presenting about: $topicTitle, clean editorial look, high contrast, no text"
        return generateFreeStudioImage(
            prompt = rawPrompt,
            aspectRatio = StudioAspectRatio.PORTRAIT,
            modelChoice = StudioImageModelChoice.POLLINATIONS_FREE,
            resolutionTier = StudioResolutionTier.RES_1K,
            backendUrls = backendUrls
        ).bitmap
    }

    // -------------------------------------------------------------------------
    // 5. Agent 4: Video Editing Agent (Music, SFX, Timed Hindi Captions)
    // -------------------------------------------------------------------------
    private val videoEditSchema = Schema.obj(
        properties = mapOf(
            "musicTrackMood" to Schema.string(description = "Background music style in Hindi"),
            "bpm" to Schema.integer(description = "Music tempo BPM"),
            "sfxPlan" to Schema.string(description = "Sound effects timeline (whoosh, pop, riser) in Hindi"),
            "timedHindiCaptions" to Schema.string(description = "Timed SRT-style dynamic captions in Hindi"),
            "aspectRatio" to Schema.string(description = "e.g. 9:16 Reels / YouTube Shorts")
        )
    )

    private val primaryVideoEditModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, videoEditSchema, 4096)
    }
    private val fallbackVideoEditModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, videoEditSchema, 4096)
    }

    suspend fun runVideoEditingAgent(title: String, fullHindiScript: String): VideoEditBlueprint {
        val prompt = """
            आप Rani AI की Video Editing Agent हैं।
            वीडियो टाइटल: "$title"
            स्क्रिप्ट:
            $fullHindiScript

            इस वीडियो के लिए प्रोफेशनल एडिटिंग पैकेज बनाएं: बैकग्राउंड म्यूज़िक मूड, BPM, साउंड इफ़ेक्ट्स (SFX) की टाइमलाइन, और समय के साथ हिंदी कैप्शन।
        """.trimIndent()

        val jsonStr = streamStructuredJson(primaryVideoEditModel, fallbackVideoEditModel, prompt)
        val json = JSONObject(jsonStr)
        return VideoEditBlueprint(
            musicTrackMood = json.getString("musicTrackMood"),
            bpm = json.optInt("bpm", 118),
            sfxPlan = json.getString("sfxPlan"),
            timedHindiCaptions = json.getString("timedHindiCaptions"),
            aspectRatio = json.optString("aspectRatio", "9:16 Vertical")
        )
    }

    // -------------------------------------------------------------------------
    // 6. Agent 6: Auto Upload Agent (SEO Metadata & Distribution Prep)
    // -------------------------------------------------------------------------
    private val uploadSeoSchema = Schema.obj(
        properties = mapOf(
            "youtubeTitle" to Schema.string(description = "High-CTR YouTube Shorts title"),
            "instagramCaption" to Schema.string(description = "Engaging Hindi/Hinglish Instagram Reels caption"),
            "hashtags" to Schema.string(description = "10 trending hashtags separated by spaces"),
            "bestPostTime" to Schema.string(description = "Recommended India peak posting time in Hindi"),
            "whatsappTeaser" to Schema.string(description = "Short WhatsApp channel teaser message in Hindi")
        )
    )

    private val primaryUploadModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, uploadSeoSchema, 4096)
    }
    private val fallbackUploadModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, uploadSeoSchema, 4096)
    }

    suspend fun runAutoUploadPrepAgent(title: String, scriptSummary: String): UploadSeoBlueprint {
        val prompt = """
            आप Rani AI की Auto Upload Agent हैं।
            वीडियो टाइटल: "$title"
            स्क्रिप्ट सार: "$scriptSummary"
            YouTube Shorts, Instagram Reels और WhatsApp शेयर के लिए वायरल टाइटल, कैप्शन, हैशटैग और भारत के हिसाब से बेस्ट पोस्टिंग टाइम तैयार करें।
        """.trimIndent()

        val jsonStr = streamStructuredJson(primaryUploadModel, fallbackUploadModel, prompt)
        val json = JSONObject(jsonStr)
        return UploadSeoBlueprint(
            youtubeTitle = json.getString("youtubeTitle"),
            instagramCaption = json.getString("instagramCaption"),
            hashtags = json.getString("hashtags"),
            bestPostTime = json.getString("bestPostTime"),
            whatsappTeaser = json.getString("whatsappTeaser")
        )
    }

    // -------------------------------------------------------------------------
    // Autonomous Automation Engine: Multi-Step Workflow Planner & Reporter
    // -------------------------------------------------------------------------
    private val automationPlanSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short descriptive workflow title"),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Step action title"),
                        "targetEngine" to Schema.enumeration(
                            values = listOf(
                                "GOOGLE_SEARCH",
                                "IMAGE_STUDIO",
                                "ORCHESTRATOR",
                                "PHONE_ACTIONS",
                                "BACKGROUND_MONITOR"
                            ),
                            description = "Which Rani Engine should execute this step."
                        ),
                        "actionPayload" to Schema.string(
                            description = "Exact query, image prompt, memory save/note summary, reminder ('<minutes>|<title>'), or synthesis prompt."
                        )
                    )
                ),
                description = "2 to 5 sequential executable steps to accomplish the goal."
            )
        )
    )

    private val primaryAutomationPlanModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, automationPlanSchema, 4096)
    }

    private val fallbackAutomationPlanModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, automationPlanSchema, 4096)
    }

    suspend fun planAutomationWorkflow(
        goalPrompt: String,
        memoryContextPacket: String,
        language: RaniLanguage
    ): com.example.engine.PlannedAutomationWorkflow {
        val prompt = buildString {
            appendLine("You are Rani AI's Autonomous Automation Workflow Planner.")
            appendLine("Decompose the user's goal into 2 to 5 concrete sequential steps delegated to Rani's real engines:")
            appendLine("- GOOGLE_SEARCH: live web search (weather, news, prices, research query)")
            appendLine("- IMAGE_STUDIO: generate an AI image (provide clear visual prompt)")
            appendLine("- BACKGROUND_MONITOR: inspect server, network, system RAM/health")
            appendLine("- PHONE_ACTIONS: set a reminder formatted strictly as '<minutes>|<title>' or 'note:<title>|<body text>'")
            appendLine("- ORCHESTRATOR: synthesize memories, prior conversation, and previous step outputs or save to Personal Memory ('memory:<title>|<fact>')")
            appendLine("Target summary/output language: ${language.nativeName}")
            if (memoryContextPacket.isNotBlank()) {
                appendLine()
                appendLine(memoryContextPacket)
            }
            appendLine()
            appendLine("User Automation Goal: \"$goalPrompt\"")
        }

        val jsonStr = streamStructuredJson(primaryAutomationPlanModel, fallbackAutomationPlanModel, prompt)
        val json = JSONObject(jsonStr)
        val title = json.optString("title").ifBlank { goalPrompt.take(48) }
        val arr = json.optJSONArray("steps") ?: JSONArray()
        val parsedSteps = (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            val engineStr = obj.optString("targetEngine", "ORCHESTRATOR")
            val engine = com.example.engine.RaniEngineId.entries.firstOrNull { it.name == engineStr }
                ?: com.example.engine.RaniEngineId.ORCHESTRATOR
            val stepTitle = obj.optString("title", "Step ${idx + 1}")
            val payload = obj.optString("actionPayload", goalPrompt)
            com.example.engine.PlannedAutomationStep(
                title = stepTitle,
                targetEngine = engine,
                actionPayload = payload
            )
        }
        val finalSteps = if (parsedSteps.isNotEmpty()) {
            parsedSteps
        } else {
            listOf(
                com.example.engine.PlannedAutomationStep(
                    title = "Research & Gather Data",
                    targetEngine = com.example.engine.RaniEngineId.GOOGLE_SEARCH,
                    actionPayload = goalPrompt
                ),
                com.example.engine.PlannedAutomationStep(
                    title = "Compile Final Report",
                    targetEngine = com.example.engine.RaniEngineId.ORCHESTRATOR,
                    actionPayload = "Summarize findings for: $goalPrompt"
                )
            )
        }
        return com.example.engine.PlannedAutomationWorkflow(
            title = title,
            steps = finalSteps
        )
    }

    private val primaryReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                if (supportsThinkingLevel(PRIMARY_MODEL)) {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                }
            }
        )
    }

    private val fallbackReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun synthesizeAutomationReport(
        goalTitle: String,
        stepOutputsSummary: String,
        memoryContextPacket: String,
        language: RaniLanguage
    ): String {
        val prompt = buildString {
            appendLine("Write a concise, clear execution report in ${language.nativeName} for this completed autonomous workflow.")
            appendLine("Workflow: $goalTitle")
            if (memoryContextPacket.isNotBlank()) {
                appendLine(memoryContextPacket)
            }
            appendLine("Step Results:")
            appendLine(stepOutputsSummary)
            appendLine("Summarize what was completed, key insights, and any follow-up recommendation in 3-5 clean sentences.")
        }
        return streamStructuredJson(primaryReportModel, fallbackReportModel, prompt).trim()
    }

    // -------------------------------------------------------------------------
    // Engine 5: Memory Extraction from Recent Conversations
    // -------------------------------------------------------------------------
    private val memoryExtractionSchema = Schema.obj(
        properties = mapOf(
            "memories" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short descriptive title"),
                        "content" to Schema.string(description = "Concrete durable fact, preference, or task learned from conversation"),
                        "category" to Schema.string(description = "One of: Personal, Work, Preference, Auto-Learned")
                    )
                ),
                description = "Up to 5 important long-term facts extracted from the conversation"
            )
        )
    )

    suspend fun extractMemoriesFromConversation(
        recentConversationText: String,
        existingMemoriesText: String,
        language: RaniLanguage
    ): List<Triple<String, String, String>> {
        val prompt = buildString {
            appendLine("You are Rani AI's Memory Engine (Engine 5).")
            appendLine("Extract up to 4 useful, durable personal facts, user preferences, goals, or important details from the recent conversation below.")
            appendLine("Skip trivial greetings and skip anything already present in EXISTING MEMORIES.")
            appendLine("Write clear concise titles/content matching the user's language (${language.nativeName} or English/Roman Urdu as used).")
            if (existingMemoriesText.isNotBlank()) {
                appendLine("EXISTING MEMORIES:\n$existingMemoriesText")
            }
            appendLine("RECENT CONVERSATION:\n$recentConversationText")
        }
        val primary = cachedModel("primary:mem_extract") { modelId ->
            createJsonModel(modelId, ThinkingLevel.LOW, memoryExtractionSchema, 4096)
        }
        val fallback = cachedModel("fallback:mem_extract") { modelId ->
            createJsonModel(modelId, ThinkingLevel.MINIMAL, memoryExtractionSchema, 4096)
        }
        val jsonStr = streamStructuredJson(primary, fallback, prompt)
        val arr = JSONObject(jsonStr).optJSONArray("memories") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            val content = obj.optString("content").trim()
            val category = obj.optString("category", "Auto-Learned").trim().ifBlank { "Auto-Learned" }
            if (title.isNotBlank() && content.isNotBlank()) Triple(title, content, category) else null
        }
    }

    // -------------------------------------------------------------------------
    // Engine 6: Voice Intelligence Engine (Tone, Language & Intent Report)
    // -------------------------------------------------------------------------
    private val voiceIntelSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguagesSummary" to Schema.string(description = "Languages & scripts observed across the conversation"),
            "userMoodAndTone" to Schema.string(description = "User tone, urgency, and emotional sentiment"),
            "activeTopics" to Schema.string(description = "Primary topics and intents the user is focused on"),
            "recommendedResponseStyle" to Schema.string(description = "Recommended voice pace, formality, and language style"),
            "suggestedFollowUp" to Schema.string(description = "Best 1-sentence proactive follow-up Rani can speak or run next")
        )
    )

    suspend fun analyzeVoiceConversationIntelligence(
        conversationText: String,
        preferredLanguage: RaniLanguage
    ): com.example.engine.ConversationIntelligenceReport {
        val prompt = buildString {
            appendLine("You are Rani AI's Voice Intelligence Engine (Engine 6).")
            appendLine("Analyze this recent voice/chat conversation for language mix (Urdu, Roman Urdu, English, Hindi), tone/sentiment, active topics, and suggested follow-up.")
            appendLine("Reply cleanly in ${preferredLanguage.nativeName} or English.")
            appendLine("CONVERSATION:\n$conversationText")
        }
        val primary = cachedModel("primary:voice_intel") { modelId ->
            createJsonModel(modelId, ThinkingLevel.LOW, voiceIntelSchema, 2048)
        }
        val fallback = cachedModel("fallback:voice_intel") { modelId ->
            createJsonModel(modelId, ThinkingLevel.MINIMAL, voiceIntelSchema, 2048)
        }
        val json = JSONObject(streamStructuredJson(primary, fallback, prompt))
        return com.example.engine.ConversationIntelligenceReport(
            detectedLanguagesSummary = json.optString("detectedLanguagesSummary", preferredLanguage.nativeName),
            userMoodAndTone = json.optString("userMoodAndTone", "Conversational & focused"),
            activeTopics = json.optString("activeTopics", "General assistant tasks"),
            recommendedResponseStyle = json.optString("recommendedResponseStyle", "Warm, concise bilingual reply"),
            suggestedFollowUp = json.optString("suggestedFollowUp", "Ask what task to automate next.")
        )
    }

    // -------------------------------------------------------------------------
    // Bilingual Transcription Formatter (Urdu / English / Urdu-English Code-Switching)
    // -------------------------------------------------------------------------
    enum class BilingualTransformMode(val label: String, val instruction: String) {
        CLEAN_CODE_SWITCH(
            label = "Code-Switch (اردو + EN)",
            instruction = "Clean punctuation and speech recognition errors while preserving natural Urdu-English code-switching (write Urdu words cleanly in Urdu script and English words cleanly in English)."
        ),
        URDU_SCRIPT(
            label = "اردو Script",
            instruction = "Convert and polish the entire transcript into clear, natural Pakistani Urdu Perso-Arabic script (اردو), preserving meaning."
        ),
        ENGLISH_TRANSLATION(
            label = "English",
            instruction = "Convert and polish the entire transcript into clear, natural English while preserving all names, numbers, and intent."
        ),
        ROMAN_URDU(
            label = "Roman Urdu",
            instruction = "Convert and polish the entire transcript into clear, natural Roman Urdu mixed with English terms (easy to read Latin script)."
        )
    }

    suspend fun formatBilingualTranscript(
        rawTranscript: String,
        mode: BilingualTransformMode
    ): String {
        if (rawTranscript.isBlank()) return ""
        val prompt = buildString {
            appendLine("You are Rani AI's Bilingual Urdu & English Transcription Specialist.")
            appendLine("Task: ${mode.instruction}")
            appendLine("Do not add preambles, explanations, or markdown fences. Return ONLY the clean formatted transcript text.")
            appendLine()
            appendLine("RAW TRANSCRIPT:")
            appendLine(rawTranscript.trim())
        }
        val primary = cachedModel("primary:bilingual_tx") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    maxOutputTokens = 2048
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.LOW
                        }
                    }
                }
            )
        }
        val fallback = cachedModel("fallback:bilingual_tx") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    maxOutputTokens = 2048
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.MINIMAL
                        }
                    }
                }
            )
        }
        return streamStructuredJson(primary, fallback, prompt).trim()
    }

    // -------------------------------------------------------------------------
    // Real-time Gemini Text Translation (75+ languages)
    // -------------------------------------------------------------------------
    suspend fun translateTextWithGemini(
        text: String,
        targetLanguage: String
    ): String {
        val clean = text.trim()
        if (clean.isBlank()) return ""
        val target = targetLanguage.trim().ifBlank { "English" }
        val prompt = buildString {
            appendLine("Translate the following text accurately and naturally into $target.")
            appendLine("Return ONLY the translated text without quotes, labels, or explanations.")
            appendLine()
            appendLine(clean)
        }
        val primary = cachedModel("primary:live_translate") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    maxOutputTokens = 2048
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.MINIMAL
                        }
                    }
                }
            )
        }
        val fallback = cachedModel("fallback:live_translate") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    maxOutputTokens = 2048
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.MINIMAL
                        }
                    }
                }
            )
        }
        return streamStructuredJson(primary, fallback, prompt).trim()
    }

    /**
     * Real-time Hindi / Urdu / English translation backed by Gemini 4 Live Translate
     * with automatic fallback to Gemini 4 Hydrogen / 3.5 Flash Lite if unavailable.
     * Supports short, calm phrasing when Driving Mode is active.
     */
    suspend fun translateLiveSpeechHiUrEn(
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
        drivingMode: Boolean = false
    ): String {
        val clean = text.trim()
        if (clean.isBlank()) return ""
        val source = sourceLanguage.trim().ifBlank { "Auto" }
        val target = targetLanguage.trim().ifBlank { "English" }
        val prompt = buildString {
            appendLine("Translate the following spoken message from $source into natural $target (Hindi/Urdu/English).")
            if (drivingMode) {
                appendLine("DRIVING MODE: Keep the translation very short, calm, and crystal clear to hear while driving (1 concise sentence).")
            }
            appendLine("Return ONLY the translated speech in $target without quotes, labels, or explanations.")
            appendLine()
            appendLine(clean)
        }
        val translatePrimary = modelCache.getOrPut("live_translate_model:gemini-3.5-flash-lite") {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    maxOutputTokens = if (drivingMode) 256 else 1024
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.MINIMAL
                    }
                }
            )
        }
        return try {
            withTimeout(12_000L) {
                val buffer = StringBuilder()
                translatePrimary.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString().trim().ifBlank { throw IllegalStateException("Empty translate stream") }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini 4 Live Translate unavailable or failed; falling back cleanly", e)
            val fallbackPrompt = if (drivingMode) {
                "$prompt\n(Keep response under 18 words for driving safety.)"
            } else {
                prompt
            }
            val primary = cachedModel("primary:live_translate") { modelId ->
                Firebase.ai.generativeModel(
                    modelName = modelId,
                    generationConfig = generationConfig {
                        maxOutputTokens = 1024
                        if (supportsThinkingLevel(modelId)) {
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = ThinkingLevel.MINIMAL
                            }
                        }
                    }
                )
            }
            val fallback = cachedModel("fallback:live_translate") { modelId ->
                Firebase.ai.generativeModel(
                    modelName = modelId,
                    generationConfig = generationConfig {
                        maxOutputTokens = 1024
                        if (supportsThinkingLevel(modelId)) {
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = ThinkingLevel.MINIMAL
                            }
                        }
                    }
                )
            }
            streamStructuredJson(primary, fallback, fallbackPrompt).trim()
        }
    }

    // -------------------------------------------------------------------------
    // Engine 12 & 13: Native Gemini Multi-Turn Tool Calling Orchestration Loop
    // -------------------------------------------------------------------------
    data class GeminiToolCallOutcome(
        val finalReply: String,
        val calledTools: List<String>
    )

    suspend fun runGeminiToolCallingPrompt(
        userPrompt: String,
        language: RaniLanguage,
        memoryContextPacket: String,
        onDemandOnlyEnabled: Boolean,
        onExecuteToolCall: suspend (FunctionCallPart) -> FunctionResponsePart
    ): GeminiToolCallOutcome {
        val clean = userPrompt.trim()
        require(clean.isNotBlank()) { "Prompt cannot be blank." }
        val systemText = buildString {
            appendLine(RaniCorePersona.fullCoreSystemInstruction())
            appendLine("Use ONLY the registered tools that are directly needed to fulfill sir's request.")
            if (onDemandOnlyEnabled) {
                appendLine("ON-DEMAND AUTO SYSTEM IS ACTIVE: Only the exact tool you call wakes up and runs; all other tools and engines stay asleep.")
            }
            appendLine("After tools execute and return FunctionResponses, summarize what ran and the result clearly in ${language.nativeName} (or Roman Urdu/English matching the user).")
            if (memoryContextPacket.isNotBlank()) {
                appendLine()
                appendLine(memoryContextPacket.take(1500))
            }
        }.trim()

        val tools = listOf(Tool.functionDeclarations(buildAllGeminiToolDeclarations()))
        val primary = cachedModel("primary:gemini_tools") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                tools = tools,
                systemInstruction = content { text(systemText) },
                generationConfig = generationConfig {
                    maxOutputTokens = 2048
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.LOW
                        }
                    }
                }
            )
        }
        val fallback = cachedModel("fallback:gemini_tools") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                tools = tools,
                systemInstruction = content { text(systemText) },
                generationConfig = generationConfig {
                    maxOutputTokens = 2048
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.MINIMAL
                        }
                    }
                }
            )
        }

        val calledTools = mutableListOf<String>()
        val replyText = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat()
            var response = chat.sendMessage(clean)
            var hops = 0
            while (response.functionCalls.isNotEmpty() && hops < 4) {
                hops += 1
                val responseParts = mutableListOf<FunctionResponsePart>()
                for (call in response.functionCalls) {
                    calledTools += call.name
                    responseParts += onExecuteToolCall(call)
                }
                val toolTurn = content(role = "function") {
                    responseParts.forEach { part(it) }
                }
                response = chat.sendMessage(toolTurn)
            }
            response.text?.trim().orEmpty()
        }

        val finalSummary = replyText.ifBlank {
            if (calledTools.isNotEmpty()) {
                "Executed Gemini tools: ${calledTools.distinct().joinToString(", ")}"
            } else {
                "Completed request via Gemini."
            }
        }
        return GeminiToolCallOutcome(
            finalReply = finalSummary,
            calledTools = calledTools.distinct()
        )
    }

    // -------------------------------------------------------------------------
    // Engine 17, 19 & 20: Feelings, Auto Builder & Code Agent Gemini Engines
    // -------------------------------------------------------------------------
    private val feelingsDeepSchema = Schema.obj(
        mapOf(
            "detectedUserMood" to Schema.string("Short label for detected user mood e.g. Stressed, Excited, Focused"),
            "recommendedEmotion" to Schema.string("One of: CALM, CARING, EMPATHETIC, EXCITED, FOCUSED, PROTECTIVE"),
            "empathyCue" to Schema.string("Short 1-sentence empathetic insight"),
            "toneGuidance" to Schema.string("How Rani should tune pacing, warmth, and phrasing"),
            "empathyPercent" to Schema.integer("40..100"),
            "warmthPercent" to Schema.integer("40..100"),
            "energyPercent" to Schema.integer("20..100")
        )
    )

    suspend fun analyzeUserMoodAndEmpathy(
        sampleText: String,
        currentEmotionLabel: String,
        preferredLanguage: RaniLanguage
    ): com.example.engine.FeelingsEngine.DeepFeelingAnalysis {
        val prompt = buildString {
            appendLine("You are Rani AI's Engine 17 (Feelings & Empathy Engine).")
            appendLine("Current Rani emotion: $currentEmotionLabel | Preferred language: ${preferredLanguage.nativeName}")
            appendLine("Sense the user's emotional state from this utterance/context and recommend how Rani should respond:")
            appendLine(sampleText)
        }
        val primary = cachedModel("primary:feelings") { modelId ->
            createJsonModel(modelId, ThinkingLevel.LOW, feelingsDeepSchema, 1024)
        }
        val fallback = cachedModel("fallback:feelings") { modelId ->
            createJsonModel(modelId, ThinkingLevel.MINIMAL, feelingsDeepSchema, 1024)
        }
        val json = JSONObject(streamStructuredJson(primary, fallback, prompt))
        return com.example.engine.FeelingsEngine.DeepFeelingAnalysis(
            detectedUserMood = json.optString("detectedUserMood", "Attentive"),
            recommendedEmotion = json.optString("recommendedEmotion", "CARING"),
            empathyCue = json.optString("empathyCue", "Responding with warm understanding."),
            toneGuidance = json.optString("toneGuidance", "Warm, balanced pacing with supportive clarity."),
            empathyPercent = json.optInt("empathyPercent", 90),
            warmthPercent = json.optInt("warmthPercent", 88),
            energyPercent = json.optInt("energyPercent", 74)
        )
    }

    private val autoBuilderSchema = Schema.obj(
        mapOf(
            "title" to Schema.string("Concise title for the built solution"),
            "architectureSummary" to Schema.string("Clear 2-4 sentence architecture & component overview"),
            "generatedSpecOrCode" to Schema.string("Complete actionable code, schema, or blueprint implementation"),
            "verificationChecklist" to Schema.array(Schema.string("Verification / test step"))
        )
    )

    suspend fun runAutoBuilderGeneration(
        goal: String,
        targetKind: com.example.engine.AutoBuildTargetKind,
        preferredLanguage: RaniLanguage,
        memoryContext: String
    ): com.example.engine.AutoBuilderEngine.GeneratedBuildPayload {
        val prompt = buildString {
            appendLine(RaniCorePersona.fullCoreSystemInstruction())
            appendLine("You are Rani AI's Engine 19 (Auto Builder Engine).")
            appendLine("Target Deliverable Type: ${targetKind.label} (${targetKind.subtitle})")
            appendLine("User Language Preference: ${preferredLanguage.nativeName}")
            appendLine("Goal to Build: $goal")
            if (memoryContext.isNotBlank()) {
                appendLine("Personal Context:\n${memoryContext.take(1200)}")
            }
            appendLine("Generate complete, clean, working architecture and code/HTML/portal implementation, and an honest verification checklist. If external paid accounts/domains are needed, state what Rani cannot do and list exact steps for sir.")
        }
        val primary = cachedModel("primary:autobuilder") { modelId ->
            createJsonModel(modelId, ThinkingLevel.LOW, autoBuilderSchema, 4096)
        }
        val fallback = cachedModel("fallback:autobuilder") { modelId ->
            createJsonModel(modelId, ThinkingLevel.MINIMAL, autoBuilderSchema, 4096)
        }
        val json = JSONObject(streamStructuredJson(primary, fallback, prompt))
        val checksArr = json.optJSONArray("verificationChecklist") ?: JSONArray()
        val checks = (0 until checksArr.length()).mapNotNull { idx ->
            checksArr.optString(idx).takeIf { it.isNotBlank() }
        }
        return com.example.engine.AutoBuilderEngine.GeneratedBuildPayload(
            title = json.optString("title", goal.take(48)),
            architectureSummary = json.optString("architectureSummary", ""),
            generatedSpecOrCode = json.optString("generatedSpecOrCode", ""),
            verificationChecklist = checks
        )
    }

    private val codeAgentSchema = Schema.obj(
        mapOf(
            "summary" to Schema.string("Brief explanation of code generated, bugs fixed, or refactoring done"),
            "codeOutput" to Schema.string("Clean ready-to-use source code without markdown fences"),
            "diagnostics" to Schema.array(Schema.string("Key check, edge case, or improvement note"))
        )
    )

    suspend fun runCodeAgentTask(
        mode: com.example.engine.CodeAgentMode,
        languageLabel: String,
        promptText: String,
        codeSnippet: String,
        memoryContext: String
    ): com.example.engine.CodeAgentEngine.CodeExecutionResult {
        val prompt = buildString {
            appendLine(RaniCorePersona.fullCoreSystemInstruction())
            appendLine("You are Rani AI's Engine 20 (Code Agent Engine) — a senior software engineer.")
            appendLine("Mode: ${mode.label}")
            appendLine("Target Language / Stack: $languageLabel")
            appendLine("Task Prompt: $promptText")
            if (codeSnippet.isNotBlank()) {
                appendLine("Existing Code Context:\n$codeSnippet")
            }
            if (memoryContext.isNotBlank()) {
                appendLine("Project/Memory Context:\n${memoryContext.take(1000)}")
            }
            appendLine("Explain in simple words what was wrong and what changed, and provide clean patch code.")
        }
        val primary = cachedModel("primary:codeagent") { modelId ->
            createJsonModel(modelId, ThinkingLevel.LOW, codeAgentSchema, 4096)
        }
        val fallback = cachedModel("fallback:codeagent") { modelId ->
            createJsonModel(modelId, ThinkingLevel.MINIMAL, codeAgentSchema, 4096)
        }
        val json = JSONObject(streamStructuredJson(primary, fallback, prompt))
        val diagArr = json.optJSONArray("diagnostics") ?: JSONArray()
        val diags = (0 until diagArr.length()).mapNotNull { idx ->
            diagArr.optString(idx).takeIf { it.isNotBlank() }
        }
        return com.example.engine.CodeAgentEngine.CodeExecutionResult(
            summary = json.optString("summary", "${mode.label} complete"),
            codeOutput = json.optString("codeOutput", ""),
            diagnostics = diags
        )
    }

    suspend fun generateStyledReplyDraft(
        recipient: String,
        incomingMessage: String,
        userStyleSamples: String,
        draftHint: String,
        preferredLanguage: RaniLanguage
    ): String {
        val prompt = buildString {
            appendLine(RaniCorePersona.CREATOR_IDENTITY_RULE)
            appendLine("Draft a short natural message reply to '$recipient' for this incoming message: \"$incomingMessage\".")
            appendLine("Match Azam's (sir's) own casual/respectful writing style shown here: $userStyleSamples")
            if (draftHint.isNotBlank()) {
                appendLine("Specific instruction from sir: $draftHint")
            }
            appendLine("Preferred language context: ${preferredLanguage.nativeName} / Roman Urdu / English as appropriate.")
            appendLine("Return ONLY the message text ready to show sir for approval before sending.")
        }
        val primary = cachedModel("primary:styled_reply") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    maxOutputTokens = 512
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                    }
                }
            )
        }
        val fallback = cachedModel("fallback:styled_reply") { modelId ->
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    maxOutputTokens = 512
                    if (supportsThinkingLevel(modelId)) {
                        thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                    }
                }
            )
        }
        return streamStructuredJson(primary, fallback, prompt).trim()
    }

    companion object {
        private data class GeminiToolSpec(
            val name: String,
            val description: String,
            val parameters: Map<String, Schema>
        )

        private val ALL_TOOL_SPECS: List<GeminiToolSpec> = listOf(
            GeminiToolSpec(
                name = "call_phone",
                description = "Initiate a phone call or open the dialer for a contact name or phone number.",
                parameters = mapOf("target" to Schema.string("Contact name or phone number to call"))
            ),
            GeminiToolSpec(
                name = "navigate_maps",
                description = "Search local places or start Google Maps directions/navigation to a destination.",
                parameters = mapOf("destination" to Schema.string("Place name, category (e.g. nearest pharmacy), or address"))
            ),
            GeminiToolSpec(
                name = "open_camera",
                description = "Open the Rani AI camera screen.",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "generate_or_edit_image",
                description = "Generate a brand-new AI image OR edit the currently attached/latest image using Gemini image model. Always displays directly on the SAME screen as an overlay without navigating away or interrupting the live call/mic. Never call open_app_screen('images') for image generation.",
                parameters = mapOf("prompt" to Schema.string("Detailed prompt describing the image to generate or the edit to apply"))
            ),
            GeminiToolSpec(
                name = "send_whatsapp",
                description = "Prepare and open a WhatsApp message to a recipient.",
                parameters = mapOf(
                    "recipient" to Schema.string("Contact name or phone number"),
                    "message" to Schema.string("Message text body")
                )
            ),
            GeminiToolSpec(
                name = "set_alarm",
                description = "Set a morning or scheduled alarm clock on the phone.",
                parameters = mapOf(
                    "time_hhmm" to Schema.string("24-hour time string in HH:mm format"),
                    "label" to Schema.string("Alarm title or label")
                )
            ),
            GeminiToolSpec(
                name = "set_reminder",
                description = "Set a reminder or timer in minutes.",
                parameters = mapOf(
                    "minutes" to Schema.string("Integer minutes from now"),
                    "title" to Schema.string("Reminder description")
                )
            ),
            GeminiToolSpec(
                name = "save_memory",
                description = "Save an important personal fact, preference, or detail to persistent Personal Memory.",
                parameters = mapOf(
                    "title" to Schema.string("Short memory label"),
                    "content" to Schema.string("Memory content to remember")
                )
            ),
            GeminiToolSpec(
                name = "recall_memory",
                description = "Search and retrieve saved Personal Memory details matching a topic or query.",
                parameters = mapOf("query" to Schema.string("Topic or keyword to search in personal memory"))
            ),
            GeminiToolSpec(
                name = "add_note_or_checklist",
                description = "Save a new note or checklist item for the user.",
                parameters = mapOf(
                    "title" to Schema.string("Short note or checklist item title"),
                    "body" to Schema.string("Optional note body or details"),
                    "type" to Schema.string("Either 'checklist' or 'note'")
                )
            ),
            GeminiToolSpec(
                name = "control_device",
                description = "Control device hardware/settings: flashlight on/off, volume up/down, wifi panel, bluetooth settings, display settings.",
                parameters = mapOf("command" to Schema.string("One of: flashlight_on, flashlight_off, flashlight_toggle, volume_up, volume_down, wifi, bluetooth, display"))
            ),
            GeminiToolSpec(
                name = "control_smart_home",
                description = "Turn a smart home device ON/OFF or adjust it (e.g. Living Room Light, AC, Fan, Smart Lock).",
                parameters = mapOf(
                    "device_name" to Schema.string("Smart home device name or 'all'"),
                    "state" to Schema.string("Target state: 'on', 'off', or 'toggle'")
                )
            ),
            GeminiToolSpec(
                name = "open_docs_coach",
                description = "Open the Multimodal PDF & Document Coach screen for summarizing, translating, or step-by-step document help.",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "create_document",
                description = "Create and save a full structured document, report, letter, or proposal in the background without pausing the live voice call.",
                parameters = mapOf(
                    "title" to Schema.string("Document title"),
                    "instructions" to Schema.string("Topic, points, or full instructions for the document")
                )
            ),
            GeminiToolSpec(
                name = "run_researcher_agent",
                description = "Run the Researcher AI Agent to find 5 viral content topics for a creator niche.",
                parameters = mapOf("niche" to Schema.string("Topic or creator niche"))
            ),
            GeminiToolSpec(
                name = "toggle_drive_mode",
                description = "Turn hands-free Drive Mode ON or OFF.",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "google_search_live",
                description = "Search Google live for real-time weather forecasts, local places, breaking news, cricket scores, gold/petrol prices, or current events.",
                parameters = mapOf("query" to Schema.string("Clear search query with location or topic"))
            ),
            GeminiToolSpec(
                name = "start_automation",
                description = "Create and start or schedule a multi-step Autonomous Automation workflow across Rani's engines (search, image generation, memory, reminders, monitoring, reporting).",
                parameters = mapOf(
                    "goal" to Schema.string("What multi-step task should run autonomously"),
                    "schedule_minutes" to Schema.string("Optional integer minutes interval for recurring/delayed scheduling, or '0' for immediate execution")
                )
            ),
            GeminiToolSpec(
                name = "check_system_health",
                description = "Run the Background Monitoring Engine to check server reachability, internet connection, all engine statuses, and device performance.",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "run_creator_pipeline",
                description = "Run the 6-Agent Creator Pipeline (Researcher -> Competitor -> Video Script -> Editing -> Approval -> Auto Upload) for a topic or niche.",
                parameters = mapOf("niche" to Schema.string("Creator niche or video topic"))
            ),
            GeminiToolSpec(
                name = "run_mobile_routine",
                description = "Run a multi-step Mobile Automation phone routine (morning, night, driving).",
                parameters = mapOf("routine" to Schema.string("Routine name: morning, night, or driving"))
            ),
            GeminiToolSpec(
                name = "run_self_recovery",
                description = "Run the Self Recovery Engine to automatically diagnose and repair disconnects, slow servers, low memory, or failed tasks.",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "start_driving_trip",
                description = "Start real-time GPS Driving / Bike Telemetry trip tracking (distance, duration, live speed, fuel & mileage).",
                parameters = mapOf("title" to Schema.string("Optional trip name or route description"))
            ),
            GeminiToolSpec(
                name = "stop_driving_trip",
                description = "Stop the active GPS Driving / Bike Telemetry trip and save final distance, mileage & estimated fuel cost.",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "log_driving_expense",
                description = "Log a driving expense such as Fuel, Toll Tax, Maintenance, or Parking.",
                parameters = mapOf(
                    "category" to Schema.string("One of: Fuel, Toll Tax, Maintenance, Parking"),
                    "amount" to Schema.string("Numeric expense amount"),
                    "notes" to Schema.string("Optional fuel liters or description")
                )
            ),
            GeminiToolSpec(
                name = "get_driving_report",
                description = "Get live Driving Telemetry status (distance, speed, duration, mileage, fuel, toll & maintenance expense report).",
                parameters = emptyMap()
            ),
            GeminiToolSpec(
                name = "manage_agents",
                description = "Control the Agent Manager Engine: pause/resume/restart/dispatch any of the 12 Rani AI agents.",
                parameters = mapOf(
                    "command" to Schema.string("One of: pause_all, resume_all, pause_agent, resume_agent, dispatch, status"),
                    "agent_query" to Schema.string("Optional agent name or ID (e.g. Researcher, Automation, Memory, Driving)"),
                    "task" to Schema.string("Optional task prompt to dispatch")
                )
            ),
            GeminiToolSpec(
                name = "tool_registry_inspect",
                description = "Inspect or configure the Tool Calling Engine registry, Safe Guard policy, and call latency metrics.",
                parameters = mapOf(
                    "action" to Schema.string("One of: summary, safe_on, safe_off, enable_tool, disable_tool"),
                    "tool_name" to Schema.string("Optional specific tool name")
                )
            ),
            GeminiToolSpec(
                name = "master_controller_directive",
                description = "Control the top-level Master Controller Engine: change global operating mode, trigger/clear emergency kill-switch, or execute a coordinated directive.",
                parameters = mapOf(
                    "directive" to Schema.string("Directive or mode command (e.g. 'on_demand', 'bike mode', 'autonomous mode', 'safe mode', 'performance mode', 'eco mode', 'emergency stop', 'resume system')")
                )
            ),
            GeminiToolSpec(
                name = "toggle_bike_ride_mode",
                description = "Turn Bike / Ride On-Demand Auto Mode ON or OFF. When ON, starts Bike Ride GPS telemetry + On-Demand Auto so non-essential background tools stay off.",
                parameters = mapOf(
                    "enabled" to Schema.string("'on', 'off', or 'toggle'"),
                    "trip_title" to Schema.string("Optional ride title (default Bike Ride)")
                )
            ),
            GeminiToolSpec(
                name = "set_on_demand_auto_mode",
                description = "Enable or disable the On-Demand Auto system ('jab chalaye to chale baki band rahe') across Master Controller, Tool Calling Engine, and Agent Manager.",
                parameters = mapOf("enabled" to Schema.string("'on' or 'off'"))
            ),
            GeminiToolSpec(
                name = "live_translate_text",
                description = "Translate any phrase or sentence across 75+ languages (Urdu, Hindi, Arabic, English, Spanish, French, etc.) and optionally toggle Live Translate interpreter mode.",
                parameters = mapOf(
                    "text" to Schema.string("Text to translate"),
                    "target_language" to Schema.string("Target language name e.g. Urdu, English, Arabic, Japanese"),
                    "enable_live_translate" to Schema.string("Optional 'true' or 'false' to toggle Live Translate mode")
                )
            ),
            GeminiToolSpec(
                name = "format_bilingual_transcript",
                description = "Clean or convert conversation transcripts between Urdu script, English, Roman Urdu, and Urdu+English code-switching.",
                parameters = mapOf(
                    "text" to Schema.string("Transcript text to polish/convert (leave blank to use latest voice transcript)"),
                    "mode" to Schema.string("One of: code_switch, urdu, english, roman_urdu")
                )
            ),
            GeminiToolSpec(
                name = "inspect_live_vision",
                description = "Inspect the currently active Live Camera or Screen Share frame using Gemini Multimodal Vision Q&A.",
                parameters = mapOf("prompt" to Schema.string("Question or what to inspect in the frame"))
            ),
            GeminiToolSpec(
                name = "control_live_media",
                description = "Control Live Call Camera Share, flip camera lens (front/back), stop Screen Share, or toggle Proactive Vision.",
                parameters = mapOf("action" to Schema.string("One of: camera_on, camera_off, flip_camera, screen_stop, proactive_on, proactive_off"))
            ),
            GeminiToolSpec(
                name = "control_wake_word",
                description = "Configure Wake Word Engine 4 ('Hey Rani' / 'اے رانی'): enter standby, wake immediately, set sensitivity, or add/remove custom wake phrases.",
                parameters = mapOf(
                    "action" to Schema.string("One of: standby, wake, add_phrase, remove_phrase, set_sensitivity, status"),
                    "value" to Schema.string("Phrase text or sensitivity float (e.g. 0.08)")
                )
            ),
            GeminiToolSpec(
                name = "memory_engine_manage",
                description = "Use Engine 5 Memory Engine to AI-extract durable facts from recent conversations, save a categorized memory, or search memories.",
                parameters = mapOf(
                    "action" to Schema.string("One of: extract, save, search"),
                    "title" to Schema.string("Memory title for save"),
                    "content" to Schema.string("Memory content for save or query for search"),
                    "category" to Schema.string("Category e.g. Personal, Work, Bike, Automation")
                )
            ),
            GeminiToolSpec(
                name = "voice_intelligence_control",
                description = "Control Engine 6 Voice Intelligence & Barge-In: analyze conversation mood/language, switch language (urdu/hindi/english), adjust speech rate/pitch, or toggle Barge-In.",
                parameters = mapOf(
                    "action" to Schema.string("One of: analyze, set_language, set_rate, set_pitch, barge_in_on, barge_in_off, test_sample"),
                    "value" to Schema.string("Optional language ('urdu'/'hindi'/'english') or float rate/pitch")
                )
            ),
            GeminiToolSpec(
                name = "server_management_control",
                description = "Control Engine 9 Server Manager: probe Gemini servers, reconnect live WebSocket stream, toggle failover mode, or switch text/live Gemini model.",
                parameters = mapOf(
                    "action" to Schema.string("One of: probe_all, reconnect_live, failover_on, failover_off, select_text_model, select_live_model, reset_session"),
                    "value" to Schema.string("Optional model ID or custom host")
                )
            ),
            GeminiToolSpec(
                name = "toggle_background_engines",
                description = "Pause or enable Engine 2 Autonomous Automation Scheduler and Engine 3 Background Monitor.",
                parameters = mapOf(
                    "target" to Schema.string("One of: scheduler, monitor, both"),
                    "enabled" to Schema.string("'on' or 'off'")
                )
            ),
            GeminiToolSpec(
                name = "read_whatsapp_and_alerts",
                description = "Read recent WhatsApp messages, notifications, and pending Creator Video approvals.",
                parameters = mapOf("limit" to Schema.string("Optional max count e.g. 5"))
            ),
            GeminiToolSpec(
                name = "open_app_screen",
                description = "Navigate directly to a Rani AI screen ONLY when the user explicitly asks to open that screen. NEVER call this for image generation (use generate_or_edit_image in-place instead). Navigation must never cut the live call or mic.",
                parameters = mapOf("screen" to Schema.string("One of: voice, live_call, camera, images, docs, engines, memory, tools, settings"))
            ),
            GeminiToolSpec(
                name = "pipecat_pipeline_control",
                description = "Control Engine 14 Pipecat Frame Pipeline: trace real-time VAD/STT/LLM/TTS/Barge-In processors, inspect latency, or trigger pipeline barge-in.",
                parameters = mapOf(
                    "action" to Schema.string("One of: trace, status, enable_processor, disable_processor, barge_in"),
                    "processor_id" to Schema.string("Optional processor ID: transport_in, vad_gate, stt_processor, llm_context, tts_output, barge_in_filter")
                )
            ),
            GeminiToolSpec(
                name = "vision_agent_inspect",
                description = "Invoke Engine 15 Vision Agents (Scene Watcher, Object Inspector, Screen Copilot, Visual Doc Coach) to analyze the active camera or screen frame.",
                parameters = mapOf(
                    "agent_role" to Schema.string("One of: scene_watcher, object_inspector, screen_copilot, doc_coach"),
                    "prompt" to Schema.string("Focused inspection prompt")
                )
            ),
            GeminiToolSpec(
                name = "mastra_workflow_run",
                description = "Execute a declarative multi-step Engine 16 Mastra workflow graph with memory thread hydration and quality eval scoring.",
                parameters = mapOf(
                    "workflow_id" to Schema.string("One of: mastra_voice_action, mastra_vision_research, mastra_daily_brief, mastra_bike_telemetry"),
                    "topic" to Schema.string("Topic or goal input for the workflow graph")
                )
            ),
            GeminiToolSpec(
                name = "feelings_engine_sense",
                description = "Invoke Engine 17 Feelings & Empathy Engine to sense user mood or tune Rani's emotional tone (CALM, CARING, EMPATHETIC, EXCITED, FOCUSED, PROTECTIVE).",
                parameters = mapOf(
                    "action" to Schema.string("One of: sense, set_emotion, status"),
                    "value" to Schema.string("Utterance to sense or emotion state name")
                )
            ),
            GeminiToolSpec(
                name = "proactive_engine_pulse",
                description = "Invoke Engine 18 Proactive Anticipation Engine to evaluate battery, alerts, driving trip, checklists & mood and surface or toggle proactive suggestions.",
                parameters = mapOf(
                    "action" to Schema.string("One of: evaluate, toggle_auto, status"),
                    "enabled" to Schema.string("Optional true or false when toggling auto mode")
                )
            ),
            GeminiToolSpec(
                name = "auto_builder_generate",
                description = "Invoke Engine 19 Auto Builder Engine to autonomously plan and build websites, server portals, Compose features, workflows, or APIs.",
                parameters = mapOf(
                    "goal" to Schema.string("What sir wants Auto Builder to plan and build"),
                    "target_kind" to Schema.string("One of: website_portal, android_feature, automation_blueprint, api_backend, creator_launch_pack")
                )
            ),
            GeminiToolSpec(
                name = "code_agent_execute",
                description = "Invoke Engine 20 Code Agent Engine to inspect app logs/errors, prepare safe fixes with backups, write code, or generate unit tests.",
                parameters = mapOf(
                    "mode" to Schema.string("One of: generate, review_fix, refactor, write_tests, explain"),
                    "language" to Schema.string("Target stack e.g. Kotlin / Jetpack Compose, TypeScript, Python, SQL"),
                    "prompt" to Schema.string("Coding instruction or bug description"),
                    "code_snippet" to Schema.string("Optional existing source code to review, fix, or refactor")
                )
            ),
            GeminiToolSpec(
                name = "morning_brief_run",
                description = "Speak sir's Morning Brief with live weather, route & traffic, important messages, and today's tasks.",
                parameters = mapOf("route" to Schema.string("Optional daily commute city or route"))
            ),
            GeminiToolSpec(
                name = "reply_draft_style",
                description = "Draft a message reply in sir's own personal writing style and ask confirmation before sending.",
                parameters = mapOf(
                    "recipient" to Schema.string("Contact name or number"),
                    "incoming_message" to Schema.string("Received message text"),
                    "draft_hint" to Schema.string("Optional point to include in the reply")
                )
            ),
            GeminiToolSpec(
                name = "followup_reminder_manage",
                description = "Add, list, or complete Follow-Up Reminders for promises sir made to people.",
                parameters = mapOf(
                    "action" to Schema.string("One of: add, list, complete"),
                    "person" to Schema.string("Person sir promised"),
                    "promise" to Schema.string("What was promised"),
                    "hours" to Schema.string("Hours until reminder")
                )
            ),
            GeminiToolSpec(
                name = "driving_mode_voice",
                description = "Driving Mode hands-free voice announcer: toggle driving voice, announce who is calling or messaging, and give short calm replies.",
                parameters = mapOf(
                    "action" to Schema.string("One of: on, off, announce_call, announce_message, reply, status"),
                    "sender" to Schema.string("Caller or sender name"),
                    "text" to Schema.string("Message or short calm reply")
                )
            ),
            GeminiToolSpec(
                name = "call_screening_manage",
                description = "Screen unknown calls, identify who is calling and why, and inform sir calmly.",
                parameters = mapOf(
                    "action" to Schema.string("One of: screen, list"),
                    "caller" to Schema.string("Caller name or number"),
                    "reason" to Schema.string("Reason caller stated")
                )
            ),
            GeminiToolSpec(
                name = "live_translation_speech",
                description = "Perform near real-time translation of speech/text between Hindi, Urdu, and English using Gemini 4 Live Translate.",
                parameters = mapOf(
                    "text" to Schema.string("Spoken text to translate"),
                    "source_language" to Schema.string("Source language: Hindi, Urdu, or English"),
                    "target_language" to Schema.string("Target language: Hindi, Urdu, or English")
                )
            ),
            GeminiToolSpec(
                name = "calendar_reminder_manage",
                description = "Manage calendar events and voice reminders cleanly.",
                parameters = mapOf(
                    "title" to Schema.string("Event or reminder title"),
                    "minutes_or_time" to Schema.string("Minutes from now (e.g. 30) or HH:mm")
                )
            ),
            GeminiToolSpec(
                name = "trip_log_maintenance",
                description = "Keep vehicle trip log and add or check vehicle oil/service maintenance reminders.",
                parameters = mapOf(
                    "action" to Schema.string("One of: report, add_reminder, check_due"),
                    "vehicle" to Schema.string("Vehicle name e.g. Bike or Car"),
                    "task" to Schema.string("Maintenance task e.g. Engine Oil Change"),
                    "interval_km" to Schema.string("Kilometers interval e.g. 1500")
                )
            ),
            GeminiToolSpec(
                name = "voice_notes_accounts",
                description = "Record voice notes and track daily income/expense accounts.",
                parameters = mapOf(
                    "mode" to Schema.string("One of: note, income, expense, summary"),
                    "title" to Schema.string("Note or entry title"),
                    "amount" to Schema.string("Numeric amount for income/expense"),
                    "details" to Schema.string("Transcript or details")
                )
            ),
            GeminiToolSpec(
                name = "get_live_weather",
                description = "Get live free weather forecast (temperature, humidity, wind, rain chance) for any city via Open-Meteo (no API key).",
                parameters = mapOf("city" to Schema.string("City name e.g. Lahore, Karachi, Islamabad, Delhi"))
            ),
            GeminiToolSpec(
                name = "get_free_news_headlines",
                description = "Fetch latest free public news headlines from Google News RSS in English, Urdu, or Hindi.",
                parameters = mapOf(
                    "topic" to Schema.string("Optional topic or keyword"),
                    "country" to Schema.string("2-letter country code e.g. PK, IN, US"),
                    "language" to Schema.string("en, ur, or hi")
                )
            ),
            GeminiToolSpec(
                name = "search_wikipedia_free",
                description = "Search free Wikipedia summary for factual knowledge in English, Urdu, or Hindi.",
                parameters = mapOf(
                    "query" to Schema.string("Topic or question keywords"),
                    "language" to Schema.string("en, ur, or hi")
                )
            ),
            GeminiToolSpec(
                name = "free_map_geocode_and_distance",
                description = "Find free OpenStreetMap coordinates or calculate real driving distance and ETA between two places via OSRM.",
                parameters = mapOf(
                    "origin" to Schema.string("Starting place or city"),
                    "destination" to Schema.string("Optional destination place or city for distance/ETA")
                )
            ),
            GeminiToolSpec(
                name = "convert_currency_free",
                description = "Convert money using free live exchange rates (supports PKR, INR, USD, SAR, AED, GBP, EUR).",
                parameters = mapOf(
                    "amount" to Schema.string("Numeric amount e.g. 100"),
                    "from" to Schema.string("3-letter source currency e.g. USD"),
                    "to" to Schema.string("3-letter target currency e.g. PKR")
                )
            ),
            GeminiToolSpec(
                name = "get_prayer_times_free",
                description = "Get free daily Islamic prayer timings (Fajr, Dhuhr, Asr, Maghrib, Isha) via Aladhan API.",
                parameters = mapOf(
                    "city" to Schema.string("City name e.g. Lahore"),
                    "country" to Schema.string("Country name e.g. Pakistan")
                )
            ),
            GeminiToolSpec(
                name = "lookup_dictionary_free",
                description = "Look up free English word definition, pronunciation, and example sentence.",
                parameters = mapOf("word" to Schema.string("English word to define"))
            ),
            GeminiToolSpec(
                name = "check_free_server_dns_uptime",
                description = "Run a free Cloudflare DNS-over-HTTPS and HTTPS uptime/latency check for a public domain (e.g. muhammad-azam.fly.dev).",
                parameters = mapOf("host_or_url" to Schema.string("Public domain or https:// URL"))
            ),
            GeminiToolSpec(
                name = "search_free_wikimedia_image",
                description = "Search free Creative Commons / public-domain reference images on Wikimedia Commons.",
                parameters = mapOf("query" to Schema.string("Subject to search for free images"))
            ),
            GeminiToolSpec(
                name = "security_guard_check",
                description = "Check owner voice lock, two-step login policy, injection guard, intrusion alerts, or auto lockdown status.",
                parameters = mapOf(
                    "action" to Schema.string("status, check_injection, or report_intrusion"),
                    "server_id" to Schema.string("Target server or login surface id"),
                    "input" to Schema.string("Optional input string to scan for injection")
                )
            ),
            GeminiToolSpec(
                name = "customer_finder_scan",
                description = "Record or report target groups, platforms, and communities for the live audio-video app (separate from the 6 creator agents).",
                parameters = mapOf(
                    "query" to Schema.string("Audience or community search topic"),
                    "platform" to Schema.string("Optional platform name such as Facebook, Telegram, WhatsApp, Discord")
                )
            ),
            GeminiToolSpec(
                name = "customer_dealing_handle",
                description = "Handle a lead inquiry strictly using sir's filled-in deal rules; escalates anything beyond the rules to sir before replying.",
                parameters = mapOf(
                    "customer" to Schema.string("Customer or lead display label"),
                    "message" to Schema.string("Customer question or deal request")
                )
            ),
            GeminiToolSpec(
                name = "room_voices_floor",
                description = "Report active speakers, turn queue, and overlapping Name + ID + Mic # callouts for rooms up to 50 users.",
                parameters = mapOf(
                    "room_id" to Schema.string("Room identifier"),
                    "speakers" to Schema.string("Optional note about active speakers or turn request")
                )
            ),
            GeminiToolSpec(
                name = "room_admin_manage",
                description = "Register a placeholder room ID/link or process a 24/7 multilingual room support/complaint ticket with Urdu owner translation.",
                parameters = mapOf(
                    "room_id_or_link" to Schema.string("Room ID or link"),
                    "language" to Schema.string("Urdu, English, Arabic, Chinese, or Filipino"),
                    "message" to Schema.string("User question or complaint message")
                )
            )
        )

        fun buildAllGeminiToolDeclarations(): List<FunctionDeclaration> =
            ALL_TOOL_SPECS.map { spec ->
                FunctionDeclaration(
                    name = spec.name,
                    description = spec.description,
                    parameters = spec.parameters
                )
            }

        fun declaredGeminiToolNames(): Set<String> =
            ALL_TOOL_SPECS.map { it.name }.toSet()
    }
}
