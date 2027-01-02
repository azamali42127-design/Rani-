package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private enum class OtpAuthMethod {
    MOBILE_OTP,
    EMAIL_ID,
    GOOGLE_SSO
}

@Composable
fun OtpVerificationScreen(
    incomingEmailLink: String?,
    onConsumeIncomingEmailLink: () -> Unit,
    onVerifiedNavigateHome: (AuthUserProfile) -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMethod by remember { mutableStateOf(OtpAuthMethod.MOBILE_OTP) }
    var isLoading by remember { mutableStateOf(false) }
    var smsRetrieverActive by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }

    // Backend API toggle (Option 2: https://muhammad-azam.fly.dev)
    val backendBaseUrl = remember { RaniAuthManager.getBackendBaseUrl(context) }
    var useFlyBackendOtp by remember { mutableStateOf(true) }
    var backendOtpSentId by remember { mutableStateOf<String?>(null) }

    // +92 Mobile OTP state
    var countryDialCode by remember { mutableStateOf("+92") }
    var phoneInput by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var sentPhoneDisplay by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }

    // Email ID verification state (Railway Email/Password, Backend OTP, or Firebase Email Link)
    var useEmailPassword by remember { mutableStateOf(true) }
    var emailInput by remember { mutableStateOf(RaniAuthManager.getPendingEmail(context)) }
    var passwordInput by remember { mutableStateOf("") }
    var emailOtpSent by remember { mutableStateOf(false) }
    var emailOtpInput by remember { mutableStateOf("") }
    var emailLinkSent by remember { mutableStateOf(false) }
    var emailLinkInput by remember { mutableStateOf("") }

    // Sync cross-app SSO on screen entry
    LaunchedEffect(Unit) {
        val existingSso = RaniAuthManager.getCurrentUserOrSsoProfile(context)
        if (existingSso != null) {
            onVerifiedNavigateHome(existingSso)
        } else {
            RaniAuthManager.attemptAutoSignIn(
                context = context,
                scope = scope,
                onAuthSuccess = { profile ->
                    onVerifiedNavigateHome(profile)
                }
            )
        }
    }

    // Complete email verification automatically if app received sign-in deep link
    LaunchedEffect(incomingEmailLink) {
        val link = incomingEmailLink
        if (!link.isNullOrBlank() && Firebase.auth.isSignInWithEmailLink(link)) {
            val savedEmail = emailInput.ifBlank { RaniAuthManager.getPendingEmail(context) }
            if (savedEmail.isNotBlank()) {
                isLoading = true
                RaniAuthManager.completeEmailLinkSignIn(
                    context = context,
                    email = savedEmail,
                    emailLink = link,
                    scope = scope,
                    onAuthSuccess = { profile ->
                        isLoading = false
                        onConsumeIncomingEmailLink()
                        onVerifiedNavigateHome(profile)
                    },
                    onError = { msg ->
                        isLoading = false
                        onConsumeIncomingEmailLink()
                        selectedMethod = OtpAuthMethod.EMAIL_ID
                        errorMessage = msg
                    }
                )
            } else {
                selectedMethod = OtpAuthMethod.EMAIL_ID
                emailLinkInput = link
                onConsumeIncomingEmailLink()
                infoMessage = "Enter your Email ID above to finish verification."
            }
        }
    }

    // SMS Retriever API receiver (auto-reads 6-digit OTP without READ_SMS / RECEIVE_SMS permissions)
    val listeningForSms = verificationId != null || backendOtpSentId != null
    DisposableEffect(listeningForSms, verificationId, backendOtpSentId, useFlyBackendOtp) {
        if (!listeningForSms) {
            onDispose { }
        } else {
            val receiver = RaniSmsRetrieverReceiver(
                onOtpReceived = { autoOtp ->
                    otpInput = autoOtp.take(6)
                    if (autoOtp.length == 6 && useFlyBackendOtp && !backendOtpSentId.isNullOrBlank()) {
                        isLoading = true
                        errorMessage = null
                        infoMessage = "6-digit OTP auto-read via SMS Retriever. Verifying with backend…"
                        RaniAuthManager.verifyBackendOtp(
                            context = context,
                            identifier = backendOtpSentId.orEmpty(),
                            otpCode = autoOtp,
                            channel = "sms",
                            scope = scope,
                            onAuthSuccess = { profile ->
                                isLoading = false
                                onVerifiedNavigateHome(profile)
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
                            infoMessage = "6-digit OTP auto-read via SMS Retriever. Verifying…"
                            RaniAuthManager.verifyPhoneOtp(
                                verificationId = vid,
                                otpCode = autoOtp,
                                scope = scope,
                                context = context,
                                onAuthSuccess = { profile ->
                                    isLoading = false
                                    onVerifiedNavigateHome(profile)
                                },
                                onError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                }
                            )
                        }
                    }
                },
                onTimeout = {
                    smsRetrieverActive = false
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
            }.onFailure {
                runCatching {
                    ContextCompat.registerReceiver(
                        context,
                        receiver,
                        filter,
                        ContextCompat.RECEIVER_EXPORTED
                    )
                }
            }
            onDispose {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    val copySummaryText = remember { RaniSsoSessionStore.buildCopyableSummaryText(RaniSsoSessionStore.loadLocalOnly(context)) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MidnightIndigo, Color(0xFF09071A), MidnightIndigo)
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF131030),
                border = BorderStroke(
                    1.2.dp,
                    Brush.horizontalGradient(listOf(ElectricCyan, NeonViolet))
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "OTP Verification",
                            tint = ElectricCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Rani AI • OTP Verification",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Direct Home access & SSO sync • ${backendBaseUrl.removePrefix("https://")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldSuccess
                            )
                        }
                    }
                }
            }

            // Auth method selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedMethod == OtpAuthMethod.MOBILE_OTP,
                    onClick = {
                        selectedMethod = OtpAuthMethod.MOBILE_OTP
                        errorMessage = null
                    },
                    label = { Text("Mobile (+92 OTP)") },
                    leadingIcon = {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("otp_tab_mobile")
                )
                FilterChip(
                    selected = selectedMethod == OtpAuthMethod.EMAIL_ID,
                    onClick = {
                        selectedMethod = OtpAuthMethod.EMAIL_ID
                        errorMessage = null
                    },
                    label = { Text("Email ID") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("otp_tab_email")
                )
                FilterChip(
                    selected = selectedMethod == OtpAuthMethod.GOOGLE_SSO,
                    onClick = {
                        selectedMethod = OtpAuthMethod.GOOGLE_SSO
                        errorMessage = null
                    },
                    label = { Text("Google SSO") },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("otp_tab_google")
                )
            }

            // Verification Body Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF141133),
                border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedMethod) {
                        OtpAuthMethod.MOBILE_OTP -> {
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
                                    label = { Text("Fly.io Backend OTP") },
                                    modifier = Modifier.testTag("otp_provider_backend")
                                )
                                FilterChip(
                                    selected = !useFlyBackendOtp,
                                    onClick = {
                                        useFlyBackendOtp = false
                                        errorMessage = null
                                    },
                                    label = { Text("Firebase SMS") },
                                    modifier = Modifier.testTag("otp_provider_firebase")
                                )
                            }
                            Text(
                                text = "Enter +92 Mobile Number or pick another code",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("+92", "+91", "+971", "+44", "+1").forEach { code ->
                                    FilterChip(
                                        selected = countryDialCode == code,
                                        onClick = { countryDialCode = code },
                                        label = { Text(code) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldSuccess.copy(alpha = 0.25f),
                                            selectedLabelColor = EmeraldSuccess
                                        )
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text("Mobile Number ($countryDialCode)") },
                                placeholder = { Text("300 1234567") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_mobile_input")
                            )

                            Button(
                                onClick = {
                                    isLoading = true
                                    errorMessage = null
                                    infoMessage = null
                                    SmsRetrieverHelper.startListening(
                                        context = context,
                                        onStarted = { smsRetrieverActive = true },
                                        onFailed = { smsRetrieverActive = false }
                                    )
                                    if (useFlyBackendOtp) {
                                        RaniAuthManager.sendBackendOtp(
                                            context = context,
                                            identifier = phoneInput,
                                            channel = "sms",
                                            countryDialCode = countryDialCode,
                                            scope = scope,
                                            onSent = { normalized, msg ->
                                                isLoading = false
                                                backendOtpSentId = normalized
                                                sentPhoneDisplay = normalized
                                                infoMessage = "$msg ($normalized). SMS Retriever auto-read is active."
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = "$msg (You can also switch to Firebase SMS above.)"
                                            }
                                        )
                                    } else {
                                        RaniAuthManager.sendPhoneOtp(
                                            context = context,
                                            rawPhone = phoneInput,
                                            countryDialCode = countryDialCode,
                                            scope = scope,
                                            onCodeSent = { verId, formatted ->
                                                isLoading = false
                                                verificationId = verId
                                                sentPhoneDisplay = formatted
                                                infoMessage = "6-digit OTP sent to $formatted. SMS Retriever auto-read is active."
                                            },
                                            onAutoVerified = { profile ->
                                                isLoading = false
                                                onVerifiedNavigateHome(profile)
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
                                    .height(50.dp)
                                    .testTag("otp_send_sms_button")
                            ) {
                                val waitingSend = isLoading && verificationId == null && backendOtpSentId == null
                                if (waitingSend) {
                                    CircularProgressIndicator(
                                        color = MidnightIndigo,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.Sms, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (!listeningForSms) "Send 6-Digit OTP" else "Resend OTP",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (listeningForSms) {
                                if (smsRetrieverActive) {
                                    Text(
                                        text = "SMS Retriever API listening — OTP will auto-fill on arrival",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                                OutlinedTextField(
                                    value = otpInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(6)
                                        otpInput = digits
                                        if (digits.length == 6 && !isLoading) {
                                            if (useFlyBackendOtp && !backendOtpSentId.isNullOrBlank()) {
                                                isLoading = true
                                                errorMessage = null
                                                RaniAuthManager.verifyBackendOtp(
                                                    context = context,
                                                    identifier = backendOtpSentId.orEmpty(),
                                                    otpCode = digits,
                                                    channel = "sms",
                                                    scope = scope,
                                                    onAuthSuccess = { profile ->
                                                        isLoading = false
                                                        onVerifiedNavigateHome(profile)
                                                    },
                                                    onError = { msg ->
                                                        isLoading = false
                                                        errorMessage = msg
                                                    }
                                                )
                                            } else {
                                                val vid = verificationId
                                                if (!vid.isNullOrBlank()) {
                                                    isLoading = true
                                                    errorMessage = null
                                                    RaniAuthManager.verifyPhoneOtp(
                                                        verificationId = vid,
                                                        otpCode = digits,
                                                        scope = scope,
                                                        context = context,
                                                        onAuthSuccess = { profile ->
                                                            isLoading = false
                                                            onVerifiedNavigateHome(profile)
                                                        },
                                                        onError = { msg ->
                                                            isLoading = false
                                                            errorMessage = msg
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    label = { Text("6-Digit OTP for $sentPhoneDisplay") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("otp_code_input")
                                )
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
                                                onAuthSuccess = { profile ->
                                                    isLoading = false
                                                    onVerifiedNavigateHome(profile)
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
                                                    onAuthSuccess = { profile ->
                                                        isLoading = false
                                                        onVerifiedNavigateHome(profile)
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
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = MidnightIndigo
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("otp_verify_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            color = MidnightIndigo,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(Icons.Rounded.LockOpen, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Verify & Open Home", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        OtpAuthMethod.EMAIL_ID -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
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
                                    modifier = Modifier.testTag("otp_email_provider_password")
                                )
                                FilterChip(
                                    selected = !useEmailPassword && useFlyBackendOtp,
                                    onClick = {
                                        useEmailPassword = false
                                        useFlyBackendOtp = true
                                        errorMessage = null
                                    },
                                    label = { Text("Fly.io Email OTP") },
                                    modifier = Modifier.testTag("otp_email_provider_backend")
                                )
                                FilterChip(
                                    selected = !useEmailPassword && !useFlyBackendOtp,
                                    onClick = {
                                        useEmailPassword = false
                                        useFlyBackendOtp = false
                                        errorMessage = null
                                    },
                                    label = { Text("Firebase Link") },
                                    modifier = Modifier.testTag("otp_email_provider_firebase")
                                )
                            }
                            Text(
                                text = if (useEmailPassword) "Sign in with Railway Email & Password" else "Verify with Email ID",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Email ID") },
                                placeholder = { Text("name@example.com") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_email_input")
                            )
                            if (useEmailPassword) {
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("otp_email_password_input")
                                )
                            }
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
                                            onAuthSuccess = { profile ->
                                                isLoading = false
                                                passwordInput = ""
                                                onVerifiedNavigateHome(profile)
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    } else if (useFlyBackendOtp) {
                                        RaniAuthManager.sendBackendOtp(
                                            context = context,
                                            identifier = emailInput,
                                            channel = "email",
                                            scope = scope,
                                            onSent = { sent, msg ->
                                                isLoading = false
                                                emailOtpSent = true
                                                infoMessage = "$msg ($sent)"
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = "$msg (You can also switch to Firebase Link above.)"
                                            }
                                        )
                                    } else {
                                        RaniAuthManager.sendEmailSignInLink(
                                            context = context,
                                            email = emailInput,
                                            scope = scope,
                                            onLinkSent = { sent ->
                                                isLoading = false
                                                emailLinkSent = true
                                                infoMessage = "Verification link sent to $sent. Tap it or paste below."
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
                                    .height(50.dp)
                                    .testTag("otp_send_email_button")
                            ) {
                                Text(
                                    text = when {
                                        useEmailPassword -> "Sign In with Email & Password"
                                        useFlyBackendOtp -> "Send 6-Digit Email OTP"
                                        else -> "Send Verification Link"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (useFlyBackendOtp && emailOtpSent) {
                                OutlinedTextField(
                                    value = emailOtpInput,
                                    onValueChange = { emailOtpInput = it.filter { c -> c.isDigit() }.take(6) },
                                    label = { Text("6-Digit Email OTP") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("otp_email_code_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        isLoading = true
                                        errorMessage = null
                                        RaniAuthManager.verifyBackendOtp(
                                            context = context,
                                            identifier = emailInput.trim(),
                                            otpCode = emailOtpInput,
                                            channel = "email",
                                            scope = scope,
                                            onAuthSuccess = { profile ->
                                                isLoading = false
                                                onVerifiedNavigateHome(profile)
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    },
                                    enabled = !isLoading && emailOtpInput.length == 6,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("otp_verify_email_code_button")
                                ) {
                                    Text("Verify Email OTP & Open Home")
                                }
                            }
                            if (!useFlyBackendOtp && (emailLinkSent || emailLinkInput.isNotBlank())) {
                                OutlinedTextField(
                                    value = emailLinkInput,
                                    onValueChange = { emailLinkInput = it },
                                    label = { Text("Paste Email Verification Link") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("otp_email_link_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        isLoading = true
                                        errorMessage = null
                                        RaniAuthManager.completeEmailLinkSignIn(
                                            context = context,
                                            email = emailInput,
                                            emailLink = emailLinkInput,
                                            scope = scope,
                                            onAuthSuccess = { profile ->
                                                isLoading = false
                                                onVerifiedNavigateHome(profile)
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
                                        .testTag("otp_verify_email_link_button")
                                ) {
                                    Text("Verify Email & Open Home")
                                }
                            }
                        }

                        OtpAuthMethod.GOOGLE_SSO -> {
                            Text(
                                text = "One-tap Google SSO — jumps straight to HomeScreen with shared Audio App session.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    isLoading = true
                                    errorMessage = null
                                    RaniAuthManager.signInWithGoogle(
                                        context = context,
                                        scope = scope,
                                        onAuthSuccess = { profile ->
                                            isLoading = false
                                            onVerifiedNavigateHome(profile)
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        onAuthCancelled = {
                                            isLoading = false
                                            errorMessage = "Google Sign-In was cancelled."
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
                                    .testTag("otp_google_signin_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, tint = Color(0xFF1A73E8))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Continue with Google", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (!infoMessage.isNullOrBlank()) {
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

            // Copyable Bypass & SSO Verification Details Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF110F2B),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("otp_bypass_details_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Bypass Active",
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Direct Home & SSO Bypass",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Rani AI OTP & SSO Details", copySummaryText))
                                copiedNotice = true
                                onStatusMessage("Details copied")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("copy_sso_details_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy Details",
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (copiedNotice) "Copied" else "Copy",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = copySummaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}
