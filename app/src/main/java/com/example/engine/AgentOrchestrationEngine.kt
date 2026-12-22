package com.example.engine

import android.util.Log
import com.example.ai.RaniGeminiRepository
import com.example.data.CompetitorEntity
import com.example.data.RaniRepository
import com.example.data.VideoProjectEntity
import com.example.data.VideoStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "AgentOrchestrator"

/**
 * Engine 7: Agent Orchestration Engine
 * - Controls and tracks all 6 Creator Agents:
 *   1. Researcher, 2. Competitor, 3. Video Maker, 4. Video Editing, 5. Approval, 6. Auto Upload
 * - Runs the full 6-Agent end-to-end pipeline autonomously or step-by-step
 * - Supports human Approval gate OR optional Auto-Approve mode
 */
class AgentOrchestrationEngine(
    private val repository: RaniRepository,
    private val gemini: RaniGeminiRepository,
    private val orchestrator: RaniOrchestratorEngine,
    private val onGenerateAvatarFrame: (String) -> Unit,
    private val onPipelineBanner: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(AgentOrchestrationState())
    val state: StateFlow<AgentOrchestrationState> = _state.asStateFlow()

    fun setAutoApprovePipeline(enabled: Boolean) {
        _state.value = _state.value.copy(autoApprovePipeline = enabled)
    }

    fun syncPipelineSnapshot(
        topicsCount: Int,
        competitorsCount: Int,
        projects: List<VideoProjectEntity>
    ) {
        if (_state.value.isPipelineRunning) return
        val scripted = projects.count { it.stageName == VideoStage.SCRIPTED.name }
        val awaiting = projects.count { it.stageName == VideoStage.AWAITING_APPROVAL.name }
        val readyUpload = projects.count { it.stageName == VideoStage.APPROVED.name || it.stageName == VideoStage.UPLOADED.name }

        val updated = CreatorAgentRole.entries.map { role ->
            when (role) {
                CreatorAgentRole.RESEARCHER -> CreatorAgentStatusItem(
                    role = role,
                    statusLabel = if (topicsCount > 0) "$topicsCount Topics" else "Ready",
                    detail = if (topicsCount > 0) "Viral ideas saved" else role.subtitle
                )
                CreatorAgentRole.COMPETITOR -> CreatorAgentStatusItem(
                    role = role,
                    statusLabel = if (competitorsCount > 0) "$competitorsCount Tracked" else "Ready",
                    detail = if (competitorsCount > 0) "Channels monitored" else role.subtitle
                )
                CreatorAgentRole.VIDEO_MAKER -> CreatorAgentStatusItem(
                    role = role,
                    statusLabel = if (scripted > 0) "$scripted Scripted" else "Ready",
                    detail = role.subtitle
                )
                CreatorAgentRole.VIDEO_EDITING -> CreatorAgentStatusItem(
                    role = role,
                    statusLabel = if (projects.any { it.editCaptionsSrt.isNotBlank() }) "Edited" else "Ready",
                    detail = role.subtitle
                )
                CreatorAgentRole.APPROVAL -> CreatorAgentStatusItem(
                    role = role,
                    statusLabel = if (awaiting > 0) "$awaiting Waiting" else "Ready",
                    detail = if (awaiting > 0) "Needs your review" else role.subtitle
                )
                CreatorAgentRole.AUTO_UPLOAD -> CreatorAgentStatusItem(
                    role = role,
                    statusLabel = if (readyUpload > 0) "$readyUpload Ready" else "Ready",
                    detail = role.subtitle
                )
            }
        }
        _state.value = _state.value.copy(agentStatuses = updated)
    }

    fun runFullSixAgentPipeline(
        niche: String,
        avatarStyle: String,
        existingCompetitors: List<CompetitorEntity>,
        autoApprove: Boolean = _state.value.autoApprovePipeline
    ) {
        if (_state.value.isPipelineRunning) return
        val cleanNiche = niche.trim().ifBlank { "AI & Tech Tips" }

        scope.launch {
            _state.value = _state.value.copy(
                isPipelineRunning = true,
                currentStageLabel = "Starting 6-Agent Pipeline for \"$cleanNiche\"…",
                pipelineLogs = listOf("Pipeline started for niche: $cleanNiche")
            )

            try {
                // Agent 1: Researcher
                markAgent(CreatorAgentRole.RESEARCHER, "Running", "Discovering 5 viral topics…", isRunning = true)
                repository.setNiche(cleanNiche)
                val topics = gemini.runResearcherAgent(cleanNiche)
                repository.replaceViralTopics(cleanNiche, topics)
                val topTopic = topics.maxByOrNull { it.viralScore }?.title ?: cleanNiche
                appendLog("1. Researcher found ${topics.size} viral topics (Top: $topTopic)")
                markAgent(CreatorAgentRole.RESEARCHER, "Done", "${topics.size} topics found", isRunning = false)

                // Agent 2: Competitor
                markAgent(CreatorAgentRole.COMPETITOR, "Running", "Analyzing competitors…", isRunning = true)
                val compsToCheck = if (existingCompetitors.isEmpty()) {
                    val id1 = repository.addCompetitor("Top Tech Creator", "YouTube Shorts")
                    listOf(CompetitorEntity(id = id1, name = "Top Tech Creator", platform = "YouTube Shorts"))
                } else {
                    existingCompetitors
                }
                val compReports = gemini.runCompetitorAgent(cleanNiche, compsToCheck)
                compReports.forEach { repository.updateCompetitor(it) }
                appendLog("2. Competitor analyzed ${compReports.size} channel(s)")
                markAgent(CreatorAgentRole.COMPETITOR, "Done", "${compReports.size} reports updated", isRunning = false)

                // Agent 3: Video Maker
                markAgent(CreatorAgentRole.VIDEO_MAKER, "Running", "Generating AI script & scenes…", isRunning = true)
                val blueprint = gemini.runVideoGeneratorAgent(topTopic, avatarStyle)
                val scenesSummary = blueprint.scenes.joinToString("\n") {
                    "• ${it.timestamp} | ${it.avatarAction}\n  \"${it.spokenHindiLine}\"\n  [Overlay: ${it.visualOverlay}]"
                }
                val projectId = repository.insertVideoProject(
                    VideoProjectEntity(
                        topicTitle = blueprint.title,
                        avatarStyle = blueprint.avatarOutfitAndMood,
                        scriptJson = scenesSummary,
                        fullHindiScript = blueprint.fullHindiScript,
                        stageName = VideoStage.SCRIPTED.name
                    )
                )
                onGenerateAvatarFrame(blueprint.title)
                appendLog("3. Video Maker scripted \"${blueprint.title}\" (${blueprint.scenes.size} scenes)")
                markAgent(CreatorAgentRole.VIDEO_MAKER, "Done", "Script & Avatar queued", isRunning = false)

                // Agent 4: Video Editing
                markAgent(CreatorAgentRole.VIDEO_EDITING, "Running", "Adding music, SFX & captions…", isRunning = true)
                val edit = gemini.runVideoEditingAgent(blueprint.title, blueprint.fullHindiScript)
                val savedProject = repository.getVideoProject(projectId)
                if (savedProject != null) {
                    repository.updateVideoProject(
                        savedProject.copy(
                            editMusicMood = "${edit.musicTrackMood} (${edit.bpm} BPM • ${edit.aspectRatio})",
                            editSfxPlan = edit.sfxPlan,
                            editCaptionsSrt = edit.timedHindiCaptions,
                            stageName = VideoStage.AWAITING_APPROVAL.name
                        )
                    )
                }
                appendLog("4. Video Editing added ${edit.musicTrackMood} & timed captions")
                markAgent(CreatorAgentRole.VIDEO_EDITING, "Done", "Edit package ready", isRunning = false)

                // Agent 5: Approval + Agent 6: Auto Upload Prep
                if (autoApprove) {
                    markAgent(CreatorAgentRole.APPROVAL, "Approved", "Auto-approved by Agent 7", isRunning = false)
                    markAgent(CreatorAgentRole.AUTO_UPLOAD, "Running", "Generating viral SEO & hashtags…", isRunning = true)
                    val seo = gemini.runAutoUploadPrepAgent(blueprint.title, blueprint.fullHindiScript)
                    repository.getVideoProject(projectId)?.let { latest ->
                        repository.updateVideoProject(
                            latest.copy(
                                seoTitle = seo.youtubeTitle,
                                seoCaption = seo.instagramCaption,
                                seoHashtags = seo.hashtags,
                                bestPostTime = seo.bestPostTime,
                                stageName = VideoStage.APPROVED.name
                            )
                        )
                    }
                    appendLog("5. Approval auto-approved -> 6. Auto Upload SEO prepared (${seo.youtubeTitle})")
                    markAgent(CreatorAgentRole.AUTO_UPLOAD, "Ready", "Ready to upload/share", isRunning = false)
                } else {
                    markAgent(CreatorAgentRole.APPROVAL, "Waiting", "Tap Approve in Creator Agents (6)", isRunning = false)
                    markAgent(CreatorAgentRole.AUTO_UPLOAD, "Queued", "Awaiting approval", isRunning = false)
                    appendLog("5. Queued at Approval Agent for your review")
                }

                val summary = "6-Agent Pipeline finished for \"${blueprint.title}\""
                _state.value = _state.value.copy(
                    isPipelineRunning = false,
                    currentStageLabel = summary,
                    lastCompletedAtMs = System.currentTimeMillis()
                )
                orchestrator.recordDelegation(
                    targetEngine = RaniEngineId.AGENT_ORCHESTRATION,
                    instruction = "Run 6-Agent Creator Pipeline ($cleanNiche)",
                    outcomeSummary = summary,
                    succeeded = true
                )
                onPipelineBanner("✓ $summary")
            } catch (e: CancellationException) {
                _state.value = _state.value.copy(isPipelineRunning = false, currentStageLabel = "Pipeline cancelled")
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "6-Agent Pipeline error", e)
                val err = e.localizedMessage ?: "Pipeline error"
                appendLog("⚠ Error: $err")
                _state.value = _state.value.copy(
                    isPipelineRunning = false,
                    currentStageLabel = "Pipeline paused: $err"
                )
                orchestrator.recordDelegation(
                    targetEngine = RaniEngineId.AGENT_ORCHESTRATION,
                    instruction = "Run 6-Agent Creator Pipeline ($cleanNiche)",
                    outcomeSummary = "Failed: $err",
                    succeeded = false
                )
                onPipelineBanner("⚠ 6-Agent Pipeline issue: $err")
            }
        }
    }

    private fun markAgent(role: CreatorAgentRole, status: String, detail: String, isRunning: Boolean) {
        val current = _state.value
        _state.value = current.copy(
            currentStageLabel = "${role.number}. ${role.title}: $detail",
            agentStatuses = current.agentStatuses.map { item ->
                if (item.role == role) {
                    item.copy(statusLabel = status, detail = detail, isRunning = isRunning)
                } else {
                    item
                }
            }
        )
    }

    private fun appendLog(line: String) {
        _state.value = _state.value.copy(
            pipelineLogs = (_state.value.pipelineLogs + line).takeLast(12)
        )
    }

    fun release() {
        scope.cancel()
    }
}
