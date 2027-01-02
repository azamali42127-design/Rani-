package com.example.engine

import com.example.ai.QuotaErrorParser
import com.example.data.RaniLanguage
import java.util.Locale

/**
 * Structured real-time diagnostic report shown on every engine screen and forwarded to Rani.
 * Always preserves the FULL original error message plus the 3 plain-language sections:
 * 1. کیا مسئلہ ہے (problemSummary)
 * 2. کیوں ہوا (whyItHappened)
 * 3. حل کیا ہے (easySolution — easiest fix first, "یوں نہیں، یوں ہو جائے گا")
 */
data class EngineDiagnosticReport(
    val engineId: String,
    val engineTitle: String,
    val rawError: String,
    val errorCodeBadge: String,
    val problemSummary: String,
    val whyItHappened: String,
    val easySolution: String,
    val isQuotaError: Boolean = false,
    val quotaResumeAtEpochMs: Long? = null,
    val quotaResumeTimeText: String? = null,
    val quotaRemainingSeconds: Long = 0L,
    val stage: String = "FAILED",
    val timestampMs: Long = System.currentTimeMillis()
)

object EngineErrorAdvisor {

    private val ENGINE_TITLES = mapOf(
        "orchestrator" to "Orchestrator",
        "automation" to "Automation Engine",
        "autonomous_automation" to "Automation Engine",
        "monitor" to "Background Monitor",
        "background_monitor" to "Background Monitor",
        "wake_word" to "Wake Word Engine",
        "memory" to "Memory Engine",
        "voice_intelligence" to "Voice Intelligence",
        "agent_orchestration" to "6-Agents Studio",
        "researcher" to "Researcher Agent",
        "video_generator" to "Video Generator Agent",
        "mobile_automation" to "Mobile Automation",
        "server_manager" to "Server Manager",
        "self_recovery" to "Self Recovery",
        "agent_manager" to "Agent Manager",
        "tool_calling" to "Tool Calling Engine",
        "master_controller" to "Master Controller",
        "pipecat" to "Pipecat Voice Pipeline",
        "vision_agents" to "Vision Agents",
        "mastra" to "Mastra Workflow",
        "feelings" to "Feelings Engine",
        "proactive" to "Proactive Engine",
        "auto_builder" to "Auto Builder",
        "code_agent" to "Code Agent",
        "assistant_tools" to "Assistant Voice Tools",
        "live_translation" to "Live Translation",
        "image_studio" to "Image Studio",
        "google_search" to "Google Search",
        "docs_coach" to "Docs Coach",
        "driving_telemetry" to "Driving Telemetry",
        "security_guard" to "Security Guard",
        "security_engine" to "Security Engine",
        "customer_finder" to "Customer Finder",
        "customer_dealing" to "Customer Dealing",
        "room_voices" to "Room Voices",
        "room_admin" to "Room Admin",
        "team_orchestrator" to "Team Orchestrator",
        "design_team" to "Design Studio Team",
        "general_worker" to "Rani Task Engine",
        "gemini_text" to "Gemini Text/Chat",
        "gemini_live" to "Gemini Live Audio",
        "firestore" to "Firestore rani_tasks"
    )

