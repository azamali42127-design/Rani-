package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.AgencyRulesConfig
import com.example.engine.CustomerDealingState
import com.example.engine.CustomerFinderState
import com.example.engine.DealRulesConfig
import com.example.engine.RoomAdminState
import com.example.engine.RoomLanguage
import com.example.engine.RoomVoicesState
import com.example.engine.SecurityGuardState
import com.example.ai.QuotaCooldownState
import com.example.engine.EngineDiagnosticReport
import com.example.engine.EngineErrorAdvisor
import com.example.ui.components.EngineDiagnosticCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * Compact modal/screen hub for Engines 21..25:
 * 21. Security Guard & Owner Voice Lock
 * 22. Customer-Finding Engine
 * 23. Customer-Dealing Engine (editable Deal Rules)
 * 24. Room Voices Engine (up to 50 users)
 * 25. Room Admin & 24/7 Support (placeholder live-room connector + editable Agency Rules)
 */
@Composable
fun FiveNewEnginesPanel(
    securityState: SecurityGuardState,
    finderState: CustomerFinderState,
    dealingState: CustomerDealingState,
    roomVoicesState: RoomVoicesState,
    roomAdminState: RoomAdminState,
    onToggleVoiceLock: (Boolean) -> Unit,
    onEnrollVoiceSample: () -> Unit,
    onTestInjection: (String) -> Unit,
    onReleaseLockdown: (String) -> Unit,
    onRunCustomerFinder: (String) -> Unit,
    onAddManualLead: (platform: String, group: String, note: String) -> Unit,
    onSaveDealRules: (DealRulesConfig) -> Unit,
    onTestDealInquiry: (String) -> Unit,
    onAddRoomParticipant: (name: String, id: String, micNo: Int) -> Unit,
    onSimulateOverlapCallout: () -> Unit,
    onRegisterRoom: (roomIdOrLink: String, adminAccountId: String) -> Unit,
    onSaveAgencyRules: (AgencyRulesConfig) -> Unit,
    onSubmitSupportTicket: (roomId: String, lang: RoomLanguage, message: String) -> Unit,
    onClose: () -> Unit,
    engineDiagnostics: Map<String, EngineDiagnosticReport> = emptyMap(),
    quotaCooldown: QuotaCooldownState? = null,
    onSendErrorToRani: (EngineDiagnosticReport) -> Unit = {},
    onClearEngineDiagnostic: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Security", "Finder", "Dealing", "Voices", "Room Admin")

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF100E22),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("five_new_engines_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Engines 21–25",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_five_engines_panel")
                ) {
                    Text("Close")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

            val activeEngineKey = when (activeTab) {
                0 -> "security_guard"
                1 -> "customer_finder"
                2 -> "customer_dealing"
                3 -> "room_voices"
                else -> "room_admin"
            }
            EngineDiagnosticCard(
                engineTitle = EngineErrorAdvisor.titleFor(activeEngineKey),
                diagnostic = engineDiagnostics[activeEngineKey],
                quotaCooldown = quotaCooldown,
                onSendToRani = onSendErrorToRani,
                onClear = onClearEngineDiagnostic
            )

            when (activeTab) {
                0 -> SecurityGuardSection(
                    state = securityState,
                    onToggleVoiceLock = onToggleVoiceLock,
                    onEnrollVoiceSample = onEnrollVoiceSample,
                    onTestInjection = onTestInjection,
                    onReleaseLockdown = onReleaseLockdown
                )
                1 -> CustomerFinderSection(
                    state = finderState,
                    onRunSearch = onRunCustomerFinder,
                    onAddManual = onAddManualLead
                )
                2 -> CustomerDealingSection(
                    state = dealingState,
                    onSaveRules = onSaveDealRules,
                    onTestInquiry = onTestDealInquiry
                )
                3 -> RoomVoicesSection(
                    state = roomVoicesState,
                    onAddParticipant = onAddRoomParticipant,
                    onSimulateOverlap = onSimulateOverlapCallout
                )
                else -> RoomAdminSection(
                    state = roomAdminState,
                    onRegisterRoom = onRegisterRoom,
                    onSaveAgencyRules = onSaveAgencyRules,
                    onSubmitTicket = onSubmitSupportTicket
                )
            }
        }
    }
}

