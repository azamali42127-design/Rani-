package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class LeadCommunityTarget(
    val id: String = UUID.randomUUID().toString(),
    val platform: String,
    val groupOrCommunityName: String,
    val targetAudienceNote: String,
    val url: String? = null,
    val priorityScore: Int = 70,
    val foundAtMs: Long = System.currentTimeMillis()
)

data class CustomerFinderState(
    val isSearching: Boolean = false,
    val lastQuery: String = "",
    val targetAppDescription: String = "Live audio-video room app",
    val communities: List<LeadCommunityTarget> = emptyList(),
    val lastReportText: String = "",
    val lastError: String? = null,
    val separationNote: String = "Separate from the 6 Creator Agents (creators only make & upload content; Finder discovers users & communities)."
)

/**
 * Engine 22: Customer-Finding Engine
 * Strictly separate from the 6 Creator Agents.
 * Discovers groups, platforms, communities & people to approach for the live audio-video app
 * and produces structured outreach reports for sir (saved to Firestore rani_tasks).
 */
class CustomerFinderEngine {

    private val _state = MutableStateFlow(CustomerFinderState())
    val state: StateFlow<CustomerFinderState> = _state.asStateFlow()

    fun beginSearch(query: String) {
        _state.update {
            it.copy(
                isSearching = true,
                lastQuery = query.trim(),
                lastError = null
            )
        }
    }

    fun recordFindings(
        query: String,
        discoveredPlaces: List<LeadCommunityTarget>,
        reportText: String
    ) {
        _state.update { cur ->
            val merged = (discoveredPlaces + cur.communities)
                .distinctBy { "${it.platform.lowercase()}|${it.groupOrCommunityName.lowercase()}" }
                .take(80)
            cur.copy(
                isSearching = false,
                lastQuery = query,
                communities = merged,
                lastReportText = reportText,
                lastError = null
            )
        }
    }

    fun recordError(errorMessage: String) {
        _state.update {
            it.copy(
                isSearching = false,
                lastError = errorMessage
            )
        }
    }

    fun addManualLeadPlace(
        platform: String,
        groupName: String,
        note: String,
        url: String? = null
    ) {
        val cleanPlatform = platform.trim()
        val cleanGroup = groupName.trim()
        if (cleanPlatform.isEmpty() || cleanGroup.isEmpty()) return
        val safeUrl = url?.trim()?.takeIf { it.startsWith("https://") }
        val lead = LeadCommunityTarget(
            platform = cleanPlatform,
            groupOrCommunityName = cleanGroup,
            targetAudienceNote = note.trim(),
            url = safeUrl
        )
        _state.update { cur ->
            cur.copy(communities = (listOf(lead) + cur.communities).take(80))
        }
    }

    fun removeLead(id: String) {
        _state.update { cur ->
            cur.copy(communities = cur.communities.filterNot { it.id == id })
        }
    }

    fun buildSummaryReport(): String {
        val list = _state.value.communities
        if (list.isEmpty()) {
            return "Customer Finder: Abhi tak koi community/lead save nahi hai. Search chalao ya manually add karein."
        }
        return buildString {
            appendLine("Customer Finder Report (${list.size} targets — separate from 6 Creator Agents):")
            list.take(15).forEachIndexed { i, item ->
                appendLine("${i + 1}. [${item.platform}] ${item.groupOrCommunityName} — ${item.targetAudienceNote}")
                if (!item.url.isNullOrBlank()) appendLine("   Link: ${item.url}")
            }
        }.trim()
    }
}
