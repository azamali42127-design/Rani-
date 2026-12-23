package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class DesignAgentCard(
    val id: String,
    val agentId: String,
    val agentName: String,
    val urduLabel: String,
    val category: String,
    val title: String,
    val summary: String,
    val assetPrompt: String,
    val specJson: String,
    val copyText: String,
    val mode: String = "adk_blueprint"
)

data class DesignTeamState(
    val isRunning: Boolean = false,
    val lastPrompt: String = "",
    val frameworkUsed: String = "google_adk",
    val coreModel: String = "models/gemini-3.5-flash-lite",
    val usedFailover: Boolean = false,
    val switchoverNote: String = "",
    val errorNote: String = "",
    val cards: List<DesignAgentCard> = emptyList(),
    val agentsWoken: List<String> = emptyList(),
    val allSleepingAfter: Boolean = true,
    val updatedAtMs: Long = 0L
)

/**
 * Coordinates the 4 specialized Design Agents (Designer, Gift, Frame, Entry)
 * inside the Google ADK / LangGraph / CrewAI team on Android + Backend servers.
 * Wakes only the needed agents, runs them in parallel, surfaces copy-ready cards,
 * and puts all agents back to sleep right after finishing.
 */
class DesignTeamEngine {

    private val _state = MutableStateFlow(DesignTeamState())
    val state: StateFlow<DesignTeamState> = _state.asStateFlow()

    val agentIds = listOf("designer_agent", "gift_agent", "frame_agent", "entry_agent")

    fun isDesignTaskPrompt(prompt: String): Boolean {
        val q = prompt.lowercase()
        val keywords = listOf(
            "gift", "frame", "avatar border", "profile frame", "entry effect",
            "entry animation", "entrance", "design kit", "design", "room gift",
            "room entry", "گفٹ", "فریم", "انٹری", "بارڈر", "ڈیزائن", "تحفہ", "اینیمیشن"
        )
        return keywords.any { it in q }
    }

    fun detectRequestedAgents(prompt: String): List<String> {
        val q = prompt.lowercase()
        if (listOf("all", "full kit", "complete", "bundle", "pack", "sab", "charon", "4 design", "سب", "چاروں").any { it in q }) {
            return agentIds
        }
        val matched = mutableListOf<String>()
        if (listOf("image", "photo", "poster", "banner", "thumbnail", "logo", "background", "design", "تصویر", "پوسٹر", "ڈیزائن").any { it in q }) {
            matched += "designer_agent"
        }
        if (listOf("gift", "rose", "crown", "diamond", "coin", "firework", "گفٹ", "تحفہ", "تاج").any { it in q }) {
            matched += "gift_agent"
        }
        if (listOf("frame", "border", "avatar", "ring", "فریم", "بارڈر").any { it in q }) {
            matched += "frame_agent"
        }
        if (listOf("entry", "entrance", "welcome", "join", "intro", "animation", "انٹری", "داخل", "اینیمیشن").any { it in q }) {
            matched += "entry_agent"
        }
        return matched.distinct().ifEmpty { agentIds }
    }