@Composable
private fun SecurityGuardSection(
    state: SecurityGuardState,
    onToggleVoiceLock: (Boolean) -> Unit,
    onEnrollVoiceSample: () -> Unit,
    onTestInjection: (String) -> Unit,
    onReleaseLockdown: (String) -> Unit
) {
    var injectionInput by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(state.lastStatusNote, style = MaterialTheme.typography.bodyMedium, color = ElectricCyan)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Owner Voice Lock (Azam sir only)", color = Color.White, modifier = Modifier.weight(1f))
            Switch(checked = state.ownerVoiceLockEnabled, onCheckedChange = onToggleVoiceLock)
        }
        Text(
            "Voiceprint samples: ${state.enrolledVoiceSampleCount}/3 • ${state.biometricEngineStatus}",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f)
        )
        Button(
            onClick = onEnrollVoiceSample,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Record Owner Voice Enrollment Sample")
        }
        OutlinedTextField(
            value = injectionInput,
            onValueChange = { injectionInput = it },
            label = { Text("Test login / DB input for injection") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = { if (injectionInput.isNotBlank()) onTestInjection(injectionInput) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Check Injection Guard (blocked: ${state.blockedInjectionCount})")
        }
        if (state.lockedServers.isNotEmpty()) {
            Text("Locked Servers (Auto Lockdown):", color = LotusCoral, fontWeight = FontWeight.Bold)
            state.lockedServers.forEach { serverId ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(serverId, color = LotusCoral)
                    OutlinedButton(onClick = { onReleaseLockdown(serverId) }) {
                        Text("Unlock")
                    }
                }
            }
        }
        state.alerts.take(4).forEach { alert ->
            Text(
                "• [${alert.severity.name}] ${alert.serverId}: ${alert.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = if (alert.autoLockedDown) LotusCoral else Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun CustomerFinderSection(
    state: CustomerFinderState,
    onRunSearch: (String) -> Unit,
    onAddManual: (String, String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(state.separationNote, style = MaterialTheme.typography.bodySmall, color = EmeraldSuccess)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Find groups / communities for…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { if (query.isNotBlank()) { onRunSearch(query.trim()); query = "" } },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Find Communities & Save Report")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = platform,
                onValueChange = { platform = it },
                label = { Text("Platform") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it },
                label = { Text("Group / Place") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedButton(
            onClick = {
                if (platform.isNotBlank() && groupName.isNotBlank()) {
                    onAddManual(platform, groupName, "Manual outreach lead")
                    platform = ""; groupName = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Add Target Place Manually")
        }
        Text("Found targets: ${state.communities.size}", color = Color.White, fontWeight = FontWeight.SemiBold)
        state.communities.take(6).forEach { lead ->
            Text("• [${lead.platform}] ${lead.groupOrCommunityName}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CustomerDealingSection(
    state: CustomerDealingState,
    onSaveRules: (DealRulesConfig) -> Unit,
    onTestInquiry: (String) -> Unit
) {
    var pitch by remember(state.rules) { mutableStateOf(state.rules.appPitchSummary) }
    var coinRate by remember(state.rules) { mutableStateOf(state.rules.coinRate) }
    var bonus by remember(state.rules) { mutableStateOf(state.rules.bonusPerCoins) }
    var reseller by remember(state.rules) { mutableStateOf(state.rules.resellerConditions) }
    var refund by remember(state.rules) { mutableStateOf(state.rules.refundPolicy) }
    var inquiry by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Fill in Deal Rules (Rani strictly obeys these & escalates anything beyond):", color = ElectricCyan, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = pitch, onValueChange = { pitch = it }, label = { Text("App Pitch") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = coinRate, onValueChange = { coinRate = it }, label = { Text("Coin Rate") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = bonus, onValueChange = { bonus = it }, label = { Text("Bonus per Coins") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = reseller, onValueChange = { reseller = it }, label = { Text("Reseller Conditions") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = refund, onValueChange = { refund = it }, label = { Text("Refund Policy") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                onSaveRules(
                    state.rules.copy(
                        appPitchSummary = pitch,
                        coinRate = coinRate,
                        bonusPerCoins = bonus,
                        resellerConditions = reseller,
                        refundPolicy = refund
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Deal Rules")
        }
        OutlinedTextField(
            value = inquiry,
            onValueChange = { inquiry = it },
            label = { Text("Test customer message") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = { if (inquiry.isNotBlank()) { onTestInquiry(inquiry); inquiry = "" } },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Test Reply / Escalation (${state.escalations.size} escalated)")
        }
    }
}

@Composable
private fun RoomVoicesSection(
    state: RoomVoicesState,
    onAddParticipant: (String, String, Int) -> Unit,
    onSimulateOverlap: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var uid by remember { mutableStateOf("") }
    var mic by remember { mutableStateOf("1") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Capacity: ${state.participants.size}/${state.capacityLimit} users",
            color = EmeraldSuccess,
            fontWeight = FontWeight.Bold
        )
        Text(state.lastFloorCallout, color = Color.White, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1.2f))
            OutlinedTextField(value = uid, onValueChange = { uid = it }, label = { Text("ID") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = mic, onValueChange = { mic = it }, label = { Text("Mic #") }, singleLine = true, modifier = Modifier.weight(0.7f))
        }
        Button(
            onClick = {
                val micNo = mic.toIntOrNull() ?: 1
                if (name.isNotBlank() && uid.isNotBlank()) {
                    onAddParticipant(name, uid, micNo)
                    name = ""; uid = ""; mic = (micNo + 1).toString()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Add Room Speaker")
        }
        OutlinedButton(onClick = onSimulateOverlap, modifier = Modifier.fillMaxWidth()) {
            Text("Call Active / Overlapping Speakers")
        }
    }
}

@Composable
private fun RoomAdminSection(
    state: RoomAdminState,
    onRegisterRoom: (String, String) -> Unit,
    onSaveAgencyRules: (AgencyRulesConfig) -> Unit,
    onSubmitTicket: (String, RoomLanguage, String) -> Unit
) {
    var roomLink by remember { mutableStateOf("") }
    var adminId by remember { mutableStateOf("rani_admin_01") }
    var ownerRoles by remember(state.agencyRules) { mutableStateOf(state.agencyRules.ownerAndAdminRoles) }
    var hostRoles by remember(state.agencyRules) { mutableStateOf(state.agencyRules.hostRolesAndRules) }
    var agentRoles by remember(state.agencyRules) { mutableStateOf(state.agencyRules.agentAndResellerRoles) }
    var roomRules by remember(state.agencyRules) { mutableStateOf(state.agencyRules.roomRulesAndBanPolicy) }
    var ticketMsg by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (state.connectorPlaceholderActive) "Placeholder Connector: Live room app not built yet." else "Live room connected.",
            color = if (state.connectorPlaceholderActive) NeonViolet else EmeraldSuccess,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold
        )
        Text(state.sharedBrainStatus, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = roomLink, onValueChange = { roomLink = it }, label = { Text("Room ID or Link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = adminId, onValueChange = { adminId = it }, label = { Text("Rani Admin Account ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { if (roomLink.isNotBlank()) { onRegisterRoom(roomLink, adminId); roomLink = "" } },
            colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Add Room (1 admin account • shared brain)")
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        Text("Editable Agency Roles & Rules (Urdu/EN/AR/ZH/FIL):", color = ElectricCyan, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = ownerRoles, onValueChange = { ownerRoles = it }, label = { Text("Owner / Admin Roles") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = hostRoles, onValueChange = { hostRoles = it }, label = { Text("Host Roles & Rules") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = agentRoles, onValueChange = { agentRoles = it }, label = { Text("Agent / Reseller Roles") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = roomRules, onValueChange = { roomRules = it }, label = { Text("Room Rules & Ban Policy") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            onClick = {
                onSaveAgencyRules(
                    state.agencyRules.copy(
                        ownerAndAdminRoles = ownerRoles,
                        hostRolesAndRules = hostRoles,
                        agentAndResellerRoles = agentRoles,
                        roomRulesAndBanPolicy = roomRules
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Agency Rules")
        }
        OutlinedTextField(value = ticketMsg, onValueChange = { ticketMsg = it }, label = { Text("24/7 Support / Complaint") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            onClick = {
                if (ticketMsg.isNotBlank()) {
                    onSubmitTicket(state.managedRooms.firstOrNull()?.roomId ?: "placeholder_room", RoomLanguage.URDU, ticketMsg)
                    ticketMsg = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Submit Support Ticket (${state.supportTickets.size})")
        }
    }
}
