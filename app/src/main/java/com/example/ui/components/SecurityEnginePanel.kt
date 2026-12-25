package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.engine.ManagedServerSecurityStatus
import com.example.engine.SecurityEngineState
import com.example.engine.SecurityIncidentKind
import com.example.engine.SecurityWakeState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet

/**
 * UI panel for the 23rd engine: Security Engine.
 * Displays wake/sleep state, Copy + Read Aloud result card, owner voice enrollment & verification
 * (keeping live call & mic running), two-step login (password + OTP), unknown access alerts,
 * and auto-lockdown vs normal-error self-fix server controls.
 */
@Composable
fun SecurityEnginePanel(
    state: SecurityEngineState,
    isLiveCallActive: Boolean,
    lastDeliveredOtpPreview: String?,
    onEnrollOwnerVoice: () -> Unit,
    onVerifyVoiceAction: (actionLabel: String, isBigAction: Boolean, confirmed: Boolean) -> Unit,
    onSetupCredentials: (username: String, password: String) -> Unit,
    onBeginLogin: (username: String, password: String) -> Unit,
    onVerifyOtp: (otp: String) -> Unit,
    onReportUnknownAccess: (actor: String, deviceId: String, target: String, action: String) -> Unit,
    onHandleServerIncident: (serverId: String, description: String, kind: SecurityIncidentKind) -> Unit,
    onReleaseServerLockdown: (serverId: String, confirmed: Boolean) -> Unit,
    onPutToSleep: () -> Unit,
    onReadAloud: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copied by remember(state.lastResultText) { mutableStateOf(false) }

    var actionLabel by rememberSaveable { mutableStateOf("Send money transfer") }
    var bigActionConfirmed by rememberSaveable { mutableStateOf(false) }

    var usernameInput by rememberSaveable { mutableStateOf(state.ownerUsername) }
    var passwordInput by rememberSaveable { mutableStateOf("") }
    var otpInput by rememberSaveable { mutableStateOf("") }

    var alertActor by rememberSaveable { mutableStateOf("Unknown person") }
    var alertDevice by rememberSaveable { mutableStateOf("device-untrusted-09") }
    var alertTarget by rememberSaveable { mutableStateOf("main-server") }
    var alertAction by rememberSaveable { mutableStateOf("Attempted admin login") }

    var serverIdInput by rememberSaveable { mutableStateOf("api-server-1") }
    var incidentDescInput by rememberSaveable { mutableStateOf("Timeout spike") }
    var releaseConfirmed by rememberSaveable { mutableStateOf(false) }

    val isAwake = state.wakeState == SecurityWakeState.AWAKE
    val accentColor = if (state.lastResultWasAlert) CrimsonAlert else ElectricCyan

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Status Header + Wake Rule + Live Call preservation badge
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E)),
            border = BorderStroke(1.dp, (if (isAwake) EmeraldSuccess else NeonViolet).copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Security, contentDescription = "Security Engine", tint = ElectricCyan)
                        Column {
                            Text(
                                text = "23. Security Engine",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Owner: ${state.ownerName} • ${state.wakeState.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAwake) EmeraldSuccess else NeonViolet
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = (if (isAwake) EmeraldSuccess else NeonViolet).copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, if (isAwake) EmeraldSuccess else NeonViolet)
                    ) {
                        Text(
                            text = if (isAwake) "AWAKE" else "SLEEPING",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isAwake) EmeraldSuccess else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = state.lastWakeReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Live call status",
                            tint = if (isLiveCallActive) EmeraldSuccess else ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isLiveCallActive) "Live call & mic stay running" else "Mic stays free during checks",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLiveCallActive) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onPutToSleep,
                        modifier = Modifier.testTag("security_sleep_button")
                    ) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = "Sleep mode", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sleep")
                    }
                }
            }
        }

        // 2. Result Card with Copy & Read Aloud buttons
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161238)),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (state.lastResultWasAlert) "Security Alert Result" else "Security Result",
                    style = MaterialTheme.typography.titleSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
                SelectionContainer {
                    Text(
                        text = state.lastResultText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.testTag("security_result_text")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Security Engine Result", state.lastResultText))
                            copied = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MidnightIndigo
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_copy_result_button")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = "Copy result",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copied) "Copied" else "Copy", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onReadAloud(state.lastResultText) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_read_aloud_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read aloud",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Read Aloud")
                    }
                }
            }
        }

        // 3. Owner Voice Recognition (Azam only; save once; big action confirm)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = "Voice lock", tint = ElectricCyan)
                    Text(
                        text = "Owner Voice Recognition (${state.ownerName})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = state.ownerVoiceProfileSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Rejected unknown voices: ${state.rejectedVoiceCount} • Last match: ${(state.lastVoiceSimilarity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
                Button(
                    onClick = onEnrollOwnerVoice,
                    enabled = !state.ownerVoiceEnrolled,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("security_enroll_voice_button")
                ) {
                    Text(
                        text = if (state.ownerVoiceEnrolled) "Owner Voice Saved (Locked Once)" else "Save ${state.ownerName}'s Voice Sample",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedTextField(
                    value = actionLabel,
                    onValueChange = { actionLabel = it },
                    label = { Text("Action to check") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_action_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = bigActionConfirmed,
                        onCheckedChange = { bigActionConfirmed = it },
                        modifier = Modifier.testTag("security_big_action_confirm_checkbox")
                    )
                    Text(
                        text = "Owner confirms big action (e.g. send money)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onVerifyVoiceAction(actionLabel, false, true) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_verify_normal_button")
                    ) {
                        Text("Check Voice")
                    }
                    Button(
                        onClick = { onVerifyVoiceAction(actionLabel, true, bigActionConfirmed) },
                        colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_verify_big_action_button")
                    ) {
                        Text("Big Action Gate")
                    }
                }
            }
        }

        // 4. Two-Step Login (Strong Password + OTP + 5-Try Lockout + Injection Defense)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Two-step login", tint = ElectricCyan)
                    Text(
                        text = "Two-Step Login & Injection Guard",
                        style = MaterialTheme.typography.titleSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Failed tries: ${state.failedAttempts}/${state.maxFailedAttempts} • Blocked injections: ${state.blockedInjectionCount} • Session: ${if (state.isAuthenticatedSession) "Verified" else "Locked"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.failedAttempts >= state.maxFailedAttempts) CrimsonAlert else Color.White
                )
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_username_input")
                )
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Strong Password (12+ chars, Aa1!)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_password_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSetupCredentials(usernameInput, passwordInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_setup_password_button")
                    ) {
                        Text("Save Password")
                    }
                    Button(
                        onClick = { onBeginLogin(usernameInput, passwordInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MidnightIndigo),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_login_step1_button")
                    ) {
                        Text("Login & OTP", fontWeight = FontWeight.Bold)
                    }
                }
                if (lastDeliveredOtpPreview != null && state.otpActive) {
                    Text(
                        text = "One-time code (expires in 5 min): $lastDeliveredOtpPreview",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldSuccess,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = otpInput,
                        onValueChange = { otpInput = it },
                        label = { Text("6-digit OTP") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("security_otp_input")
                    )
                    Button(
                        onClick = { onVerifyOtp(otpInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = MidnightIndigo),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("security_verify_otp_button")
                    ) {
                        Text("Verify OTP", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 5. Unknown Person / Device Alert
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = "Alerts", tint = LotusCoral)
                    Text(
                        text = "Unknown Person / Device Alert",
                        style = MaterialTheme.typography.titleSmall,
                        color = LotusCoral,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = alertActor,
                        onValueChange = { alertActor = it },
                        label = { Text("Who") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = alertDevice,
                        onValueChange = { alertDevice = it },
                        label = { Text("Device ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = alertTarget,
                        onValueChange = { alertTarget = it },
                        label = { Text("App / Server") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = alertAction,
                        onValueChange = { alertAction = it },
                        label = { Text("What was tried") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = { onReportUnknownAccess(alertActor, alertDevice, alertTarget, alertAction) },
                    colors = ButtonDefaults.buttonColors(containerColor = LotusCoral, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("security_trigger_alert_button")
                ) {
                    Text("Report & Alert Owner Now", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 6. Auto Lockdown (Hack Only) vs Self-Fix (Normal Errors)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = "Server protection", tint = EmeraldSuccess)
                    Text(
                        text = "Auto Lockdown & Self-Fix",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldSuccess,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedTextField(
                    value = serverIdInput,
                    onValueChange = { serverIdInput = it },
                    label = { Text("Server ID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_server_id_input")
                )
                OutlinedTextField(
                    value = incidentDescInput,
                    onValueChange = { incidentDescInput = it },
                    label = { Text("Incident description") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_incident_desc_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onHandleServerIncident(serverIdInput, incidentDescInput, SecurityIncidentKind.NORMAL_ERROR)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_normal_error_button")
                    ) {
                        Text("Normal Error (Self-Fix)")
                    }
                    Button(
                        onClick = {
                            onHandleServerIncident(serverIdInput, incidentDescInput, SecurityIncidentKind.HACK_OR_TAKEOVER)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("security_hack_shutdown_button")
                    ) {
                        Text("Hack -> Shutdown", fontWeight = FontWeight.Bold)
                    }
                }

                if (state.servers.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = releaseConfirmed,
                            onCheckedChange = { releaseConfirmed = it }
                        )
                        Text(
                            text = "Confirm unlocking server (owner verified)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                    state.servers.values.forEach { srv ->
                        val isLocked = srv.status == ManagedServerSecurityStatus.SHUTDOWN
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1A153E),
                            border = BorderStroke(1.dp, if (isLocked) CrimsonAlert else EmeraldSuccess),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${srv.serverId} • ${srv.status.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isLocked) CrimsonAlert else EmeraldSuccess,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = srv.lastIncidentNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isLocked) {
                                    OutlinedButton(
                                        onClick = { onReleaseServerLockdown(srv.serverId, releaseConfirmed) },
                                        modifier = Modifier.testTag("security_unlock_${srv.serverId}")
                                    ) {
                                        Icon(Icons.Rounded.LockOpen, contentDescription = "Unlock server", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Unlock")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Recent Security Alerts Log
        if (state.alerts.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF120F2E))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = "Alerts log", tint = CrimsonAlert)
                        Text(
                            text = "Security Alerts Log (${state.alerts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    state.alerts.take(10).forEach { alert ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E1432),
                            border = BorderStroke(1.dp, (if (alert.triggeredShutdown) CrimsonAlert else LotusCoral).copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