    fun markRunning(prompt: String, targetAgents: List<String>) {
        _state.value = _state.value.copy(
            isRunning = true,
            lastPrompt = prompt.trim().take(160),
            agentsWoken = targetAgents,
            allSleepingAfter = false,
            errorNote = "",
            switchoverNote = "",
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun applyResult(
        prompt: String,
        frameworkUsed: String,
        coreModel: String,
        cards: List<DesignAgentCard>,
        usedFailover: Boolean = false,
        switchoverNote: String = "",
        errorNote: String = ""
    ) {
        _state.value = DesignTeamState(
            isRunning = false,
            lastPrompt = prompt.trim().take(160),
            frameworkUsed = frameworkUsed,
            coreModel = coreModel,
            usedFailover = usedFailover,
            switchoverNote = switchoverNote,
            errorNote = errorNote,
            cards = cards,
            agentsWoken = cards.map { it.agentId },
            allSleepingAfter = true,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun clearCards() {
        _state.value = DesignTeamState()
    }

    fun buildCombinedCopyText(): String =
        _state.value.cards.joinToString("\n\n---\n\n") { it.copyText }

    /**
     * Local on-device fallback blueprints matching the backend Google ADK design schema,
     * used transparently only if both Railway and Fly.io servers are unreachable.
     */
    fun buildLocalFallbackCards(prompt: String, targetAgents: List<String>): List<DesignAgentCard> {
        val theme = prompt.trim().ifBlank { "Royal Golden Live Room" }.take(80)
        return targetAgents.map { agentId ->
            val shortId = UUID.randomUUID().toString().take(6)
            when (agentId) {
                "gift_agent" -> {
                    val title = "Gift: $theme"
                    val assetPrompt = "Isometric 3D luxury live-room virtual gift icon inspired by \"$theme\", glossy gold and cyan glow, centered, transparent PNG, zero text"
                    val copy = "$title\nCategory: Live Room Gift (Epic, 500 coins)\nDuration: 2800ms\nColors: #FFD54F, #FF6B6B, #7C4DFF\nAnimation: Spring bounce in -> halo glow -> particle burst fade\nSound: bright_crystal_chime.ogg\nImage Prompt: $assetPrompt"
                    DesignAgentCard(
                        id = "gift_$shortId",
                        agentId = "gift_agent",
                        agentName = "Gift Agent",
                        urduLabel = "گفٹ ایجنٹ",
                        category = "gift",
                        title = title,
                        summary = "500 Coins • Epic • 2.8s particle burst • Crystal chime",
                        assetPrompt = assetPrompt,
                        specJson = """{"category":"gift","title":"$title","coinTier":500,"durationMs":2800}""",
                        copyText = copy,
                        mode = "local_adk_fallback"
                    )
                }
                "frame_agent" -> {
                    val title = "Frame: $theme"
                    val assetPrompt = "Circular luxury mobile profile avatar frame inspired by \"$theme\", 74% clear center, metallic gold and electric cyan rim glow, PNG overlay, zero text"
                    val copy = "$title\nCategory: Profile Avatar Frame (VIP Royal)\nClear Center: 74%\nColors: #00E5FF, #8B5CF6, #FFD54F\nLoop: 4s smooth shimmer arc\nImage Prompt: $assetPrompt"
                    DesignAgentCard(
                        id = "frame_$shortId",
                        agentId = "frame_agent",
                        agentName = "Frame Agent",
                        urduLabel = "فریم ایجنٹ",
                        category = "frame",
                        title = title,
                        summary = "VIP Royal • 1:1 ring • 74% clear center • 4s shimmer loop",
                        assetPrompt = assetPrompt,
                        specJson = """{"category":"frame","title":"$title","safeInnerCirclePct":74}""",
                        copyText = copy,
                        mode = "local_adk_fallback"
                    )
                }
                "entry_agent" -> {
                    val title = "Entry: $theme"
                    val assetPrompt = "Wide glowing horizontal entrance ribbon banner inspired by \"$theme\", dark obsidian base with cyan & gold speed lines, zero text"
                    val copy = "$title\nCategory: Room Entry Animation\nDuration: 2600ms\nBanner: Welcome {USER_NAME} (ID {USER_ID})!\nColors: #141229, #00E5FF, #FFD54F\nSound: subtle_vip_harp_whoosh.ogg\nImage Prompt: $assetPrompt"
                    DesignAgentCard(
                        id = "entry_$shortId",
                        agentId = "entry_agent",
                        agentName = "Entry Agent",
                        urduLabel = "انٹری ایجنٹ",
                        category = "entry",
                        title = title,
                        summary = "2.6s ribbon slide-in • Comet trail • Max 48 particles",
                        assetPrompt = assetPrompt,
                        specJson = """{"category":"entry","title":"$title","durationMs":2600}""",
                        copyText = copy,
                        mode = "local_adk_fallback"
                    )
                }
                else -> {
                    val title = "Visual: $theme"
                    val assetPrompt = "Modern high-contrast mobile visual artwork inspired by \"$theme\", deep midnight violet with luminous cyan and warm gold accents, zero text"
                    val copy = "$title\nCategory: Visual Design\nPalette: #0E0B22, #00E5FF, #9D4EDD, #FFD54F\nExports: 1080x1920, 1280x720, 512x512\nImage Prompt: $assetPrompt"
                    DesignAgentCard(
                        id = "designer_$shortId",
                        agentId = "designer_agent",
                        agentName = "Designer Agent",
                        urduLabel = "ڈیزائنر ایجنٹ",
                        category = "visual",
                        title = title,
                        summary = "16:9 + 9:16 + 1:1 visual kit • Midnight violet & gold",
                        assetPrompt = assetPrompt,
                        specJson = """{"category":"visual","title":"$title"}""",
                        copyText = copy,
                        mode = "local_adk_fallback"
                    )
                }
            }
        }
    }
}
