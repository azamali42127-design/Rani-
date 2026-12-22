package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiUiState
import com.example.data.CompetitorEntity
import com.example.data.RaniSettings
import com.example.data.VideoProjectEntity
import com.example.data.VideoStage
import com.example.data.ViralTopicEntity
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SaffronGold

private data class AgentTabSpec(
    val number: Int,
    val titleHindi: String,
    val subtitle: String,
    val icon: ImageVector
)

private val AGENT_TABS = listOf(
    AgentTabSpec(1, "1. Researcher", "Viral Topics", Icons.Rounded.TravelExplore),
    AgentTabSpec(2, "2. Competitor", "Daily Check", Icons.Rounded.QueryStats),
    AgentTabSpec(3, "3. Video Maker", "AI Avatar", Icons.Rounded.MovieCreation),
    AgentTabSpec(4, "4. Editing", "Music & Captions", Icons.Rounded.AutoFixHigh),
    AgentTabSpec(5, "5. Approval", "Review", Icons.Rounded.Approval),
    AgentTabSpec(6, "6. Auto Upload", "Social Share", Icons.Rounded.CloudUpload)
)

@Composable
fun AgentsStudioScreen(
    selectedTab: Int,
    settings: RaniSettings,
    agentAiState: AiUiState,
    viralTopics: List<ViralTopicEntity>,
    competitors: List<CompetitorEntity>,
    videoProjects: List<VideoProjectEntity>,
    avatarPreviewBitmap: Bitmap?,
    avatarImageState: AiUiState,
    onSelectTab: (Int) -> Unit,
    onRunResearch: (String) -> Unit,
    onAddCompetitor: (String, String) -> Unit,
    onDeleteCompetitor: (Long) -> Unit,
    onRunCompetitorCheck: () -> Unit,
    onGenerateVideoFromTopic: (String) -> Unit,
    onGenerateAvatarFrame: (String) -> Unit,
    onRunVideoEditing: (VideoProjectEntity) -> Unit,
    onApproveVideo: (VideoProjectEntity) -> Unit,
    onReviseVideo: (VideoProjectEntity) -> Unit,
    onListenScriptHindi: (String) -> Unit,
    onTriggerAutoUpload: (VideoProjectEntity) -> Unit,
    onEditAvatarImage: (Bitmap) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "6 AI Agents Studio",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "From research to auto upload — your complete creator pipeline",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Horizontal 6-Agent Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AGENT_TABS.forEachIndexed { idx, spec ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { onSelectTab(idx) },
                        modifier = Modifier.testTag("agent_tab_${spec.number}"),
                        label = { Text(spec.titleHindi, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = spec.titleHindi,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Shared AI State Feedback Banner
            when (agentAiState) {
                is AiUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = agentAiState.labelHindi,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                is AiUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp))
                    ) {
                        Text(
                            text = agentAiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                is AiUiState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EmeraldSuccess.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "✓ ${agentAiState.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                AiUiState.Idle -> Unit
            }

            when (selectedTab) {
                0 -> ResearcherAgentSection(
                    currentNiche = settings.niche,
                    topics = viralTopics,
                    onRunResearch = onRunResearch,
                    onCreateVideoFromTopic = onGenerateVideoFromTopic
                )
                1 -> CompetitorAgentSection(
                    lastCheckedDay = settings.lastCompetitorCheckDay,
                    competitors = competitors,
                    onAddCompetitor = onAddCompetitor,
                    onDeleteCompetitor = onDeleteCompetitor,
                    onRunDailyCheck = onRunCompetitorCheck,
                    onTurnCounterIntoVideo = onGenerateVideoFromTopic
                )
                2 -> VideoGeneratorSection(
                    projects = videoProjects,
                    avatarPreviewBitmap = avatarPreviewBitmap,
                    avatarImageState = avatarImageState,
                    onGenerateFromTopic = onGenerateVideoFromTopic,
                    onGenerateAvatarFrame = onGenerateAvatarFrame,
                    onEditAvatarImage = onEditAvatarImage,
                    onSendToEditing = onRunVideoEditing
                )
                3 -> VideoEditingSection(
                    projects = videoProjects,
                    onRunEditing = onRunVideoEditing,
                    onGoToApproval = { onSelectTab(4) }
                )
                4 -> ApprovalAgentSection(
                    projects = videoProjects,
                    onListenScript = onListenScriptHindi,
                    onApprove = onApproveVideo,
                    onRevise = onReviseVideo
                )
                5 -> AutoUploadSection(
                    projects = videoProjects,
                    onTriggerUpload = onTriggerAutoUpload
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ResearcherAgentSection(
    currentNiche: String,
    topics: List<ViralTopicEntity>,
    onRunResearch: (String) -> Unit,
    onCreateVideoFromTopic: (String) -> Unit
) {
    var nicheText by remember(currentNiche) { mutableStateOf(currentNiche) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "1. Researcher Agent (Deep Research)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Enter your niche — Gemini will discover viral topics for you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = nicheText,
                onValueChange = { nicheText = it },
                label = { Text("Your niche (e.g. Tech, Finance, Fitness)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("research_niche_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { onRunResearch(nicheText) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("run_researcher_button")
            ) {
                Icon(Icons.Rounded.TravelExplore, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Find Viral Topics")
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    if (topics.isEmpty()) {
        EmptyAgentHint("No research saved yet. Tap above to find your first viral topics!")
    } else {
        topics.forEach { topic ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = topic.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Viral ${topic.viralScore}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Hook: “${topic.hook}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Why viral: ${topic.whyViral} • Audience: ${topic.audience}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onCreateVideoFromTopic(topic.title) },
                        modifier = Modifier.testTag("topic_to_video_${topic.id}")
                    ) {
                        Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send to Video Generator")
                    }
                }
            }
        }
    }
}

@Composable
private fun CompetitorAgentSection(
    lastCheckedDay: String,
    competitors: List<CompetitorEntity>,
    onAddCompetitor: (String, String) -> Unit,
    onDeleteCompetitor: (Long) -> Unit,
    onRunDailyCheck: () -> Unit,
    onTurnCounterIntoVideo: (String) -> Unit
) {
    var compName by remember { mutableStateOf("") }
    var compPlatform by remember { mutableStateOf("YouTube Shorts") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "2. Competitor Analysis Agent",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (lastCheckedDay.isNotBlank()) {
                    "Last daily check: $lastCheckedDay"
                } else {
                    "Track competitor content trends and gaps daily"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = compName,
                    onValueChange = { compName = it },
                    label = { Text("Channel / creator name") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("competitor_name_input")
                )
                IconButton(
                    onClick = {
                        if (compName.isNotBlank()) {
                            onAddCompetitor(compName, compPlatform)
                            compName = ""
                        }
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp))
                        .testTag("add_competitor_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add competitor")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRunDailyCheck,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("run_competitor_check_button")
            ) {
                Icon(Icons.Rounded.QueryStats, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Run Daily Competitor Report")
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    if (competitors.isEmpty()) {
        EmptyAgentHint("Add a channel or tap above to run today's competitor analysis.")
    } else {
        competitors.forEach { comp ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(comp.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                comp.platform,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        IconButton(onClick = { onDeleteCompetitor(comp.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                        }
                    }
                    if (comp.latestInsight.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Trend: ${comp.latestInsight}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Content Gap: ${comp.contentGap}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Best Counter Idea: ${comp.counterMove}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { onTurnCounterIntoVideo(comp.counterMove) }) {
                            Text("Create Video on Idea")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoGeneratorSection(
    projects: List<VideoProjectEntity>,
    avatarPreviewBitmap: Bitmap?,
    avatarImageState: AiUiState,
    onGenerateFromTopic: (String) -> Unit,
    onGenerateAvatarFrame: (String) -> Unit,
    onEditAvatarImage: (Bitmap) -> Unit,
    onSendToEditing: (VideoProjectEntity) -> Unit
) {
    var customTopic by remember { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.img_rani_host),
                    contentDescription = "Your AI Video Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .border(2.dp, SaffronGold, CircleShape)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "3. Video Generator Agent",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Prepares AI script & scene plan with your avatar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = customTopic,
                onValueChange = { customTopic = it },
                label = { Text("Enter topic or script idea") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_gen_topic_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (customTopic.isNotBlank()) {
                            onGenerateFromTopic(customTopic)
                            customTopic = ""
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_video_script_button")
                ) {
                    Text("Create AI Script")
                }
                OutlinedButton(
                    onClick = {
                        val topic = customTopic.ifBlank {
                            projects.firstOrNull()?.topicTitle ?: "AI Creator Tips"
                        }
                        onGenerateAvatarFrame(topic)
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("generate_avatar_frame_button")
                ) {
                    Text("Avatar Frame")
                }
            }

            when (avatarImageState) {
                is AiUiState.Loading -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(avatarImageState.labelHindi, style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is AiUiState.Error -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = avatarImageState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                else -> Unit
            }

            if (avatarPreviewBitmap != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Image(
                        bitmap = avatarPreviewBitmap.asImageBitmap(),
                        contentDescription = "AI Avatar Generated Frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Button(
                        onClick = { onEditAvatarImage(avatarPreviewBitmap) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .height(48.dp)
                            .testTag("agent_avatar_edit_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit avatar image", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    val scriptedProjects = projects.filter { it.stageName == VideoStage.SCRIPTED.name }
    if (scriptedProjects.isEmpty()) {
        EmptyAgentHint("No pending scripts yet. Enter a topic above or pick one from Researcher Agent.")
    } else {
        scriptedProjects.forEach { proj ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(proj.topicTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Avatar Style: ${proj.avatarStyle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(proj.scriptJson, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onSendToEditing(proj) },
                        modifier = Modifier.testTag("send_to_edit_${proj.id}")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send to Video Editing")
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoEditingSection(
    projects: List<VideoProjectEntity>,
    onRunEditing: (VideoProjectEntity) -> Unit,
    onGoToApproval: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "4. Video Editing Agent",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Adds music mood, sound effects (SFX), and timed captions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    val editable = projects.filter {
        it.stageName == VideoStage.SCRIPTED.name || it.editCaptionsSrt.isNotBlank()
    }
    if (editable.isEmpty()) {
        EmptyAgentHint("Create a script in Video Maker first to edit it here.")
    } else {
        editable.forEach { proj ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(proj.topicTitle, style = MaterialTheme.typography.titleMedium)
                    if (proj.editMusicMood.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Music: ${proj.editMusicMood}", style = MaterialTheme.typography.bodyMedium)
                        Text("SFX: ${proj.editSfxPlan}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Captions:\n${proj.editCaptionsSrt}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onGoToApproval) {
                            Text("Open Approval Agent ->")
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onRunEditing(proj) },
                            modifier = Modifier.testTag("run_edit_agent_${proj.id}")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Music, SFX & Captions")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApprovalAgentSection(
    projects: List<VideoProjectEntity>,
    onListenScript: (String) -> Unit,
    onApprove: (VideoProjectEntity) -> Unit,
    onRevise: (VideoProjectEntity) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "5. Approval Agent (Awaiting Review)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "No video is uploaded until you approve it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    val awaiting = projects.filter { it.stageName == VideoStage.AWAITING_APPROVAL.name }
    if (awaiting.isEmpty()) {
        EmptyAgentHint("No videos are queued for approval yet.")
    } else {
        awaiting.forEach { proj ->
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = proj.topicTitle,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onListenScript(proj.fullHindiScript) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Listen to script",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text("Music: ${proj.editMusicMood}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(proj.fullHindiScript, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onApprove(proj) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("approve_video_${proj.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Approve")
                        }
                        OutlinedButton(
                            onClick = { onRevise(proj) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("revise_video_${proj.id}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Revise")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoUploadSection(
    projects: List<VideoProjectEntity>,
    onTriggerUpload: (VideoProjectEntity) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "6. Auto Upload Agent",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Viral titles, hashtags, and social share tools ready for approved videos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    val readyList = projects.filter {
        it.stageName == VideoStage.APPROVED.name || it.stageName == VideoStage.UPLOADED.name
    }
    if (readyList.isEmpty()) {
        EmptyAgentHint("Approve a video in Approval Agent and it will appear here ready to upload.")
    } else {
        readyList.forEach { proj ->
            val uploaded = proj.stageName == VideoStage.UPLOADED.name
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = proj.seoTitle.ifBlank { proj.topicTitle },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (uploaded) EmeraldSuccess.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (uploaded) "Uploaded" else "Ready",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(proj.seoCaption, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        proj.seoHashtags,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    if (proj.bestPostTime.isNotBlank()) {
                        Text(
                            "Best Post Time: ${proj.bestPostTime}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onTriggerUpload(proj) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("auto_upload_${proj.id}")
                    ) {
                        Icon(
                            imageVector = if (uploaded) Icons.Rounded.Refresh else Icons.Rounded.CloudUpload,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (uploaded) "Share Again" else "Upload / Share to Social Media")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAgentHint(message: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
