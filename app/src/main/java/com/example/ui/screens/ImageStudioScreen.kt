package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ai.AiUiState
import com.example.ai.EditableImageLayer
import com.example.ai.ImageLayerRole
import com.example.ai.QuotaCooldownState
import com.example.ai.StudioAspectRatio
import com.example.ai.StudioEditMode
import com.example.ai.StudioImageModelChoice
import com.example.ai.StudioResolutionTier
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

private data class ImagePresetSpec(
    val label: String,
    val prompt: String
)

private val STUDIO_PRESETS = listOf(
    ImagePresetSpec("Isolate Subject", "Isolate the main person or product cleanly with crisp cutout edges"),
    ImagePresetSpec("Remove Background", "Cleanly remove the busy background and keep transparent subject cutout"),
    ImagePresetSpec("Cyber Portrait", "Futuristic neon cyber portrait with glowing cyan and violet studio rim light"),
    ImagePresetSpec("Style Match Neon", "Apply cinematic cyberpunk magenta-cyan studio lighting and color grading"),
    ImagePresetSpec("8K Super Detail", "Ultra-sharp 8K photorealistic clarity, refined micro-textures, crisp rim lighting"),
    ImagePresetSpec("Product Studio", "Commercial luxury product photography on marble surface with soft rim lighting")
)

