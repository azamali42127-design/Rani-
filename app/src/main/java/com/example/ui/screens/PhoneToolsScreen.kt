package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ai.LiveSearchResult
import com.example.auth.AuthUserProfile
import com.example.data.NoteChecklistEntity
import com.example.data.PersonalMemoryEntity
import com.example.data.RaniLanguage
import com.example.data.RaniSettings
import com.example.data.SmartHomeDeviceEntity
import com.example.service.RaniNotificationListenerService
import com.example.service.WhatsAppMessagePreview
import com.example.ui.components.AccountSignInCard

@Composable
fun PhoneToolsScreen(
    settings: RaniSettings,
    whatsappMessages: List<WhatsAppMessagePreview>,
    liveSearchResult: LiveSearchResult?,
    isLiveSearching: Boolean,
    onSelectLanguage: (RaniLanguage) -> Unit,
    onToggleAutoLanguageSwitch: (Boolean) -> Unit,
    onToggleAlwaysListening: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit = {},
    onToggleDriveMode: (Boolean) -> Unit,
    onPerformGoogleSearch: (String) -> Unit,
    onMakeCall: (String) -> Unit,
    onNavigateMaps: (String) -> Unit,
    onSearchPlacesMaps: (String) -> Unit = {},
    onOpenCamera: () -> Unit,
    onOpenImageStudio: () -> Unit,
    onSendWhatsApp: (String, String) -> Unit,
    onReadWhatsAppAloud: () -> Unit,
    onSetAlarm: (String, String) -> Unit,
    onSetReminder: (String, String) -> Unit,
    onRequestPermissions: () -> Unit,
    onStartLiveCall: () -> Unit,
    memories: List<PersonalMemoryEntity> = emptyList(),
    notesChecklists: List<NoteChecklistEntity> = emptyList(),
    smartHomeDevices: List<SmartHomeDeviceEntity> = emptyList(),
    flashlightEnabled: Boolean = false,
    onSaveMemory: (String, String) -> Unit = { _, _ -> },
    onDeleteMemory: (Long) -> Unit = {},
    onAddNoteOrChecklist: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onToggleNoteCompleted: (NoteChecklistEntity) -> Unit = {},
    onDeleteNote: (Long) -> Unit = {},
    onAddSmartHomeDevice: (String, String, String) -> Unit = { _, _, _ -> },
    onToggleSmartHomeDevice: (SmartHomeDeviceEntity) -> Unit = {},
    onDeleteSmartHomeDevice: (Long) -> Unit = {},
    onDeviceControl: (String) -> Unit = {},
    authUser: AuthUserProfile? = null,
    isGoogleAuthLoading: Boolean = false,
    onGoogleSignInClick: () -> Unit = {},
    onEmailSignInClick: () -> Unit = {},
    onMobileSignInClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSignOutClick: () -> Unit = {},
    drivingState: com.example.engine.DrivingTelemetryState = com.example.engine.DrivingTelemetryState(),
    onRequestLocationPermission: () -> Unit = {},
    onStartDrivingTrip: (String) -> Unit = {},
    onStopDrivingTrip: () -> Unit = {},
    onAddManualDistanceKm: (Double) -> Unit = {},
    onSaveDrivingFuelConfig: (Double, Double) -> Unit = { _, _ -> },
    onLogDrivingExpense: (com.example.engine.DrivingExpenseCategory, Double, Double, Double, String) -> Unit = { _, _, _, _, _ -> },
    onDeleteDrivingExpense: (Long) -> Unit = {},
    onDeleteDrivingTrip: (Long) -> Unit = {},
    onGenerateDrivingReport: () -> String = { "" },
    onSpeakText: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var notifListenerEnabled by remember {
        mutableStateOf(RaniNotificationListenerService.isNotificationAccessEnabled(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifListenerEnabled = RaniNotificationListenerService.isNotificationAccessEnabled(context)
    }

    var callTarget by remember { mutableStateOf("") }
    var mapsDest by remember { mutableStateOf("") }
    var googleSearchText by remember { mutableStateOf("") }
    var waRecipient by remember { mutableStateOf("") }
    var waBody by remember { mutableStateOf("") }
    var alarmTime by remember { mutableStateOf("07:00") }
    var reminderMinutes by remember { mutableStateOf("15") }
    var memTitle by remember { mutableStateOf("") }
    var memContent by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var noteIsChecklist by remember { mutableStateOf(true) }
    var smartName by remember { mutableStateOf("") }
    var smartRoom by remember { mutableStateOf("Living Room") }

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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Phone & Drive Tools",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Launch calls, Maps, Camera, Image Studio, WhatsApp, and alarms with voice or one tap",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Account & Sign-In Section (Google Sign-In, Email, Mobile Number)
            AccountSignInCard(
                authUser = authUser,
                isGoogleLoading = isGoogleAuthLoading,
                onGoogleSignInClick = onGoogleSignInClick,
                onEmailClick = onEmailSignInClick,
                onMobileClick = onMobileSignInClick,
                onAccountDetailsClick = onAccountClick,
                onSignOutClick = onSignOutClick
            )

            // 0. Language Selector Card
            ToolCard(
                title = "Language Settings",
                icon = Icons.Rounded.Translate
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RaniLanguage.entries.forEach { option ->
                        FilterChip(
                            selected = settings.language == option,
                            onClick = { onSelectLanguage(option) },
                            modifier = Modifier.testTag("tools_lang_${option.name}"),
                            label = { Text("${option.nativeName} (${option.bcp47Tag})") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Auto Language Switch (English / Hindi / Urdu)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.autoLanguageSwitch,
                        onCheckedChange = onToggleAutoLanguageSwitch,
                        modifier = Modifier.testTag("tools_auto_language_switch")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Always Listening Mode",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.alwaysListeningEnabled,
                        onCheckedChange = onToggleAlwaysListening,
                        modifier = Modifier.testTag("tools_always_listening_switch")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Wake Word (“Hey Rani” / “اے رانی”)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = onToggleWakeWord,
                        modifier = Modifier.testTag("tools_wake_word_switch")
                    )
                }
            }

            // AI Image Studio Card (Create & Add/Edit Photos)
            ToolCard(
                title = "AI Image Studio (Create & Edit Photos)",
                icon = Icons.Rounded.AutoFixHigh
            ) {
                Button(
                    onClick = onOpenImageStudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tools_image_studio_button")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Image Studio")
                }
            }

            // Live Call with Camera & Screen Share Card
            ToolCard(
                title = "Live Call (Camera & Screen Share)",
                icon = Icons.Rounded.VideoCall
            ) {
                Button(
                    onClick = onStartLiveCall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tools_live_call_button")
                ) {
                    Icon(Icons.Rounded.VideoCall, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Rani Live Call")
                }
            }

            // Google Live Search Card (Weather, News & Real-Time Info)
            ToolCard(
                title = "Google Live Search (Weather & News)",
                icon = Icons.Rounded.Search
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = googleSearchText,
                        onValueChange = { googleSearchText = it },
                        label = { Text("Weather, news, or live query") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tools_google_search_input")
                    )
                    Button(
                        onClick = { onPerformGoogleSearch(googleSearchText) },
                        enabled = !isLiveSearching && googleSearchText.isNotBlank(),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("tools_google_search_button")
                    ) {
                        if (isLiveSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Search")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val q = "Today's live weather forecast"
                        googleSearchText = q
                        onPerformGoogleSearch(q)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tools_weather_quick_button")
                ) {
                    Icon(Icons.Rounded.WbSunny, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check Live Weather Now")
                }
                if (liveSearchResult != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = liveSearchResult.answerText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 1. Driving Mode Card
            ToolCard(
                title = "Driving Mode",
                icon = Icons.Rounded.DirectionsCar
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Keep active in background and keep screen awake",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.driveModeEnabled,
                        onCheckedChange = onToggleDriveMode,
                        modifier = Modifier.testTag("tools_drive_mode_switch")
                    )
                }
            }

            // 1b. Driving Telemetry & Expenses Engine Card
            DrivingTelemetrySection(
                state = drivingState,
                onRequestLocationPermission = onRequestLocationPermission,
                onStartTrip = onStartDrivingTrip,
                onStopTrip = onStopDrivingTrip,
                onAddManualDistanceKm = onAddManualDistanceKm,
                onSaveFuelConfig = onSaveDrivingFuelConfig,
                onLogExpense = onLogDrivingExpense,
                onDeleteExpense = onDeleteDrivingExpense,
                onDeleteTrip = onDeleteDrivingTrip,
                onGenerateReport = onGenerateDrivingReport,
                onSpeakReport = onSpeakText,
                onOpenMapsPlaces = onSearchPlacesMaps
            )

            // 2. Phone Call Card
            ToolCard(title = "Phone Calls", icon = Icons.Rounded.Call) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = callTarget,
                        onValueChange = { callTarget = it },
                        label = { Text("Name or phone number") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("call_target_input")
                    )
                    Button(
                        onClick = { onMakeCall(callTarget) },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("make_call_button")
                    ) {
                        Text("Call")
                    }
                }
            }

            // 3. Google Maps Navigation & Local Places Card
            ToolCard(title = "Google Maps & Local Places", icon = Icons.Rounded.Map) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mapsDest,
                        onValueChange = { mapsDest = it },
                        label = { Text("Place, address or 'coffee near me'") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("maps_dest_input")
                    )
                    Button(
                        onClick = { onNavigateMaps(mapsDest) },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("start_maps_button")
                    ) {
                        Text("Route")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onSearchPlacesMaps(mapsDest.ifBlank { "restaurants and pharmacy near me" }) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("search_places_maps_button")
                ) {
                    Icon(Icons.Rounded.Place, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Find Local Places on Maps")
                }
            }

            // 3b. Device Controls (Flashlight, Volume, Wi-Fi, Bluetooth)
            ToolCard(title = "Device Controls", icon = Icons.Rounded.SettingsApplications) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = flashlightEnabled,
                        onClick = { onDeviceControl("flashlight_toggle") },
                        modifier = Modifier.testTag("device_flashlight_chip"),
                        label = { Text(if (flashlightEnabled) "Flashlight ON" else "Flashlight") },
                        leadingIcon = {
                            Icon(
                                if (flashlightEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onDeviceControl("volume_up") },
                        modifier = Modifier.testTag("device_vol_up_chip"),
                        label = { Text("Vol +") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onDeviceControl("volume_down") },
                        modifier = Modifier.testTag("device_vol_down_chip"),
                        label = { Text("Vol -") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onDeviceControl("wifi") },
                        modifier = Modifier.testTag("device_wifi_chip"),
                        label = { Text("Wi-Fi") },
                        leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onDeviceControl("bluetooth") },
                        modifier = Modifier.testTag("device_bluetooth_chip"),
                        label = { Text("Bluetooth") },
                        leadingIcon = { Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            // 3c. Smart Home Automation Card
            ToolCard(title = "Smart Home Automation", icon = Icons.Rounded.Home) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = smartName,
                        onValueChange = { smartName = it },
                        label = { Text("Device (e.g. Living Light, AC)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("smart_home_name_input")
                    )
                    IconButton(
                        onClick = {
                            if (smartName.isNotBlank()) {
                                onAddSmartHomeDevice(smartName, smartRoom, "Switch")
                                smartName = ""
                            }
                        },
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("smart_home_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Smart Device")
                    }
                }
                if (smartHomeDevices.isEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Add a smart light, AC, fan, or say “Turn on living room light” by voice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    smartHomeDevices.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, style = MaterialTheme.typography.titleSmall)
                                Text(dev.room, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = dev.isOn,
                                onCheckedChange = { onToggleSmartHomeDevice(dev) }
                            )
                            IconButton(
                                onClick = { onDeleteSmartHomeDevice(dev.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete smart device")
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onDeviceControl("home") },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Open Google Home / Device App")
                }
            }

            // 3d. Personal Memory Card
            ToolCard(title = "Personal Memory", icon = Icons.Rounded.Bookmark) {
                OutlinedTextField(
                    value = memTitle,
                    onValueChange = { memTitle = it },
                    label = { Text("Topic (e.g. Wi-Fi, Parking spot)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("memory_title_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = memContent,
                        onValueChange = { memContent = it },
                        label = { Text("Detail to remember") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("memory_content_input")
                    )
                    Button(
                        onClick = {
                            if (memContent.isNotBlank() || memTitle.isNotBlank()) {
                                onSaveMemory(memTitle.ifBlank { "Memory" }, memContent.ifBlank { memTitle })
                                memTitle = ""
                                memContent = ""
                            }
                        },
                        modifier = Modifier.height(54.dp).testTag("memory_save_button")
                    ) {
                        Text("Save")
                    }
                }
                memories.take(8).forEach { mem ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mem.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(mem.content, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { onDeleteMemory(mem.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete memory")
                        }
                    }
                }
            }

            // 3e. Notes & Checklists Card
            ToolCard(title = "Notes & Checklists", icon = Icons.Rounded.CheckBox) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = noteIsChecklist,
                        onClick = { noteIsChecklist = true },
                        label = { Text("Checklist") }
                    )
                    FilterChip(
                        selected = !noteIsChecklist,
                        onClick = { noteIsChecklist = false },
                        label = { Text("Note") }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text(if (noteIsChecklist) "Add checklist task…" else "Write a quick note…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("note_checklist_input")
                    )
                    Button(
                        onClick = {
                            if (noteTitle.isNotBlank()) {
                                onAddNoteOrChecklist(noteTitle, "", noteIsChecklist)
                                noteTitle = ""
                            }
                        },
                        modifier = Modifier.height(54.dp).testTag("note_checklist_add_button")
                    ) {
                        Text("Add")
                    }
                }
                notesChecklists.take(10).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onToggleNoteCompleted(item) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (item.isCompleted) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = "Toggle item done",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            )
                            if (item.body.isNotBlank()) {
                                Text(item.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { onDeleteNote(item.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete note")
                        }
                    }
                }
            }

            // 4. Camera Launcher Card
            ToolCard(title = "Camera", icon = Icons.Rounded.CameraAlt) {
                Button(
                    onClick = onOpenCamera,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_camera_tool_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Rani AI Camera")
                }
            }

            // 5. WhatsApp Read & Send Card
            ToolCard(title = "WhatsApp Messages (Read & Send)", icon = Icons.AutoMirrored.Rounded.Chat) {
                if (!notifListenerEnabled) {
                    Text(
                        text = "Enable Notification Access to hear incoming WhatsApp messages:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            RaniNotificationListenerService.openNotificationAccessSettings(context)
                        },
                        modifier = Modifier.testTag("enable_whatsapp_reader_button")
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enable Notification Access")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Unread messages: ${whatsappMessages.size}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedButton(
                            onClick = onReadWhatsAppAloud,
                            modifier = Modifier.testTag("read_whatsapp_aloud_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Read Aloud")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = waRecipient,
                    onValueChange = { waRecipient = it },
                    label = { Text("Recipient (name / number)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waBody,
                        onValueChange = { waBody = it },
                        label = { Text("Write message") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSendWhatsApp(waRecipient, waBody) },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("send_whatsapp_button")
                    ) {
                        Text("Send")
                    }
                }
            }

            // 6. Alarms & Reminders Card
            ToolCard(title = "Alarms & Reminders", icon = Icons.Rounded.Alarm) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = alarmTime,
                        onValueChange = { alarmTime = it },
                        label = { Text("Time (HH:MM)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSetAlarm(alarmTime, "Rani AI Alarm") },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("set_alarm_button")
                    ) {
                        Text("Set Alarm")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reminderMinutes,
                        onValueChange = { reminderMinutes = it },
                        label = { Text("Remind in minutes") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onSetReminder(reminderMinutes, "Rani AI Reminder") },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("set_reminder_button")
                    ) {
                        Text("Set Reminder")
                    }
                }
            }

            // 7. Permissions Card
            ToolCard(title = "App Permissions", icon = Icons.Rounded.Security) {
                OutlinedButton(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("review_permissions_button")
                ) {
                    Text("Review Mic, Camera, Call & Location Permissions")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ToolCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
