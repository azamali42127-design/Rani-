package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.AssistantToolsSuiteState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SaffronGold

@Composable
fun LiveTranslationHubPanel(
    state: AssistantToolsSuiteState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectSourceLanguage: (String) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onSwapLanguages: () -> Unit,
    onTranslateSpeechNow: (String, String, String) -> Unit,
    onTriggerRaniTranslateVoice: () -> Unit
) {
    val languages = listOf("Hindi", "Urdu", "English")
    var sampleSpeech by rememberSaveable { mutableStateOf("") }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                Brush.horizontalGradient(listOf(ElectricCyan.copy(alpha = 0.6f), NeonViolet.copy(alpha = 0.6f))),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Live Translation",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Live Translation (HI • UR • EN)",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (state.liveTranslateEnabled) {
                            "${state.liveTranslateModelLabel} • Active"
                        } else {
                            "${state.liveTranslateModelLabel} • Asleep until asked"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.liveTranslateEnabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = state.liveTranslateEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("hub_translate_enabled_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MidnightIndigo,
                        checkedTrackColor = EmeraldSuccess
                    )
                )
            }

            if (state.liveTranslateDrivingMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF103742)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "Driving Mode Active",
                            tint = SaffronGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Driving Mode ON — short & clear spoken translations",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }

            // Two Languages + Swap Row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1A143C)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "From Language",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.liveTranslateSource,
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("hub_translate_source_label")
                            )
                        }

                        IconButton(
                            onClick = onSwapLanguages,
                            modifier = Modifier.testTag("hub_translate_swap_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Swap languages",
                                tint = SaffronGold,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "To Language",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.liveTranslateTarget,
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldSuccess,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("hub_translate_target_label")
                            )
                        }
                    }

                    Text(
                        text = "Speak Language (From)",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = state.liveTranslateSource.equals(lang, ignoreCase = true),
                                onClick = { onSelectSourceLanguage(lang) },
                                modifier = Modifier.testTag("hub_translate_from_${lang.lowercase()}"),
                                label = { Text(lang) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan,
                                    selectedLabelColor = MidnightIndigo
                                )
                            )
                        }
                    }

                    Text(
                        text = "Translate Into (To)",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = state.liveTranslateTarget.equals(lang, ignoreCase = true),
                                onClick = { onSelectTargetLanguage(lang) },
                                modifier = Modifier.testTag("hub_translate_to_${lang.lowercase()}"),
                                label = { Text(lang) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldSuccess,
                                    selectedLabelColor = MidnightIndigo
                                )
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = sampleSpeech,
                onValueChange = { sampleSpeech = it },
                placeholder = { Text("Enter Hindi / Urdu / English speech to translate…") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hub_translate_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onTranslateSpeechNow(
                            sampleSpeech,
                            state.liveTranslateTarget,
                            state.liveTranslateSource
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hub_translate_speak_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MidnightIndigo
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Translate & Speak", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onTriggerRaniTranslateVoice,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hub_translate_wake_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Say \"Rani, translate\"", maxLines = 1)
                }
            }

            if (state.lastSpeechTranslation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0E2936)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Latest Spoken Translation",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = state.lastSpeechTranslation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
