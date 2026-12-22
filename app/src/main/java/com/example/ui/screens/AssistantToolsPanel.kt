package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.AssistantToolsSuiteState
import com.example.engine.PendingBigActionApproval
import com.example.engine.ReplyDraftItem
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SaffronGold

/**
 * Hub Panel 21: Complete Voice Assistant Tools Suite (Part 2 Tools 5..13 + Big Action Gate).
 */
@Composable
fun AssistantToolsPanel(
    state: AssistantToolsSuiteState,
    pendingBigAction: PendingBigActionApproval?,
    totalDrivingDistanceKm: Double,
    onConfirmBigAction: () -> Unit,
    onDismissBigAction: () -> Unit,
    onRunMorningBrief: (String) -> Unit,
    onDraftStyledReply: (recipient: String, incomingMsg: String, hint: String) -> Unit,
    onApproveSendReply: (ReplyDraftItem) -> Unit,
    onAddFollowUpPromise: (person: String, promise: String, hours: Int) -> Unit,
    onCompleteFollowUpPromise: (String) -> Unit,
    onDrivingVoiceAction: (action: String, sender: String, text: String) -> Unit,
    onScreenUnknownCall: (caller: String, reason: String) -> Unit,
    onTranslateSpeechHiUrEn: (text: String, targetLang: String) -> Unit,
    onAddCalendarReminder: (title: String, minutesHint: String) -> Unit,
    onAddMaintenanceReminder: (vehicle: String, taskTitle: String, intervalKm: Int) -> Unit,
    onMarkMaintenanceDone: (String) -> Unit,
    onAddVoiceNote: (title: String, transcript: String) -> Unit,
    onAddDailyAccount: (title: String, amount: Double, isIncome: Boolean) -> Unit
) {
    var routeHint by rememberSaveable { mutableStateOf("") }
    var draftRecipient by rememberSaveable { mutableStateOf("") }
    var draftIncoming by rememberSaveable { mutableStateOf("") }
    var promisePerson by rememberSaveable { mutableStateOf("") }
    var promiseText by rememberSaveable { mutableStateOf("") }
    var screenCaller by rememberSaveable { mutableStateOf("") }
    var screenReason by rememberSaveable { mutableStateOf("") }
    var translateInput by rememberSaveable { mutableStateOf("") }
    var translateTarget by rememberSaveable { mutableStateOf("Urdu") }
    var calTitle by rememberSaveable { mutableStateOf("") }
    var calMins by rememberSaveable { mutableStateOf("30") }
    var maintVehicle by rememberSaveable { mutableStateOf("My Bike / Car") }
    var maintTask by rememberSaveable { mutableStateOf("Engine Oil Change") }
    var noteTitle by rememberSaveable { mutableStateOf("") }
    var noteBody by rememberSaveable { mutableStateOf("") }
    var accountTitle by rememberSaveable { mutableStateOf("") }
    var accountAmount by rememberSaveable { mutableStateOf("") }

    if (pendingBigAction != null) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2B1C10)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, SaffronGold, RoundedCornerShape(20.dp))
                .testTag("pending_big_action_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = "Confirm big action", tint = SaffronGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = pendingBigAction.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = SaffronGold,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(text = pendingBigAction.description, style = MaterialTheme.typography.bodySmall, color = Color.White)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onConfirmBigAction,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("big_action_confirm_button")
                    ) {
                        Text("Yes sir, Confirm", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDismissBigAction,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("big_action_dismiss_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }

    // 5. Morning Brief
    ToolSectionCard(title = "5. Morning Brief (Weather, Route, Alerts & Tasks)", icon = Icons.Rounded.WbSunny, accent = SaffronGold) {
        OutlinedTextField(
            value = routeHint,
            onValueChange = { routeHint = it },
            label = { Text("Commute / Route (optional)") },
            placeholder = { Text("e.g., Lahore Ring Road to Gulberg") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { onRunMorningBrief(routeHint) },
            colors = ButtonDefaults.buttonColors(containerColor = SaffronGold, contentColor = MidnightIndigo),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_morning_brief_button")
        ) {
            Icon(Icons.Rounded.WbSunny, contentDescription = "Speak Morning Brief")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Speak Morning Brief", fontWeight = FontWeight.Bold)
        }
        Text(text = state.lastMorningBrief, style = MaterialTheme.typography.bodySmall, color = Color.White)
    }

    // 6. Reply Drafts in Sir's Style
    ToolSectionCard(title = "6. Reply Drafts in Your Style (Asks Before Sending)", icon = Icons.Rounded.EditNote, accent = ElectricCyan) {
        OutlinedTextField(
            value = draftRecipient,
            onValueChange = { draftRecipient = it },
            label = { Text("Recipient name") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = draftIncoming,
            onValueChange = { draftIncoming = it },
            label = { Text("Incoming message") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onDraftStyledReply(
                    draftRecipient.ifBlank { "Contact" },
                    draftIncoming.ifBlank { "Can we meet today?" },
                    ""
                )
                draftIncoming = ""
            },
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_draft_reply_button")
        ) {
            Text("Draft Reply in My Style", fontWeight = FontWeight.Bold)
        }
        state.replyDrafts.take(4).forEach { draft ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF100E28),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "To: ${draft.recipient} • ${draft.status}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = draft.draftedReply, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    if (draft.status == "Awaiting Approval") {
                        Button(
                            onClick = { onApproveSendReply(draft) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("tool_send_draft_${draft.id}")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Approve and send reply")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Approve & Send", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // 7. Follow-up Reminders (Promises)
    ToolSectionCard(title = "7. Follow-Up Reminders (Promises Made)", icon = Icons.Rounded.Handshake, accent = EmeraldSuccess) {
        OutlinedTextField(
            value = promisePerson,
            onValueChange = { promisePerson = it },
            label = { Text("Person name") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = promiseText,
            onValueChange = { promiseText = it },
            label = { Text("What you promised") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onAddFollowUpPromise(promisePerson.ifBlank { "Friend" }, promiseText.ifBlank { "Call back" }, 4)
                promisePerson = ""
                promiseText = ""
            },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_add_promise_button")
        ) {
            Text("Save Follow-Up Promise", fontWeight = FontWeight.Bold)
        }
        state.followUpPromises.take(5).forEach { p ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${p.personName} (${p.dueLabel})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (p.completed) EmeraldSuccess else SaffronGold
                    )
                    Text(text = p.promiseText, style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
                if (!p.completed) {
                    OutlinedButton(
                        onClick = { onCompleteFollowUpPromise(p.id) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Mark promise done", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Done")
                    }
                }
            }
        }
    }

    // 8. Driving Mode Voice & 9. Call Screening
    ToolSectionCard(title = "8 & 9. Driving Voice & Call Screening", icon = Icons.Rounded.DirectionsCar, accent = NeonViolet) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onDrivingVoiceAction(if (state.drivingVoiceActive) "off" else "on", "", "") },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.drivingVoiceActive) EmeraldSuccess else NeonViolet,
                    contentColor = if (state.drivingVoiceActive) MidnightIndigo else Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("tool_driving_voice_toggle")
            ) {
                Text(if (state.drivingVoiceActive) "Driving Voice ON" else "Enable Driving Voice", fontWeight = FontWeight.Bold)
            }
        }
        Text(text = state.lastDrivingAnnouncement, style = MaterialTheme.typography.bodySmall, color = Color.White)

        OutlinedTextField(
            value = screenCaller,
            onValueChange = { screenCaller = it },
            label = { Text("Unknown caller label / number") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = screenReason,
            onValueChange = { screenReason = it },
            label = { Text("Why they are calling") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onScreenUnknownCall(screenCaller.ifBlank { "Unknown Caller" }, screenReason.ifBlank { "Delivery at gate" })
                screenCaller = ""
                screenReason = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_screen_call_button")
        ) {
            Icon(Icons.Rounded.Call, contentDescription = "Screen Unknown Call")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Screen Unknown Call", fontWeight = FontWeight.Bold)
        }
        state.callScreenLogs.take(3).forEach { log ->
            Text(
                text = "• ${log.callerLabel}: ${log.recommendation}",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
        }
    }

    // 10. Live Translation (HI / UR / EN) & 11. Calendar & Reminders
    ToolSectionCard(title = "10 & 11. Live Translation & Calendar", icon = Icons.Rounded.Translate, accent = ElectricCyan) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Urdu", "Hindi", "English").forEach { lang ->
                FilterChip(
                    selected = translateTarget == lang,
                    onClick = { translateTarget = lang },
                    label = { Text(lang) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = MidnightIndigo
                    )
                )
            }
        }
        OutlinedTextField(
            value = translateInput,
            onValueChange = { translateInput = it },
            label = { Text("Speech to translate (HI / UR / EN)") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onTranslateSpeechHiUrEn(translateInput, translateTarget)
                translateInput = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_translate_speech_button")
        ) {
            Icon(Icons.Rounded.Translate, contentDescription = "Translate & Speak")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Translate to $translateTarget & Speak", fontWeight = FontWeight.Bold)
        }
        if (state.lastSpeechTranslation.isNotBlank()) {
            Text(text = state.lastSpeechTranslation, style = MaterialTheme.typography.bodySmall, color = EmeraldSuccess)
        }

        OutlinedTextField(
            value = calTitle,
            onValueChange = { calTitle = it },
            label = { Text("Calendar / Reminder Title") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = calMins,
            onValueChange = { calMins = it },
            label = { Text("In minutes") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = {
                onAddCalendarReminder(calTitle.ifBlank { "Meeting with sir" }, calMins.ifBlank { "30" })
                calTitle = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_add_calendar_button")
        ) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Add Calendar Reminder")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Calendar Reminder")
        }
    }

    // 12. Trip Log & Maintenance Reminders
    ToolSectionCard(
        title = "12. Vehicle Maintenance (${String.format(java.util.Locale.US, "%.1f", totalDrivingDistanceKm)} km logged)",
        icon = Icons.Rounded.Build,
        accent = SaffronGold
    ) {
        OutlinedTextField(value = maintVehicle, onValueChange = { maintVehicle = it }, label = { Text("Vehicle") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = maintTask, onValueChange = { maintTask = it }, label = { Text("Service task") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { onAddMaintenanceReminder(maintVehicle, maintTask, 1000) },
            colors = ButtonDefaults.buttonColors(containerColor = SaffronGold, contentColor = MidnightIndigo),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_add_maint_button")
        ) {
            Text("Set +1000 km Maintenance Reminder", fontWeight = FontWeight.Bold)
        }
        state.maintenanceReminders.take(4).forEach { m ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${m.vehicleLabel}: ${m.taskTitle} @ ${m.dueAtKm.toInt()} km",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (m.completed) EmeraldSuccess else Color.White,
                    modifier = Modifier.weight(1f)
                )
                if (!m.completed) {
                    OutlinedButton(onClick = { onMarkMaintenanceDone(m.id) }, modifier = Modifier.height(48.dp)) {
                        Text("Done")
                    }
                }
            }
        }
    }

    // 13. Voice Notes & Daily Accounts
    ToolSectionCard(title = "13. Voice Notes & Daily Accounts", icon = Icons.Rounded.AccountBalanceWallet, accent = EmeraldSuccess) {
        OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Voice note title") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = noteBody, onValueChange = { noteBody = it }, label = { Text("Voice note text") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            onClick = {
                onAddVoiceNote(noteTitle, noteBody)
                noteTitle = ""
                noteBody = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("tool_add_voice_note_button")
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = "Save Voice Note")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save Voice Note")
        }

        OutlinedTextField(value = accountTitle, onValueChange = { accountTitle = it }, label = { Text("Account entry label") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = accountAmount, onValueChange = { accountAmount = it }, label = { Text("Amount") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val amt = accountAmount.toDoubleOrNull() ?: 0.0
                    onAddDailyAccount(accountTitle.ifBlank { "Income" }, amt, true)
                    accountTitle = ""
                    accountAmount = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("tool_add_income_button")
            ) {
                Text("+ Income", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    val amt = accountAmount.toDoubleOrNull() ?: 0.0
                    onAddDailyAccount(accountTitle.ifBlank { "Expense" }, amt, false)
                    accountTitle = ""
                    accountAmount = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = Color.White),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("tool_add_expense_button")
            ) {
                Text("- Expense", fontWeight = FontWeight.Bold)
            }
        }
        val incomeSum = state.dailyAccounts.filter { it.isIncome }.sumOf { it.amount }
        val expenseSum = state.dailyAccounts.filter { !it.isIncome }.sumOf { it.amount }
        Text(
            text = "Balance: ${(incomeSum - expenseSum).toInt()} (In: ${incomeSum.toInt()} • Out: ${expenseSum.toInt()}) • Notes: ${state.voiceNotes.size}",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan
        )
    }
}

@Composable
private fun ToolSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141134)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, Brush.horizontalGradient(listOf(accent.copy(alpha = 0.65f), NeonViolet.copy(alpha = 0.4f))), RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = title, tint = accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}
