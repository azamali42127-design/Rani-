package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiUiState
import com.example.ai.DocumentAnalysisMode
import com.example.ai.DocumentAnalysisResult
import com.example.ai.LiveTranslateCatalog
import com.example.docs.OfficeDocExtractor
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

private val COACH_TARGET_LANGUAGES = listOf(
    "English",
    "Urdu (اردو)",
    "Roman Urdu",
    "Hindi (हिन्दी)",
    "Arabic (العربية)"
)

@Composable
fun DocsCoachScreen(
    loadedDocName: String?,
    loadedDocMime: String?,
    loadedDocBitmap: Bitmap?,
    docCoachState: AiUiState,
    analysisResult: DocumentAnalysisResult?,
    onPickDocument: (Uri) -> Unit,
    onOpenCamera: () -> Unit,
    onRunAnalysis: (DocumentAnalysisMode, String, String) -> Unit,
    onToggleStepDone: (Int) -> Unit,
    onSpeakText: (String) -> Unit,
    onEditImageInStudio: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTargetLang by rememberSaveable { mutableStateOf("English") }
    var showLanguagePickerDialog by rememberSaveable { mutableStateOf(false) }
    var langSearchQuery by rememberSaveable { mutableStateOf("") }
    var questionText by rememberSaveable { mutableStateOf("") }
    var activeStepIndex by rememberSaveable(analysisResult?.fileName, analysisResult?.steps?.size) {
        mutableStateOf(0)
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickDocument(uri)
        }
    }

    val isLoading = docCoachState is AiUiState.Loading
    val hasDoc = !loadedDocName.isNullOrBlank()

    if (showLanguagePickerDialog) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showLanguagePickerDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MidnightIndigo,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, ElectricCyan, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Choose Language (75+ Supported)",
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = langSearchQuery,
                        onValueChange = { langSearchQuery = it },
                        placeholder = { Text("Search Urdu, Arabic, Spanish, French…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiveTranslateCatalog.filter(langSearchQuery).forEach { opt ->
                            FilterChip(
                                selected = selectedTargetLang.contains(opt.name, ignoreCase = true),
                                onClick = {
                                    selectedTargetLang = "${opt.name} (${opt.nativeName})"
                                    showLanguagePickerDialog = false
                                },
                                label = { Text("${opt.name} • ${opt.nativeName}") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MidnightIndigo, Color(0xFF0C0922), MidnightIndigo)
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1D1344),
                    modifier = Modifier
                        .size(44.dp)
                        .border(1.5.dp, ElectricCyan, CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = "Document & PDF Coach",
                            tint = ElectricCyan
                        )
                    }
                }
                Column {
                    Text(
                        text = "Docs, Office & PDF Coach",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "PDF, Word, Excel, PowerPoint, OpenDocument & Photo Coach (75+ Languages)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Document / PDF / Office / OpenDocument / Photo Picker Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
                modifier = Modifier.border(
                    1.dp,
                    Brush.horizontalGradient(listOf(ElectricCyan.copy(alpha = 0.45f), NeonViolet.copy(alpha = 0.45f))),
                    RoundedCornerShape(22.dp)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                docPickerLauncher.launch(OfficeDocExtractor.SUPPORTED_DOCUMENT_MIME_TYPES)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1D1344),
                                contentColor = ElectricCyan
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                                .testTag("docs_pick_file_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PDF / Office / ODT", fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onOpenCamera,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("docs_camera_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Photo", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    if (hasDoc) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF191540),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = EmeraldSuccess
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = loadedDocName.orEmpty(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = loadedDocMime ?: "Document ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }
                    }

                    if (loadedDocBitmap != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        ) {
                            Image(
                                bitmap = loadedDocBitmap.asImageBitmap(),
                                contentDescription = "Loaded document image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { onEditImageInStudio(loadedDocBitmap) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MidnightIndigo.copy(alpha = 0.88f),
                                    contentColor = ElectricCyan
                                ),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .height(48.dp)
                                    .testTag("docs_image_edit_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 2. Output Language & Mode Actions Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Reply / Translation Language: $selectedTargetLang",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = true,
                            onClick = { showLanguagePickerDialog = true },
                            modifier = Modifier.testTag("docs_all_languages_chip"),
                            label = { Text("75+ Languages") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan,
                                selectedLabelColor = MidnightIndigo
                            )
                        )
                        COACH_TARGET_LANGUAGES.forEach { langOpt ->
                            FilterChip(
                                selected = selectedTargetLang == langOpt,
                                onClick = { selectedTargetLang = langOpt },
                                label = { Text(langOpt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonViolet,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onRunAnalysis(DocumentAnalysisMode.SUMMARIZE, selectedTargetLang, questionText) },
                            enabled = hasDoc && !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSuccess,
                                contentColor = MidnightIndigo
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("docs_summarize_button")
                        ) {
                            Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Summarize", maxLines = 1, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { onRunAnalysis(DocumentAnalysisMode.TRANSLATE, selectedTargetLang, questionText) },
                            enabled = hasDoc && !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1D1344),
                                contentColor = ElectricCyan
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("docs_translate_button")
                        ) {
                            Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Translate", maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = { onRunAnalysis(DocumentAnalysisMode.COACH, selectedTargetLang, questionText) },
                        enabled = hasDoc && !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("docs_coach_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Step-by-Step Interactive Coaching", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = questionText,
                            onValueChange = { questionText = it },
                            placeholder = { Text("Ask a question about this PDF or image…") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("docs_qa_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (hasDoc && questionText.isNotBlank()) {
                                    onRunAnalysis(DocumentAnalysisMode.ASK_QA, selectedTargetLang, questionText)
                                }
                            },
                            enabled = hasDoc && !isLoading && questionText.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color(0xFF1D1344), CircleShape)
                                .testTag("docs_qa_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Ask Document Question",
                                tint = ElectricCyan
                            )
                        }
                    }
                }
            }

            when (docCoachState) {
                is AiUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF191540),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(docCoachState.labelHindi, color = ElectricCyan)
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(color = ElectricCyan, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                is AiUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LotusCoral.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, LotusCoral, RoundedCornerShape(16.dp))
                    ) {
                        Text(
                            text = docCoachState.message,
                            color = Color.White,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                else -> Unit
            }

            // 3. Analysis Summary, Translation & Step-by-Step Interactive Coaching Output
            AnimatedVisibility(visible = analysisResult != null) {
                analysisResult?.let { res ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF110E29)),
                            modifier = Modifier.border(
                                1.dp,
                                ElectricCyan.copy(alpha = 0.55f),
                                RoundedCornerShape(20.dp)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${res.mode.label} • ${res.fileName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = {
                                            val text = res.translatedText.ifBlank { res.summaryOrAnswer }
                                            onSpeakText(text)
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Read analysis aloud",
                                            tint = EmeraldSuccess
                                        )
                                    }
                                }

                                if (res.summaryOrAnswer.isNotBlank()) {
                                    Text(
                                        text = res.summaryOrAnswer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                }

                                if (res.translatedText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF17213B),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Translation ($selectedTargetLang)",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldSuccess,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = res.translatedText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (res.steps.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Interactive Coaching Steps (${res.steps.count { it.isDone }}/${res.steps.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldSuccess,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = {
                                        val nextIdx = (activeStepIndex + 1) % res.steps.size
                                        activeStepIndex = nextIdx
                                        val s = res.steps[nextIdx]
                                        onSpeakText("Step ${s.stepNumber}: ${s.title}. ${s.instruction}")
                                    },
                                    modifier = Modifier.height(48.dp).testTag("docs_next_coach_step_button")
                                ) {
                                    Text("Next Step + Speak")
                                }
                            }

                            res.steps.forEachIndexed { idx, step ->
                                val isCurrent = idx == activeStepIndex
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isCurrent) Color(0xFF191544) else Color(0xFF120F2E)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            width = if (isCurrent) 1.5.dp else 1.dp,
                                            color = if (isCurrent) EmeraldSuccess else NeonViolet.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable {
                                            activeStepIndex = idx
                                            onToggleStepDone(step.stepNumber)
                                        }
                                        .testTag("coach_step_card_${step.stepNumber}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        IconButton(
                                            onClick = { onToggleStepDone(step.stepNumber) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (step.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = "Toggle step completed",
                                                tint = if (step.isDone) EmeraldSuccess else ElectricCyan
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Step ${step.stepNumber}: ${step.title}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (step.isDone) EmeraldSuccess else ElectricCyan,
                                                textDecoration = if (step.isDone) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = step.instruction,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White
                                            )
                                        }
                                        IconButton(
                                            onClick = { onSpeakText("${step.title}. ${step.instruction}") },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                contentDescription = "Speak coaching step",
                                                tint = ElectricCyan
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
