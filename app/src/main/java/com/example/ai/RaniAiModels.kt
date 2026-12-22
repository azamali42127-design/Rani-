package com.example.ai

import com.example.data.CompetitorEntity
import com.example.data.RaniLanguage
import com.example.data.ViralTopicEntity

enum class RaniActionType {
    NONE,
    CALL_PHONE,
    NAVIGATE_MAPS,
    OPEN_CAMERA,
    SEND_WHATSAPP,
    READ_WHATSAPP,
    SET_ALARM,
    SET_REMINDER,
    RUN_RESEARCHER_AGENT,
    RUN_COMPETITOR_AGENT,
    RUN_VIDEO_GENERATOR,
    SHOW_APPROVAL_AGENT,
    APPROVE_LATEST_VIDEO,
    TOGGLE_DRIVE_MODE,
    GOOGLE_SEARCH,
    OPEN_IMAGE_STUDIO,
    SAVE_MEMORY,
    RECALL_MEMORY,
    ADD_NOTE_CHECKLIST,
    DEVICE_CONTROL,
    SMART_HOME_CONTROL,
    OPEN_DOCS_COACH,
    START_AUTOMATION,
    CHECK_SYSTEM_HEALTH,
    EXTRACT_MEMORIES,
    RUN_CREATOR_PIPELINE,
    RUN_MOBILE_ROUTINE,
    RUN_SELF_RECOVERY,
    START_DRIVING_TRIP,
    STOP_DRIVING_TRIP,
    LOG_DRIVING_EXPENSE,
    GET_DRIVING_REPORT,
    AGENT_MANAGER_ACTION,
    TOOL_CALLING_ACTION,
    MASTER_CONTROL_ACTION
}

enum class DocumentAnalysisMode(val label: String) {
    SUMMARIZE("Summarize"),
    TRANSLATE("Translate"),
    COACH("Step-by-Step Coach"),
    ASK_QA("Ask Q&A")
}

data class DocumentCoachStep(
    val stepNumber: Int,
    val title: String,
    val instruction: String,
    val isDone: Boolean = false
)

data class DocumentAnalysisResult(
    val fileName: String,
    val mode: DocumentAnalysisMode,
    val summaryOrAnswer: String,
    val translatedText: String = "",
    val steps: List<DocumentCoachStep> = emptyList()
)

data class VoiceIntentResult(
    val spokenReply: String,
    val actionType: RaniActionType,
    val actionTarget: String = "",
    val actionDetail: String = "",
    val userTranscript: String = "",
    val detectedLanguage: RaniLanguage? = null
)

data class VideoScene(
    val timestamp: String,
    val spokenHindiLine: String,
    val avatarAction: String,
    val visualOverlay: String
)

data class GeneratedVideoBlueprint(
    val title: String,
    val durationSeconds: Int,
    val avatarOutfitAndMood: String,
    val scenes: List<VideoScene>,
    val fullHindiScript: String
)

data class VideoEditBlueprint(
    val musicTrackMood: String,
    val bpm: Int,
    val sfxPlan: String,
    val timedHindiCaptions: String,
    val aspectRatio: String
)

data class UploadSeoBlueprint(
    val youtubeTitle: String,
    val instagramCaption: String,
    val hashtags: String,
    val bestPostTime: String,
    val whatsappTeaser: String
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data class Loading(val labelHindi: String) : AiUiState
    data class Success(val message: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class CompetitorReportItem(
    val competitorName: String,
    val topFormat: String,
    val contentGap: String,
    val todayCounterMove: String
)

data class ResearchAgentResult(
    val niche: String,
    val topics: List<ViralTopicEntity>
)

data class CompetitorAgentResult(
    val items: List<CompetitorReportItem>,
    val updatedEntities: List<CompetitorEntity>
)

data class SearchSource(
    val title: String,
    val uri: String,
    val domain: String = ""
)

data class LiveSearchResult(
    val query: String,
    val answerText: String,
    val sources: List<SearchSource> = emptyList(),
    val webSearchQueries: List<String> = emptyList(),
    val detectedLanguage: RaniLanguage? = null
)

enum class StudioAspectRatio(val label: String) {
    SQUARE("1:1 Square"),
    PORTRAIT("9:16 Portrait"),
    LANDSCAPE("16:9 Wide")
}

enum class StudioImageModelChoice(val label: String, val modelId: String) {
    POLLINATIONS_FREE("Pollinations Free", "pollinations_free"),
    AI_HORDE_FREE("AI Horde Free", "ai_horde_free")
}

enum class StudioResolutionTier(val label: String, val targetLongEdgePx: Int) {
    RES_1K("1K", 1024),
    RES_2K("2K", 2048),
    RES_4K("4K", 4096),
    RES_8K("8K Ultra", 7680)
}

enum class StudioEditMode(val label: String) {
    STANDARD("Create / Edit"),
    ISOLATE_OBJECT("Isolate Object"),
    REMOVE_BG("Remove BG"),
    STYLE_MATCH("Style Match"),
    UPSCALE_8K("8K Upscale")
}

enum class ImageLayerRole(val label: String) {
    BACKGROUND("Background"),
    SUBJECT("Subject"),
    STYLE_OVERLAY("Style Overlay"),
    COMPOSITE("Generated")
}

data class EditableImageLayer(
    val id: String,
    val name: String,
    val role: ImageLayerRole,
    val bitmap: android.graphics.Bitmap,
    val visible: Boolean = true,
    val opacity: Float = 1f
)

data class InlineGeneratedImageOverlay(
    val id: String,
    val prompt: String,
    val englishPrompt: String? = null,
    val providerLabel: String? = null,
    val bitmap: android.graphics.Bitmap? = null,
    val filePath: String? = null,
    val isLoading: Boolean = false,
    val statusText: String = "",
    val errorMessage: String? = null
)

object LiveMicContinuityPolicy {
    fun shouldKeepStreaming(
        hasMicPermission: Boolean,
        quotaBlocked: Boolean,
        manualStopped: Boolean,
        isLiveCallActive: Boolean,
        driveModeEnabled: Boolean,
        alwaysListeningEnabled: Boolean,
        isAppInForeground: Boolean
    ): Boolean {
        if (!hasMicPermission || quotaBlocked || manualStopped) return false
        if (isLiveCallActive || driveModeEnabled) return true
        return alwaysListeningEnabled && isAppInForeground
    }
}