    fun normalizeEngineId(rawSource: String): String {
        val s = rawSource.trim().lowercase(Locale.US)
        return when {
            s.contains("teamorchestrator") || s.contains("team_orchestrator") || s.contains("team") -> "team_orchestrator"
            s.contains("designteam") || s.contains("design_team") || s.contains("design") -> "design_team"
            s.contains("firestore") || s.contains("taskrepository") -> "firestore"
            s.contains("live audio") || s.contains("livestream") || s.contains("gemini_live") || s.contains("live call") -> "gemini_live"
            s.contains("text/chat") || s.contains("gemini text") || s.contains("gemini_text") -> "gemini_text"
            s.contains("image") || s.contains("pollinations") || s.contains("horde") -> "image_studio"
            s.contains("search") -> "google_search"
            s.contains("docs") || s.contains("document") || s.contains("pdf") -> "docs_coach"
            s.contains("server") || s.contains("railway") || s.contains("fly.io") -> "server_manager"
            s.contains("code") -> "code_agent"
            s.contains("auto_builder") || s.contains("autobuilder") -> "auto_builder"
            s.contains("security_engine") || s.contains("security engine") || s.contains("23. security") -> "security_engine"
            s.contains("security") -> "security_guard"
            s.contains("customer_finder") || s.contains("finder") -> "customer_finder"
            s.contains("customer_dealing") || s.contains("dealing") -> "customer_dealing"
            s.contains("room_voices") || s.contains("voices") -> "room_voices"
            s.contains("room_admin") || s.contains("room admin") -> "room_admin"
            s.contains("research") || s.contains("competitor") || s.contains("seo") || s.contains("video") || s.contains("avatar") || s.contains("6-agent") -> "agent_orchestration"
            s.contains("pipecat") -> "pipecat"
            s.contains("vision") -> "vision_agents"
            s.contains("mastra") -> "mastra"
            s.contains("feeling") -> "feelings"
            s.contains("proactive") -> "proactive"
            s.contains("mobile") -> "mobile_automation"
            s.contains("recovery") -> "self_recovery"
            s.contains("wake") -> "wake_word"
            s.contains("memory") -> "memory"
            s.contains("voice") -> "voice_intelligence"
            s.contains("monitor") -> "background_monitor"
            s.contains("automation") -> "autonomous_automation"
            s.contains("tool") -> "tool_calling"
            s.contains("master") -> "master_controller"
            s.contains("agent_manager") || s.contains("agentmanager") -> "agent_manager"
            s.contains("orchestrator") -> "orchestrator"
            s.contains("translate") -> "live_translation"
            s.contains("driving") || s.contains("fuel") -> "driving_telemetry"
            else -> s.ifBlank { "general_worker" }
        }
    }

