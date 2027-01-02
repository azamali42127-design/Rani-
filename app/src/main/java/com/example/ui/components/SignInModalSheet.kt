package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.IntentFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.auth.AuthUserProfile
import com.example.auth.RaniAuthManager
import com.example.auth.RaniSmsRetrieverReceiver
import com.example.auth.RaniSsoSessionStore
import com.example.auth.SmsRetrieverHelper
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LotusCoral
import com.example.ui.theme.MidnightIndigo
import com.example.ui.theme.NeonViolet
import com.google.android.gms.auth.api.phone.SmsRetriever

enum class AuthDialogTab {
    OVERVIEW,
    EMAIL,
    MOBILE
}

/**
 * Compact Neon HUD Sign-In Bar showing all 3 requested sign-in buttons
 * (Google Sign-In, Email, Mobile Number) or signed-in user status + Sign Out.
 */
@Composable
fun AccountSignInCard(
    authUser: AuthUserProfile?,
    isGoogleLoading: Boolean,
    onGoogleSignInClick: () -> Unit,
    onEmailClick: () -> Unit,
    onMobileClick: () -> Unit,
    onAccountDetailsClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF120F2E),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.2.dp,
                Brush.horizontalGradient(
                    listOf(ElectricCyan.copy(alpha = 0.6f), NeonViolet.copy(alpha = 0.6f))
                ),
                RoundedCornerShape(22.dp)
            )
            .testTag("account_signin_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (authUser == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "Account Sign-In",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sign In to Rani AI",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "3 Methods",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 1. Primary Google Sign-In Button
                Button(
                    onClick = onGoogleSignInClick,
                    enabled = !isGoogleLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF111827)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_signin_button")
                ) {
                    if (isGoogleLoading) {
                        CircularProgressIndicator(
                            color = Color(0xFF111827),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Signing in with Google…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Login,
                            contentDescription = null,
                            tint = Color(0xFF1A73E8),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sign in with Google",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Email Button & 3. Mobile Number Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onEmailClick,
                        border = BorderStroke(1.2.dp, ElectricCyan.copy(alpha = 0.75f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFF18143D),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("email_signin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Email",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onMobileClick,
                        border = BorderStroke(1.2.dp, EmeraldSuccess.copy(alpha = 0.75f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFF102A33),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mobile_signin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Mobile Number",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(EmeraldSuccess.copy(alpha = 0.18f))
                                .border(1.5.dp, EmeraldSuccess, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Signed in",
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = authUser.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = authUser.email
                                    ?: authUser.phoneNumber
                                    ?: "Signed in via ${authUser.providerLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onAccountDetailsClick,
                            modifier = Modifier.testTag("account_manage_button")
                        ) {
                            Text("Account", color = ElectricCyan)
                        }
                        IconButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("account_signout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign Out",
                                tint = LotusCoral
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Authentication Dialog supporting:
 * 1) Sign in with Google (Jetpack Credential Manager)
 * 2) Sign in with Email (Passwordless Email Sign-In Link)
 * 3) Sign in with Mobile Number (Firebase Phone Auth OTP)
 */
@Composable
fun AuthOptionsDialog(
    initialTab: AuthDialogTab,
    authUser: AuthUserProfile?,
    onDismiss: () -> Unit,
    onSignedIn: (AuthUserProfile) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    // Email login states (Railway Email/Password + Firebase Email Link)
    var useEmailPassword by remember { mutableStateOf(true) }
    var emailInput by remember { mutableStateOf(RaniAuthManager.getPendingEmail(context)) }
    var passwordInput by remember { mutableStateOf("") }
    var emailLinkInput by remember { mutableStateOf("") }
    var emailLinkSent by remember { mutableStateOf(false) }

    // Mobile OTP states
    var useFlyBackendOtp by remember { mutableStateOf(true) }
    var backendOtpSentId by remember { mutableStateOf<String?>(null) }
    var selectedDialCode by remember { mutableStateOf("+92") }
    var phoneInput by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var otpInput by remember { mutableStateOf("") }
    var sentPhoneDisplay by remember { mutableStateOf("") }
    var copiedSso by remember { mutableStateOf(false) }
    val copyableSummary = remember(authUser) {
        RaniSsoSessionStore.buildCopyableSummaryText(RaniSsoSessionStore.loadLocalOnly(context))
    }

    val listeningForDialogSms = verificationId != null || backendOtpSentId != null
    DisposableEffect(listeningForDialogSms, verificationId, backendOtpSentId, useFlyBackendOtp) {
        if (!listeningForDialogSms) {
            onDispose { }
        } else {
            val receiver = RaniSmsRetrieverReceiver(
                onOtpReceived = { autoOtp ->
                    otpInput = autoOtp.take(6)
                    if (autoOtp.length == 6 && useFlyBackendOtp && !backendOtpSentId.isNullOrBlank()) {
                        isLoading = true
                        errorMessage = null
                        RaniAuthManager.verifyBackendOtp(
                            context = context,
                            identifier = backendOtpSentId.orEmpty(),
                            otpCode = autoOtp,
                            channel = "sms",
                            scope = scope,
                            onAuthSuccess = { user ->
                                isLoading = false
                                onSignedIn(user)
                                onDismiss()
                            },
                            onError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            }
                        )
                    } else {
                        val vid = verificationId
                        if (!vid.isNullOrBlank() && autoOtp.length == 6) {
                            isLoading = true
                            errorMessage = null
                            RaniAuthManager.verifyPhoneOtp(
                                verificationId = vid,
                                otpCode = autoOtp,
                                scope = scope,
                                context = context,
                                onAuthSuccess = { user ->
                                    isLoading = false
                                    onSignedIn(user)
                                    onDismiss()
                                },
                                onError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                }
                            )
                        }
                    }
                }
            )
            val filter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    SmsRetriever.SEND_PERMISSION,
                    null,
                    ContextCompat.RECEIVER_EXPORTED
                )
            }
            onDispose { runCatching { context.unregisterReceiver(receiver) } }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MidnightIndigo,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(
                    1.5.dp,
                    Brush.linearGradient(listOf(ElectricCyan, NeonViolet)),
                    RoundedCornerShape(26.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (authUser == null) "Sign In Options" else "Rani AI Account",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("auth_dialog_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Sign-In Dialog",
                            tint = Color.White
                        )
                    }
                }

                if (authUser != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF141134),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = authUser.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Provider: ${authUser.providerLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldSuccess
                            )
                            authUser.email?.takeIf { it.isNotBlank() }?.let {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Email: $it",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricCyan
                                )
                            }
                            authUser.phoneNumber?.takeIf { it.isNotBlank() }?.let {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Mobile: $it",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricCyan
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = copyableSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Rani AI SSO Details", copyableSummary))
                                    copiedSso = true
                                    onStatusMessage("Details copied")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dialog_copy_sso_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (copiedSso) "Copied" else "Copy Session Details")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            isLoading = true
                            RaniAuthManager.signOut(context, scope) {
                                isLoading = false
                                onStatusMessage("Signed out of Rani AI.")
                                onDismiss()
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LotusCoral,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_signout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out", fontWeight = FontWeight.Bold)
                    }
                } else {
                    // Tab chips to switch cleanly between Google, Email, Mobile Number
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeTab == AuthDialogTab.OVERVIEW,
                            onClick = {
                                activeTab = AuthDialogTab.OVERVIEW
                                errorMessage = null
                            },
                            label = { Text("Google") },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("dialog_tab_google")
                        )
                        FilterChip(
                            selected = activeTab == AuthDialogTab.EMAIL,
                            onClick = {
                                activeTab = AuthDialogTab.EMAIL
                                errorMessage = null
                            },
                            label = { Text("Email") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("dialog_tab_email")
                        )
                        FilterChip(
                            selected = activeTab == AuthDialogTab.MOBILE,
                            onClick = {
                                activeTab = AuthDialogTab.MOBILE
                                errorMessage = null
                            },
                            label = { Text("Mobile Number") },
                            leadingIcon = {
                                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("dialog_tab_mobile")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    when (activeTab) {
                        AuthDialogTab.OVERVIEW -> {
                            Text(
                                text = "Choose Google Sign-In, Email link, or Mobile Number OTP to sign in to Rani AI.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    isLoading = true
                                    errorMessage = null
                                    RaniAuthManager.signInWithGoogle(
                                        context = context,
                                        scope = scope,
                                        onAuthSuccess = { user ->
                                            isLoading = false
                                            onSignedIn(user)
                                            onDismiss()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        onAuthCancelled = {
                                            isLoading = false
                                            errorMessage = "Google Sign-In was cancelled. Please select an account to continue."
                                        },
                                        onBackendSyncWarning = { warning ->
                                            onStatusMessage(warning)
                                        }
                                    )
                                },
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF111827)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("dialog_google_signin_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF111827),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, tint = Color(0xFF1A73E8))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sign in with Google", fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedButton(
                                onClick = {
                                    activeTab = AuthDialogTab.EMAIL
                                    errorMessage = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dialog_switch_email_button")
                            ) {
                                Icon(Icons.Rounded.Email, contentDescription = null, tint = ElectricCyan)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Continue with Email")
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = {
                                    activeTab = AuthDialogTab.MOBILE
                                    errorMessage = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dialog_switch_mobile_button")
                            ) {
                                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = EmeraldSuccess)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Continue with Mobile Number")
                            }
                        }

                        AuthDialogTab.EMAIL -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = useEmailPassword,
                                    onClick = {
                                        useEmailPassword = true
                                        errorMessage = null
                                        infoMessage = null
                                    },
                                    label = { Text("Email & Password") },
                                    modifier = Modifier.testTag("dialog_email_password_mode_chip")
                                )
                                FilterChip(
                                    selected = !useEmailPassword,
                                    onClick = {
                                        useEmailPassword = false
                                        errorMessage = null
                                        infoMessage = null
                                    },
                                    label = { Text("Email Link") },
                                    modifier = Modifier.testTag("dialog_email_link_mode_chip")
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (useEmailPassword) {
                                    "Sign in with your Big Rani Railway email and password."
                                } else {
                                    "Enter your email address to receive a passwordless sign-in link."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Email address") },
                                placeholder = { Text("name@example.com") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_auth_input")
                            )

                            if (useEmailPassword) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("email_password_input")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    isLoading = true
                                    errorMessage = null
                                    infoMessage = null
                                    if (useEmailPassword) {
                                        RaniAuthManager.signInWithBackendEmailPassword(
                                            context = context,
                                            email = emailInput,
                                            password = passwordInput,
                                            scope = scope,
                                            onAuthSuccess = { user ->
                                                isLoading = false
                                                passwordInput = ""
                                                onSignedIn(user)
                                                onDismiss()
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    } else {
                                        RaniAuthManager.sendEmailSignInLink(
                                            context = context,
                                            email = emailInput,
                                            scope = scope,
                                            onLinkSent = { sentTo ->
                                                isLoading = false
                                                emailLinkSent = true
                                                infoMessage = "Sign-in link sent to $sentTo. Open the link in your inbox or paste it below."
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    }
                                },
                                enabled = !isLoading && emailInput.isNotBlank() && (!useEmailPassword || passwordInput.isNotBlank()),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MidnightIndigo
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag(if (useEmailPassword) "email_password_signin_button" else "send_email_link_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = MidnightIndigo,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.Email, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (useEmailPassword) "Sign In with Email" else "Send Email Sign-In Link",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (emailLinkSent) {
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = emailLinkInput,
                                    onValueChange = { emailLinkInput = it },
                                    label = { Text("Paste email sign-in link (optional)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("email_link_paste_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        isLoading = true
                                        errorMessage = null
                                        RaniAuthManager.completeEmailLinkSignIn(
                                            context = context,
                                            email = emailInput,
                                            emailLink = emailLinkInput,
                                            scope = scope,
                                            onAuthSuccess = { user ->
                                                isLoading = false
                                                onSignedIn(user)
                                                onDismiss()
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    },
                                    enabled = !isLoading && emailLinkInput.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("verify_email_link_button")
                                ) {
                                    Text("Verify Email Link")
                                }
                            }
                        }

                        AuthDialogTab.MOBILE -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = useFlyBackendOtp,
                                    onClick = {
                                        useFlyBackendOtp = true
                                        errorMessage = null
                                    },
                                    label = { Text("Fly.io Backend OTP") }
                                )
                                FilterChip(
                                    selected = !useFlyBackendOtp,
                                    onClick = {
                                        useFlyBackendOtp = false
                                        errorMessage = null
                                    },
                                    label = { Text("Firebase SMS") }
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Enter your mobile number to receive a 6-digit OTP code.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            // Quick Country Code Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("+92", "+91", "+1", "+44", "+971").forEach { code ->
                                    FilterChip(
                                        selected = selectedDialCode == code,
                                        onClick = { selectedDialCode = code },
                                        label = { Text(code) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldSuccess.copy(alpha = 0.25f),
                                            selectedLabelColor = EmeraldSuccess
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text("Mobile number") },
                                placeholder = { Text("$selectedDialCode 300 1234567") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mobile_number_input")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    isLoading = true
                                    errorMessage = null
                                    infoMessage = null
                                    SmsRetrieverHelper.startListening(context)
                                    if (useFlyBackendOtp) {
                                        RaniAuthManager.sendBackendOtp(
                                            context = context,
                                            identifier = phoneInput,
                                            channel = "sms",
                                            countryDialCode = selectedDialCode,
                                            scope = scope,
                                            onSent = { normalized, msg ->
                                                isLoading = false
                                                backendOtpSentId = normalized
                                                sentPhoneDisplay = normalized
                                                infoMessage = "$msg ($normalized) — SMS Retriever active."
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = "$msg (Switch to Firebase SMS above if needed.)"
                                            }
                                        )
                                    } else {
                                        RaniAuthManager.sendPhoneOtp(
                                            context = context,
                                            rawPhone = phoneInput,
                                            countryDialCode = selectedDialCode,
                                            scope = scope,
                                            onCodeSent = { verId, formatted ->
                                                isLoading = false
                                                verificationId = verId
                                                sentPhoneDisplay = formatted
                                                infoMessage = "6-digit OTP sent to $formatted (SMS Retriever active)."
                                            },
                                            onAutoVerified = { user ->
                                                isLoading = false
                                                onSignedIn(user)
                                                onDismiss()
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    }
                                },
                                enabled = !isLoading && phoneInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSuccess,
                                    contentColor = MidnightIndigo
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("send_mobile_otp_button")
                            ) {
                                if (isLoading && !listeningForDialogSms) {
                                    CircularProgressIndicator(
                                        color = MidnightIndigo,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.Sms, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (!listeningForDialogSms) "Send OTP" else "Resend OTP",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (listeningForDialogSms) {
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = otpInput,
                                    onValueChange = { otpInput = it.filter { c -> c.isDigit() }.take(6) },
                                    label = { Text("6-digit OTP for $sentPhoneDisplay") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("mobile_otp_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        isLoading = true
                                        errorMessage = null
                                        if (useFlyBackendOtp && !backendOtpSentId.isNullOrBlank()) {
                                            RaniAuthManager.verifyBackendOtp(
                                                context = context,
                                                identifier = backendOtpSentId.orEmpty(),
                                                otpCode = otpInput,
                                                channel = "sms",
                                                scope = scope,
                                                onAuthSuccess = { user ->
                                                    isLoading = false
                                                    onSignedIn(user)
                                                    onDismiss()
                                                },
                                                onError = { msg ->
                                                    isLoading = false
                                                    errorMessage = msg
                                                }
                                            )
                                        } else {
                                            val vid = verificationId
                                            if (vid.isNullOrBlank()) {
                                                isLoading = false
                                                errorMessage = "Please request an OTP first."
                                            } else {
                                                RaniAuthManager.verifyPhoneOtp(
                                                    verificationId = vid,
                                                    otpCode = otpInput,
                                                    scope = scope,
                                                    context = context,
                                                    onAuthSuccess = { user ->
                                                        isLoading = false
                                                        onSignedIn(user)
                                                        onDismiss()
                                                    },
                                                    onError = { msg ->
                                                        isLoading = false
                                                        errorMessage = msg
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    enabled = !isLoading && otpInput.length == 6,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("verify_mobile_otp_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Text("Verify OTP & Sign In", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (!infoMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldSuccess.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = infoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldSuccess,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LotusCoral.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = LotusCoral,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