@Composable
fun ImageStudioScreen(
    attachedImages: List<Bitmap>,
    generatedBitmap: Bitmap?,
    selectedAspectRatio: StudioAspectRatio,
    selectedModel: StudioImageModelChoice = StudioImageModelChoice.POLLINATIONS_FREE,
    selectedResolution: StudioResolutionTier = StudioResolutionTier.RES_1K,
    selectedEditMode: StudioEditMode = StudioEditMode.STANDARD,
    lockSubjectConsistency: Boolean = true,
    editableLayers: List<EditableImageLayer> = emptyList(),
    imageState: AiUiState,
    analysisText: String?,
    quotaCooldown: QuotaCooldownState?,
    onAddPickedPhotos: (List<Uri>) -> Unit,
    onOpenCamera: () -> Unit,
    onRemovePhotoAt: (Int) -> Unit,
    onClearPhotos: () -> Unit,
    onSelectAspectRatio: (StudioAspectRatio) -> Unit,
    onSelectModel: (StudioImageModelChoice) -> Unit = {},
    onSelectResolution: (StudioResolutionTier) -> Unit = {},
    onSelectEditMode: (StudioEditMode) -> Unit = {},
    onToggleSubjectConsistency: (Boolean) -> Unit = {},
    onToggleLayerVisibility: (String) -> Unit = {},
    onUpdateLayerOpacity: (String, Float) -> Unit = { _, _ -> },
    onRemoveLayer: (String) -> Unit = {},
    onFlattenLayers: () -> Unit = {},
    onAddLayerFromBitmap: (Bitmap, ImageLayerRole, String) -> Unit = { _, _, _ -> },
    onGenerateOrEdit: (String) -> Unit,
    onAnalyzeImages: (String) -> Unit,
    onUseGeneratedAsInput: () -> Unit,
    onSaveImage: (String) -> Unit,
    onShareImage: (String) -> Unit,
    onClearResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    var promptText by rememberSaveable { mutableStateOf("") }
    var previewModalBitmap by androidx.compose.runtime.remember { mutableStateOf<Bitmap?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddPickedPhotos(uris)
        }
    }

    val isLoading = imageState is AiUiState.Loading
    val hasAttached = attachedImages.isNotEmpty()

    if (previewModalBitmap != null) {
        Dialog(onDismissRequest = { previewModalBitmap = null }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MidnightIndigo,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, ElectricCyan, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bmp = previewModalBitmap
                        Text(
                            text = if (bmp != null) "Preview (${bmp.width}×${bmp.height})" else "Image Preview",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { previewModalBitmap = null },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                        }
                    }
                    previewModalBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Full size image preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 240.dp, max = 460.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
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
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Image Studio",
                            tint = ElectricCyan
                        )
                    }
                }
                Column {
                    Text(
                        text = "AI Image & Layer Studio",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Nano Banana / Gemini • Object Isolation, Layers, BG Removal & 8K",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (quotaCooldown != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF281124),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, LotusCoral, RoundedCornerShape(18.dp))
                        .testTag("image_studio_quota_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Quota retry timer",
                            tint = LotusCoral
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quota Cooldown • ${quotaCooldown.remainingSeconds}s (${quotaCooldown.resumeTimeText})",
                                style = MaterialTheme.typography.labelMedium,
                                color = LotusCoral,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = quotaCooldown.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // 1. Add / Upload Photos Card (Zero-Permission Android Photo Picker + Camera)
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
                modifier = Modifier.border(
                    1.dp,
                    Brush.horizontalGradient(listOf(ElectricCyan.copy(alpha = 0.4f), NeonViolet.copy(alpha = 0.45f))),
                    RoundedCornerShape(22.dp)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Reference / Input Photos (${attachedImages.size}/3)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ElectricCyan
                        )
                        if (hasAttached) {
                            OutlinedButton(
                                onClick = onClearPhotos,
                                modifier = Modifier.testTag("image_studio_clear_photos_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear All")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1D1344),
                                contentColor = ElectricCyan
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                                .testTag("image_studio_add_photo_button")
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Photo", fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onOpenCamera,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("image_studio_camera_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Take Photo", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    AnimatedVisibility(visible = hasAttached) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            attachedImages.forEachIndexed { index, bmp ->
                                Box(
                                    modifier = Modifier
                                        .size(112.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.5.dp, ElectricCyan, RoundedCornerShape(14.dp))
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Added photo ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    IconButton(
                                        onClick = { onRemovePhotoAt(index) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(30.dp)
                                            .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                                            .testTag("remove_attached_photo_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            if (promptText.isBlank()) {
                                                promptText = "Enhance and edit photo #${index + 1}: "
                                            }
                                            previewModalBitmap = bmp
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MidnightIndigo.copy(alpha = 0.88f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .testTag("edit_attached_photo_$index")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit photo ${index + 1}",
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Edit",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            onAddLayerFromBitmap(
                                                bmp,
                                                if (index == 0) ImageLayerRole.SUBJECT else ImageLayerRole.STYLE_OVERLAY,
                                                "Photo ${index + 1}"
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MidnightIndigo.copy(alpha = 0.88f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Layers,
                                            contentDescription = "Add as editable layer",
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.padding(4.dp).size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Precision Controls, Nano Banana Models, Resolution (up to 8K) & Prompt Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Model & Resolution (1K – 8K)",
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
                        StudioImageModelChoice.entries.forEach { m ->
                            FilterChip(
                                selected = selectedModel == m,
                                onClick = { onSelectModel(m) },
                                modifier = Modifier.testTag("image_model_${m.name}"),
                                label = { Text(m.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan,
                                    selectedLabelColor = MidnightIndigo
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioResolutionTier.entries.forEach { tier ->
                            FilterChip(
                                selected = selectedResolution == tier,
                                onClick = { onSelectResolution(tier) },
                                modifier = Modifier.testTag("image_res_${tier.name}"),
                                label = { Text(tier.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldSuccess,
                                    selectedLabelColor = MidnightIndigo
                                )
                            )
                        }
                        StudioAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = selectedAspectRatio == ratio,
                                onClick = { onSelectAspectRatio(ratio) },
                                modifier = Modifier.testTag("aspect_chip_${ratio.name}"),
                                label = { Text(ratio.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonViolet,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Precision Editing Mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioEditMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedEditMode == mode,
                                onClick = { onSelectEditMode(mode) },
                                modifier = Modifier.testTag("edit_mode_${mode.name}"),
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonViolet,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Multi-Turn Subject Consistency",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Keep face, identity & subject locked across edits",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lockSubjectConsistency,
                            onCheckedChange = onToggleSubjectConsistency,
                            modifier = Modifier.testTag("subject_consistency_switch")
                        )
                    }

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = {
                            Text(
                                if (hasAttached) {
                                    "Describe edit, object to isolate, or style to match…"
                                } else {
                                    "e.g. A glowing cyberpunk city in rain with neon lights…"
                                }
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("image_studio_prompt_input")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Quick Idea Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        STUDIO_PRESETS.forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = false,
                                onClick = { promptText = preset.prompt },
                                modifier = Modifier.testTag("image_preset_chip_$idx"),
                                label = { Text(preset.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = ElectricCyan
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onGenerateOrEdit(promptText) },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSuccess,
                                contentColor = MidnightIndigo
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("image_studio_generate_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = MidnightIndigo,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Working…", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = if (hasAttached) Icons.Rounded.AutoFixHigh else Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasAttached) "${selectedEditMode.label}" else "Create Image",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onAnalyzeImages(promptText) },
                            enabled = !isLoading && (hasAttached || generatedBitmap != null),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("image_studio_analyze_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Inspect", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 3. Editable Layer Stack Card
            AnimatedVisibility(visible = editableLayers.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
                    modifier = Modifier.border(1.dp, NeonViolet.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Editable Layers (${editableLayers.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Button(
                                onClick = onFlattenLayers,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonViolet,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("flatten_layers_button")
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Composite", fontWeight = FontWeight.Bold)
                            }
                        }

                        editableLayers.forEach { layer ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF191540),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Image(
                                            bitmap = layer.bitmap.asImageBitmap(),
                                            contentDescription = layer.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = layer.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${layer.role.label} • ${(layer.opacity * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleLayerVisibility(layer.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                                contentDescription = "Toggle layer visibility",
                                                tint = if (layer.visible) EmeraldSuccess else Color.Gray
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveLayer(layer.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove layer",
                                                tint = LotusCoral
                                            )
                                        }
                                    }
                                    Slider(
                                        value = layer.opacity,
                                        onValueChange = { onUpdateLayerOpacity(layer.id, it) },
                                        valueRange = 0f..1f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = ElectricCyan,
                                            activeTrackColor = ElectricCyan
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Status / Progress Feedback
            when (imageState) {
                is AiUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF191540),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = imageState.labelHindi,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricCyan
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                color = ElectricCyan,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                is AiUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp))
                            .testTag("image_studio_error_box")
                    ) {
                        Text(
                            text = imageState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is AiUiState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EmeraldSuccess.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "✓ ${imageState.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldSuccess,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                AiUiState.Idle -> Unit
            }

            if (!analysisText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF131B36),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .testTag("image_studio_analysis_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Rani AI Vision Inspection",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = analysisText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }

            // 5. Generated / Edited Output Preview + Save / Share / Iterate Controls
            if (generatedBitmap != null) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF110E29)),
                    modifier = Modifier.border(
                        1.5.dp,
                        Brush.linearGradient(listOf(EmeraldSuccess, ElectricCyan)),
                        RoundedCornerShape(22.dp)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Output (${generatedBitmap.width}×${generatedBitmap.height})",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldSuccess,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = onClearResult,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("image_studio_clear_result_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear generated image",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 220.dp, max = 380.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                        ) {
                            Image(
                                bitmap = generatedBitmap.asImageBitmap(),
                                contentDescription = "Generated or edited AI image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("image_studio_result_preview")
                            )
                            Button(
                                onClick = { previewModalBitmap = generatedBitmap },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MidnightIndigo.copy(alpha = 0.86f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .height(48.dp)
                                    .testTag("image_studio_zoom_button")
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = "Preview", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview")
                            }
                            Button(
                                onClick = onUseGeneratedAsInput,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MidnightIndigo.copy(alpha = 0.90f),
                                    contentColor = ElectricCyan
                                ),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .height(48.dp)
                                    .testTag("image_studio_inline_edit_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit generated image", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onUseGeneratedAsInput,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("image_studio_use_result_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", maxLines = 1)
                            }
                            Button(
                                onClick = { onSaveImage(promptText.ifBlank { "RaniAI" }) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MidnightIndigo
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("image_studio_save_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onShareImage(promptText.ifBlank { "Rani AI Image" }) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("image_studio_share_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share", maxLines = 1)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