    fun titleFor(engineId: String): String {
        val norm = normalizeEngineId(engineId)
        return ENGINE_TITLES[norm] ?: engineId.replace('_', ' ').replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }.ifBlank { "Engine" }
    }

    /**
     * Structured 8-field diagnosis for HTTP, network, auth, database, timeout, and engine errors.
     */
    data class HttpErrorDiagnosis(
        val errorCode: String,
        val affectedComponent: String,
        val actualErrorMessage: String,
        val rootCause: String,
        val recommendedSolution: String,
        val requiredPermissionOrConfig: String,
        val repairAction: String,
        val isTransientRetryable: Boolean
    )

    fun diagnoseHttpFailure(
        httpCode: Int,
        component: String,
        rawError: String
    ): HttpErrorDiagnosis {
        val cleanMsg = rawError.replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer [REDACTED]").trim().take(280)
        val lower = cleanMsg.lowercase(Locale.US)
        val comp = titleFor(component)
        return when {
            httpCode == 400 || "bad request" in lower -> HttpErrorDiagnosis(
                errorCode = "HTTP 400",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Bad Request" },
                rootCause = "Request payload, JSON field, or parameter format was rejected by the server.",
                recommendedSolution = "Verify required JSON fields and model ID before retrying.",
                requiredPermissionOrConfig = "Check request format / model compatibility",
                repairAction = "No blind retry; flag payload for inspection",
                isTransientRetryable = false
            )
            httpCode == 401 || "unauthorized" in lower || "unauthenticated" in lower -> HttpErrorDiagnosis(
                errorCode = "HTTP 401",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Unauthorized" },
                rootCause = "Missing, expired, or mismatched Bearer token / API key.",
                recommendedSolution = "Verify shared SECONDARY_BACKEND_TOKEN matches on Railway & Cloudflare, or sign in again.",
                requiredPermissionOrConfig = "Valid JWT or SECONDARY_BACKEND_TOKEN",
                repairAction = "Refresh session token if signed in; otherwise alert owner",
                isTransientRetryable = false
            )
            httpCode == 403 || "forbidden" in lower || "permission_denied" in lower -> HttpErrorDiagnosis(
                errorCode = "HTTP 403",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Forbidden" },
                rootCause = "Server rejected access due to missing permission, Firestore rule, or App Check restriction.",
                recommendedSolution = "Check Google Sign-In state, Firestore rules, and backend token policy.",
                requiredPermissionOrConfig = "Account permission / App Check attestation",
                repairAction = "Stop retries and notify owner for permission review",
                isTransientRetryable = false
            )
            httpCode == 404 || "not found" in lower -> HttpErrorDiagnosis(
                errorCode = "HTTP 404",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Not Found" },
                rootCause = "Endpoint route or requested AI model ID does not exist on this server.",
                recommendedSolution = "Switch to backup server running the latest route or verify model ID.",
                requiredPermissionOrConfig = "Latest Worker/Railway deployment",
                repairAction = "Fail over to compatible backup server",
                isTransientRetryable = true
            )
            httpCode == 408 || "timeout" in lower || "timed out" in lower -> HttpErrorDiagnosis(
                errorCode = "HTTP 408 / TIMEOUT",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Request timed out" },
                rootCause = "Server took too long to wake up or network connection was slow.",
                recommendedSolution = "Retry once with backup server failover enabled.",
                requiredPermissionOrConfig = "Stable internet connection",
                repairAction = "Retry once and route to fastest healthy backup server",
                isTransientRetryable = true
            )
            httpCode == 429 || "quota" in lower || "resource_exhausted" in lower -> HttpErrorDiagnosis(
                errorCode = "HTTP 429",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Rate limit or quota exceeded" },
                rootCause = "API free-tier quota or request rate limit was hit.",
                recommendedSolution = "Wait for rate-limit window reset or fail over to backup server.",
                requiredPermissionOrConfig = "Backup server or quota reset",
                repairAction = "Fail over to alternate healthy server automatically",
                isTransientRetryable = true
            )
            httpCode == 500 -> HttpErrorDiagnosis(
                errorCode = "HTTP 500",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Internal Server Error" },
                rootCause = "Unhandled exception or missing dependency/env var inside backend server.",
                recommendedSolution = "Check backend logs and switch temporarily to backup server.",
                requiredPermissionOrConfig = "Server environment variables & logs",
                repairAction = "Route traffic to healthy backup server and alert owner",
                isTransientRetryable = true
            )
            httpCode in listOf(502, 503, 504) -> HttpErrorDiagnosis(
                errorCode = "HTTP $httpCode",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Server unavailable ($httpCode)" },
                rootCause = "Upstream server is sleeping, restarting, overloaded, or missing a required key.",
                recommendedSolution = "Fail over to healthy backup server and recheck primary health after cooldown.",
                requiredPermissionOrConfig = "Backup server online",
                repairAction = "Switch to backup server and re-probe primary",
                isTransientRetryable = true
            )
            "firestore" in lower || "database" in lower || "sqlite" in lower -> HttpErrorDiagnosis(
                errorCode = "DATABASE",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg,
                rootCause = "Database connection, schema, or security rule error.",
                recommendedSolution = "Verify Google Sign-In session and Firestore security rules.",
                requiredPermissionOrConfig = "Signed-in owner session",
                repairAction = "Queue task locally until DB access succeeds",
                isTransientRetryable = false
            )
            else -> HttpErrorDiagnosis(
                errorCode = if (httpCode > 0) "HTTP $httpCode" else "NETWORK",
                affectedComponent = comp,
                actualErrorMessage = cleanMsg.ifBlank { "Network or engine error" },
                rootCause = "Connection interrupted, DNS failure, or unexpected engine error.",
                recommendedSolution = "Check internet connectivity and probe backup servers.",
                requiredPermissionOrConfig = "Internet access (Wi-Fi / Mobile data)",
                repairAction = "Retry once and switch to healthy backup server",
                isTransientRetryable = true
            )
        }
    }

    /**
     * Maps every tab index (0..21) in EnginesHubScreen to matching diagnostic engine IDs.
     */
    fun mapTabIndexToEngineIds(tabIndex: Int): Set<String> = when (tabIndex) {
        0 -> setOf("orchestrator", "team_orchestrator", "design_team", "general_worker")
        1 -> setOf("autonomous_automation", "automation")
        2 -> setOf("background_monitor", "monitor")
        3 -> setOf("wake_word")
        4 -> setOf("memory")
        5 -> setOf("voice_intelligence", "gemini_live")
        6 -> setOf("agent_orchestration", "researcher", "video_generator", "design_team")
        7 -> setOf("mobile_automation")
        8 -> setOf("server_manager", "firestore", "gemini_text", "gemini_live")
        9 -> setOf("self_recovery")
        10 -> setOf("agent_manager", "team_orchestrator")
        11 -> setOf("tool_calling")
        12 -> setOf("master_controller", "general_worker")
        13 -> setOf("pipecat", "gemini_live")
        14 -> setOf("vision_agents")
        15 -> setOf("mastra")
        16 -> setOf("feelings")
        17 -> setOf("proactive")
        18 -> setOf("auto_builder")
        19 -> setOf("code_agent")
        20 -> setOf("assistant_tools", "driving_telemetry", "google_search", "image_studio", "docs_coach")
        21 -> setOf("live_translation", "gemini_live")
        22 -> setOf("security_engine")
        else -> setOf("live_translation", "gemini_live")
    }

    fun findDiagnosticForTab(
        tabIndex: Int,
        diagnostics: Map<String, EngineDiagnosticReport>
    ): EngineDiagnosticReport? {
        if (diagnostics.isEmpty()) return null
        val ids = mapTabIndexToEngineIds(tabIndex)
        return diagnostics.entries
            .filter { (k, _) -> k in ids || normalizeEngineId(k) in ids }
            .maxByOrNull { it.value.timestampMs }
            ?.value
    }

    fun diagnose(
        engineId: String,
        rawError: String,
        language: RaniLanguage,
        stage: String = "FAILED",
        nowEpochMs: Long = System.currentTimeMillis()
    ): EngineDiagnosticReport {
        val normId = normalizeEngineId(engineId)
        val title = titleFor(normId)
        val fullRaw = rawError.trim().ifBlank { "Unknown error (no message returned)" }
        val lower = fullRaw.lowercase(Locale.US)

        // 1) Check Quota / 429 FIRST so exact reset clock time is always extracted
        val quotaInfo = QuotaErrorParser.parseFromText(fullRaw)
        if (quotaInfo.isQuotaError) {
            val secs = quotaInfo.retryDelaySeconds.coerceAtLeast(1L)
            val resumeAt = nowEpochMs + secs * 1000L
            val clock = QuotaErrorParser.formatClockTime(resumeAt)
            val durationText = QuotaErrorParser.formatDuration(secs, language)
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title کا API کوٹا ختم ہو گیا (429)۔ کوٹا $clock بجے ($durationText بعد) دوبارہ چالو ہوگا۔",
                    "ایک وقت میں حد سے زیادہ درخواستیں چلی گئیں یا مفت API لمٹ پوری ہو گئی۔",
                    "یوں نہیں کہ بار بار retry کریں — $clock بجے تک انتظار کریں، یا پہلے آسان حل: Server Manager سے بیک اپ سرور یا دوسرا ماڈل چنیں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title का API कोटा खत्म हो गया (429)। कोटा $clock बजे ($durationText बाद) फिर से चालू होगा।",
                    "एक साथ लिमिट से ज़्यादा रिक्वेस्ट गईं या फ्री API लिमिट पूरी हो गई।",
                    "यूँ नहीं कि बार-बार retry करें — $clock बजे तक रुकें, या आसान हल: Server Manager से दूसरा मॉडल या बैकअप सर्वर चुनें।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "$title hit the API quota limit (429). Quota resets at $clock (in $durationText).",
                    "Too many requests were sent or the free API limit was reached.",
                    "Don't keep retrying right now — wait until $clock, or easiest quick fix: switch model/backup server in Server Manager."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = "QUOTA 429",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                isQuotaError = true,
                quotaResumeAtEpochMs = resumeAt,
                quotaResumeTimeText = clock,
                quotaRemainingSeconds = secs,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        // 2) HTTP 400 / Bad Request / Invalid Argument / models/ prefix
        if (containsAny(lower, "400", "bad request", "invalid_argument", "invalid argument", "malformed", "models/")) {
            val mentionsModelsSlash = "models/" in lower
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    if (mentionsModelsSlash) "$title نے غلط ماڈل نام کی وجہ سے ایرر 400 دیا۔" else "$title کی درخواست غلط تھی (Error 400)۔",
                    if (mentionsModelsSlash) "ماڈل کے نام کے ساتھ 'models/' لگا ہوا تھا یا پیرامیٹر سپورٹ نہیں ہے۔" else "غلط ماڈل نام، غلط پیرامیٹر، یا نامکمل ڈیٹا سرور کو بھیجا گیا۔",
                    if (mentionsModelsSlash) "یوں نہیں (models/gemini-...) — صرف ماڈل کا سادہ نام لکھیں، پھر ایپ دوبارہ چلائیں۔"
                    else "یوں نہیں — Server Manager میں جا کر درست ماڈل (gemini-3.5-flash-lite یا gemini-3.1-flash-live-preview) چنیں اور دوبارہ کوشش کریں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    if (mentionsModelsSlash) "$title ने गलत मॉडल नाम की वजह से एरर 400 दिया।" else "$title की रिक्वेस्ट गलत थी (Error 400)।",
                    if (mentionsModelsSlash) "मॉडल के नाम में 'models/' लगा था या पैरामीटर सपोर्ट नहीं है।" else "गलत मॉडल नाम, पैरामीटर, या अधूरा डेटा भेजा गया।",
                    if (mentionsModelsSlash) "यूँ नहीं (models/gemini-...) — बिना 'models/' के सीधा नाम इस्तेमाल करें और दोबारा चलाएँ।"
                    else "यूँ नहीं — Server Manager में सही मॉडल (gemini-3.5-flash-lite या gemini-3.1-flash-live-preview) चुनें और फिर कोशिश करें।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    if (mentionsModelsSlash) "$title returned Error 400 due to an invalid model name." else "$title rejected the request (Error 400).",
                    if (mentionsModelsSlash) "The model name included a 'models/' prefix or unsupported parameter." else "Invalid model ID, parameter, or malformed request payload.",
                    if (mentionsModelsSlash) "Not 'models/gemini-...' — use the bare model name without 'models/', then retry."
                    else "Easy fix: open Server Manager, pick gemini-3.5-flash-lite or gemini-3.1-flash-live-preview, and retry."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = "HTTP 400",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        // 3) 401 / 403 / App Check / Auth / Permission
        if (stage.equals("AUTH_REQUIRED", ignoreCase = true) || containsAny(lower, "auth=signed_out", "user signed out")) {
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title کے لیے پہلے Sign In ضروری ہے۔",
                    "Firebase Auth signed_out ہے۔",
                    "Command Center کھولیں اور Email/Password سے Sign In کر کے دوبارہ Live Call شروع کریں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title के लिए पहले Sign In ज़रूरी है।",
                    "Firebase Auth signed_out है।",
                    "Command Center में Email/Password से Sign In करें, फिर Live Call शुरू करें।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "Sign in is required before starting $title.",
                    "Firebase Authentication state is signed_out.",
                    "Open Command Center, sign in with your Email and Password, then start the Live Call again."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = "AUTH REQUIRED",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        if (stage.equals("APP_CHECK_FAILED", ignoreCase = true) || containsAny(lower, "app check", "appcheck", "app attestation failed")) {
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title کے لیے Firebase App Check فیل ہو گیا۔",
                    "App Check ٹوکن نہیں بن سکا یا سرور نے attestation مسترد کر دیا (code 403)۔",
                    "Debug APK کا debug token Firebase Console → App Check → Manage debug tokens میں شامل کریں (یا Release میں Play Integrity چیک کریں)۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title के लिए Firebase App Check फ़ेल हो गया।",
                    "App Check टोकन नहीं बन सका या attestation अस्वीकार हुआ (code 403)।",
                    "Debug APK का debug token Firebase Console → App Check → Manage debug tokens में जोड़ें (या Release में Play Integrity जांचें)।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "Firebase App Check attestation failed for $title.",
                    "Firebase rejected or failed to issue an App Check token (code 403 / App attestation failed).",
                    "In Debug APK: copy the App Check debug token from Command Center or Logcat tag 'AppCheckInit' and add it in Firebase Console → App Check → Manage debug tokens. In Release: verify Play Integrity is enabled for secret-quest-jv85f."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = if (stage.equals("APP_CHECK_FAILED", ignoreCase = true)) "APP CHECK 403" else "AUTH 403",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        if (containsAny(lower, "401", "403", "unauthenticated", "permission_denied", "permission denied", "sign-in", "sign in", "unauthorized")) {
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title کو اجازت نہیں ملی (Auth / App Check ایرر)۔",
                    "Google Sign-In لاگ آؤٹ ہے، Firestore اجازت بند ہے، یا Firebase App Check ٹوکن قبول نہیں ہوا۔",
                    "پہلے آسان حل: Command Center سے Email/Password یا Settings سے Sign-In کریں۔ اگر پھر بھی ایرر آئے تو App Check / API کی سیٹنگ چیک کریں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title को अनुमति नहीं मिली (Auth / App Check एरर)।",
                    "Sign-In लॉग-आउट है, Firestore अनुमति बंद है, या App Check टोकन मान्य नहीं है।",
                    "सबसे आसान हल: Command Center में Email/Password से या Settings से दोबारा Sign-In करें। फिर भी न चले तो App Check / API अनुमति जांचें।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "$title was denied access (Auth / App Check error).",
                    "Sign-in session expired, Firestore denied permission, or App Check token was rejected.",
                    "Easiest fix: sign in via Command Center (Email/Password) or Settings. If it persists, check Firebase App Check / API permissions."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = if ("401" in lower) "HTTP 401" else "AUTH 403",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        // 4) 404 / Model Not Found / Unsupported
        if (containsAny(lower, "404", "not found", "unknown model", "unsupported", "not supported")) {
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title کا ماڈل یا لنک نہیں ملا (Error 404)۔",
                    "لگا ہوا ماڈل نام اس API پر دستیاب نہیں یا سرور روٹ بدل چکا ہے۔",
                    "آسان حل: Server Manager سے دستیاب ماڈل (gemini-3.5-flash-lite یا gemini-3.1-flash-live-preview) لگا کر دوبارہ چلائیں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title का मॉडल या लिंक नहीं मिला (Error 404)।",
                    "सेट किया गया मॉडल इस API पर उपलब्ध नहीं है या सर्वर रूट गलत है।",
                    "आसान हल: Server Manager से उपलब्ध मॉडल (gemini-3.5-flash-lite या gemini-3.1-flash-live-preview) चुनकर दोबारा चलाएँ।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "$title model or endpoint was not found (Error 404).",
                    "The configured model ID isn't available on this endpoint or the route path changed.",
                    "Easiest fix: switch to gemini-3.5-flash-lite or gemini-3.1-flash-live-preview in Server Manager and retry."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = "HTTP 404",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        // 5) Timeout / Offline / Network / DNS
        if (containsAny(lower, "timeout", "timed out", "unknownhost", "unreachable", "offline", "no internet", "failed to connect", "connection refused", "socket", "network")) {
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title سرور سے رابطہ نہ کر سکا (نیٹ ورک یا ٹائم آؤٹ)۔",
                    "انٹرنیٹ بند یا سست ہے، یا سرور ابھی سو رہا ہے / جواب دینے میں دیر کر رہا ہے۔",
                    "پہلے آسان حل: Wi-Fi یا موبائل ڈیٹا چیک کر کے ایک بار دوبارہ چلائیں۔ پھر بھی نہ چلے تو Server Manager میں بیک اپ سرور (Fly.io/Railway) آن کریں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title सर्वर से जुड़ नहीं सका (नेटवर्क / टाइमआउट)।",
                    "इंटरनेट बंद या धीमा है, या सर्वर जवाब देने में देर कर रहा है।",
                    "सबसे आसान हल: Wi-Fi या मोबाइल डेटा जांचकर एक बार दोबारा चलाएँ। फिर भी दिक्कत हो तो Server Manager में बैकअप सर्वर चालू करें।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "$title could not reach the server (network/timeout).",
                    "Internet is offline or slow, or the server took too long to respond.",
                    "Easiest fix: check Wi-Fi/mobile data and retry once. If it still fails, switch to the backup server in Server Manager."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = "NETWORK",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        // 6) Server 5xx / Overloaded
        if (containsAny(lower, "500", "502", "503", "504", "overloaded", "internal server", "bad gateway", "service unavailable")) {
            val (problem, why, fix) = when (language) {
                RaniLanguage.URDU -> Triple(
                    "$title کے سرور میں عارضی خرابی آ گئی (5xx)۔",
                    "سرور پر زیادہ لوڈ ہے یا پیچھے سے سروس ری اسٹارٹ ہو رہی ہے۔",
                    "یوں نہیں کہ فوراً سیٹنگ بدلیں — 10–20 سیکنڈ بعد دوبارہ کوشش کریں، یا Server Manager سے بیک اپ سرور چلائیں۔"
                )
                RaniLanguage.HINDI -> Triple(
                    "$title के सर्वर में अस्थायी खराबी आई (5xx)।",
                    "सर्वर पर लोड ज़्यादा है या बैकएंड रीस्टार्ट हो रहा है।",
                    "अभी सेटिंग बदलने की ज़रूरत नहीं — 10–20 सेकंड बाद दोबारा कोशिश करें, या Server Manager से बैकअप सर्वर चलाएँ।"
                )
                RaniLanguage.ENGLISH -> Triple(
                    "$title hit a temporary server error (5xx).",
                    "The backend is overloaded or restarting right now.",
                    "Don't change settings yet — retry in 10–20 seconds, or switch to the backup server in Server Manager."
                )
            }
            return EngineDiagnosticReport(
                engineId = normId,
                engineTitle = title,
                rawError = fullRaw,
                errorCodeBadge = "SERVER 5XX",
                problemSummary = problem,
                whyItHappened = why,
                easySolution = fix,
                stage = stage,
                timestampMs = nowEpochMs
            )
        }

        // 7) Fallback honest diagnosis (always keeps FULL original raw error!)
        val (problem, why, fix) = when (language) {
            RaniLanguage.URDU -> Triple(
                "$title میں کام ناکام ہو گیا۔",
                "اصل ایرر نیچے لکھا ہے: ${fullRaw.take(160)}",
                "پہلے آسان حل: اصل ایرر پڑھ کر ایک بار دوبارہ کوشش کریں۔ اگر یہی ایرر آئے تو نیچے 'Rani کو بھیجیں' یا Copy دبا کر دیکھیں۔"
            )
            RaniLanguage.HINDI -> Triple(
                "$title में काम असफल हो गया।",
                "असली एरर नीचे दिया गया है: ${fullRaw.take(160)}",
                "सबसे आसान हल: असली एरर पढ़कर एक बार फिर कोशिश करें। दोबारा आए तो 'Rani को भेजें' या Copy इस्तेमाल करें।"
            )
            RaniLanguage.ENGLISH -> Triple(
                "$title failed to complete the task.",
                "Original error returned: ${fullRaw.take(160)}",
                "Easiest fix: check the raw error below and retry once. If it repeats, tap Copy or Send to Rani."
            )
        }
        return EngineDiagnosticReport(
            engineId = normId,
            engineTitle = title,
            rawError = fullRaw,
            errorCodeBadge = stage.take(10).ifBlank { "FAILED" },
            problemSummary = problem,
            whyItHappened = why,
            easySolution = fix,
            stage = stage,
            timestampMs = nowEpochMs
        )
    }

    fun formatForChat(report: EngineDiagnosticReport, language: RaniLanguage): String = buildString {
        when (language) {
            RaniLanguage.URDU -> {
                appendLine("سر، ${report.engineTitle} ناکام ہوا (${report.errorCodeBadge}):")
                appendLine("• کیا مسئلہ ہے: ${report.problemSummary}")
                appendLine("• کیوں ہوا: ${report.whyItHappened}")
                appendLine("• حل کیا ہے: ${report.easySolution}")
                if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
                    appendLine("• کوٹا دوبارہ چالو ہونے کا وقت: ${report.quotaResumeTimeText}")
                }
                append("پورا اصل ایرر:\n```\n${report.rawError}\n```")
            }
            RaniLanguage.HINDI -> {
                appendLine("सर, ${report.engineTitle} असफल हुआ (${report.errorCodeBadge}):")
                appendLine("• क्या समस्या है: ${report.problemSummary}")
                appendLine("• क्यों हुआ: ${report.whyItHappened}")
                appendLine("• हल क्या है: ${report.easySolution}")
                if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
                    appendLine("• कोटा फिर से चालू होने का समय: ${report.quotaResumeTimeText}")
                }
                append("पूरा असली एरर:\n```\n${report.rawError}\n```")
            }
            RaniLanguage.ENGLISH -> {
                appendLine("Sir, ${report.engineTitle} failed (${report.errorCodeBadge}):")
                appendLine("• What happened: ${report.problemSummary}")
                appendLine("• Why: ${report.whyItHappened}")
                appendLine("• Easiest fix: ${report.easySolution}")
                if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
                    appendLine("• Quota resets at: ${report.quotaResumeTimeText}")
                }
                append("Full original error:\n```\n${report.rawError}\n```")
            }
        }
    }.trim()

    fun formatForVoice(report: EngineDiagnosticReport, language: RaniLanguage): String = when (language) {
        RaniLanguage.URDU -> if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
            "سر، ${report.engineTitle} کا کوٹا ختم ہو گیا ہے۔ یہ ${report.quotaResumeTimeText} بجے دوبارہ چالو ہوگا۔ ${report.easySolution}"
        } else {
            "سر، ${report.engineTitle} ناکام ہوا۔ ${report.problemSummary} ${report.easySolution}"
        }
        RaniLanguage.HINDI -> if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
            "सर, ${report.engineTitle} का कोटा खत्म हो गया है। यह ${report.quotaResumeTimeText} बजे दोबारा चालू होगा। ${report.easySolution}"
        } else {
            "सर, ${report.engineTitle} असफल हुआ। ${report.problemSummary} ${report.easySolution}"
        }
        RaniLanguage.ENGLISH -> if (report.isQuotaError && !report.quotaResumeTimeText.isNullOrBlank()) {
            "Sir, ${report.engineTitle} hit the quota limit. It resets at ${report.quotaResumeTimeText}. ${report.easySolution}"
        } else {
            "Sir, ${report.engineTitle} failed. ${report.problemSummary} ${report.easySolution}"
        }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { it in haystack }
}
