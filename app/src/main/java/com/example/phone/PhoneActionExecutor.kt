package com.example.phone

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val TAG = "PhoneActionExecutor"

enum class DialerActionStatus {
    PLACED_DIRECT_CALL,
    DIALER_OPENED,
    CONTACT_PERMISSION_MISSING,
    NO_PHONE_APP,
    FAILED
}

enum class WhatsAppDispatchStatus {
    DRAFT_OPENED_AWAITING_USER_SEND,
    API_SENT_VERIFIED,
    NOT_INSTALLED,
    CONFIRMATION_REQUIRED,
    FAILED
}

data class WhatsAppActionReport(
    val status: WhatsAppDispatchStatus,
    val packageDetected: String?,
    val resolvedPhone: String?,
    val userFacingMessage: String,
    val actuallySentVerified: Boolean
)

data class PhoneExecutionResult(
    val success: Boolean,
    val statusHindi: String
)

object PhoneActionExecutor {

    const val WHATSAPP_PACKAGE = "com.whatsapp"
    const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
    const val WHATSAPP_WEB_URL = "https://web.whatsapp.com"

    fun hasReadContactsPermission(context: Context): Boolean = try {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) {
        false
    }

    fun hasCallPhonePermission(context: Context): Boolean = try {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) {
        false
    }

    fun detectWhatsAppAvailability(context: Context): Pair<Boolean, String?> {
        val pm = context.packageManager
        for (pkg in listOf(WHATSAPP_PACKAGE, WHATSAPP_BUSINESS_PACKAGE)) {
            val installed = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: Exception) {
                false
            }
            if (installed) return true to pkg
        }
        return false to null
    }

    fun executePhoneCallDetailed(
        context: Context,
        target: String,
        userConfirmedDirectCall: Boolean = true
    ): Pair<DialerActionStatus, PhoneExecutionResult> {
        val cleaned = target.trim()
        if (cleaned.isBlank()) {
            return try {
                val dialIntent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (dialIntent.resolveActivity(context.packageManager) == null) {
                    DialerActionStatus.NO_PHONE_APP to PhoneExecutionResult(false, "No dialer app available on this device.")
                } else {
                    context.startActivity(dialIntent)
                    DialerActionStatus.DIALER_OPENED to PhoneExecutionResult(true, "Dialer opened.")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open dialer", e)
                DialerActionStatus.FAILED to PhoneExecutionResult(false, "Could not open dialer: ${e.localizedMessage ?: "error"}")
            }
        }

        val isRawNumber = cleaned.any { it.isDigit() } && cleaned.count { it.isLetter() } == 0
        if (!isRawNumber && !hasReadContactsPermission(context)) {
            val fallbackDial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (fallbackDial.resolveActivity(context.packageManager) != null) {
                try { context.startActivity(fallbackDial) } catch (_: Exception) {}
            }
            return DialerActionStatus.CONTACT_PERMISSION_MISSING to PhoneExecutionResult(
                false,
                "READ_CONTACTS permission required to look up '$cleaned'. Opened dialer instead."
            )
        }

        val resolvedNumber = if (isRawNumber) {
            cleaned.filter { it.isDigit() || it == '+' }
        } else {
            lookupContactPhone(context, cleaned)?.filter { it.isDigit() || it == '+' } ?: ""
        }

        val hasCallPerm = hasCallPhonePermission(context)
        val hasDigits = resolvedNumber.any { it.isDigit() }

        return try {
            if (hasDigits && hasCallPerm && userConfirmedDirectCall) {
                val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(resolvedNumber)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (callIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(callIntent)
                    DialerActionStatus.PLACED_DIRECT_CALL to PhoneExecutionResult(true, "Calling $cleaned ($resolvedNumber).")
                } else {
                    DialerActionStatus.NO_PHONE_APP to PhoneExecutionResult(false, "No phone app available to place call.")
                }
            } else {
                val dialUri = if (hasDigits) Uri.parse("tel:${Uri.encode(resolvedNumber)}") else Uri.parse("tel:")
                val dialIntent = Intent(Intent.ACTION_DIAL, dialUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (dialIntent.resolveActivity(context.packageManager) == null) {
                    DialerActionStatus.NO_PHONE_APP to PhoneExecutionResult(false, "No dialer app available on this device.")
                } else {
                    context.startActivity(dialIntent)
                    val note = when {
                        !hasDigits -> "Contact '$cleaned' not found; opened empty dialer."
                        !hasCallPerm -> "Opened dialer for $cleaned (grant CALL_PHONE for direct calling)."
                        else -> "Opened dialer for $cleaned (tap Call to confirm)."
                    }
                    DialerActionStatus.DIALER_OPENED to PhoneExecutionResult(true, note)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate call", e)
            DialerActionStatus.FAILED to PhoneExecutionResult(false, "Call failed: ${e.localizedMessage ?: "error"}")
        }
    }

    fun makePhoneCall(context: Context, target: String): PhoneExecutionResult {
        return executePhoneCallDetailed(context, target, userConfirmedDirectCall = true).second
    }

    fun navigateGoogleMaps(context: Context, destination: String): PhoneExecutionResult {
        val query = destination.trim().ifBlank { "near me" }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        return try {
            val navIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("google.navigation:q=$encoded")
            ).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (navIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(navIntent)
            } else {
                val geoIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("geo:0,0?q=$encoded")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (geoIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(geoIntent)
                } else {
                    val webIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(webIntent)
                }
            }
            PhoneExecutionResult(true, "$query के लिए Google Maps नेविगेशन शुरू किया गया।")
        } catch (e: Exception) {
            Log.e(TAG, "Maps launch failed", e)
            PhoneExecutionResult(false, "Google Maps नहीं खुल सका।")
        }
    }

    /**
     * Prepares a WhatsApp conversation with the full drafted message.
     * IMPORTANT: Opening WhatsApp or wa.me NEVER proves the message was actually sent,
     * so actuallySentVerified is ALWAYS false here (only Cloud API confirmation sets true).
     */
    fun prepareWhatsAppDraftVerified(
        context: Context,
        recipientOrPhone: String,
        message: String,
        userConfirmedOpen: Boolean = true
    ): WhatsAppActionReport {
        val (installed, pkg) = detectWhatsAppAvailability(context)
        if (!userConfirmedOpen) {
            return WhatsAppActionReport(
                status = WhatsAppDispatchStatus.CONFIRMATION_REQUIRED,
                packageDetected = pkg,
                resolvedPhone = null,
                userFacingMessage = "Draft prepared for '$recipientOrPhone'. Confirm before opening WhatsApp.",
                actuallySentVerified = false
            )
        }
        if (!installed || pkg == null) {
            return WhatsAppActionReport(
                status = WhatsAppDispatchStatus.NOT_INSTALLED,
                packageDetected = null,
                resolvedPhone = null,
                userFacingMessage = "WhatsApp is not installed on this device. Use WhatsApp Web or install WhatsApp.",
                actuallySentVerified = false
            )
        }

        val body = message.trim()
        if (body.isEmpty()) {
            return WhatsAppActionReport(
                status = WhatsAppDispatchStatus.FAILED,
                packageDetected = pkg,
                resolvedPhone = null,
                userFacingMessage = "Message text is empty; nothing prepared.",
                actuallySentVerified = false
            )
        }

        val encodedMsg = URLEncoder.encode(body, StandardCharsets.UTF_8.name())
        val phoneCandidate = if (recipientOrPhone.any { it.isDigit() } && recipientOrPhone.count { it.isLetter() } == 0) {
            recipientOrPhone.filter { it.isDigit() || it == '+' }
        } else if (recipientOrPhone.isNotBlank() && hasReadContactsPermission(context)) {
            lookupContactPhone(context, recipientOrPhone)?.filter { it.isDigit() || it == '+' }
        } else {
            null
        }

        return try {
            if (!phoneCandidate.isNullOrBlank()) {
                val cleanDigits = phoneCandidate.trimStart('+')
                val waIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/$cleanDigits?text=$encodedMsg")
                ).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (waIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(waIntent)
                } else {
                    val genericWa = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://wa.me/$cleanDigits?text=$encodedMsg")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(genericWa)
                }
                WhatsAppActionReport(
                    status = WhatsAppDispatchStatus.DRAFT_OPENED_AWAITING_USER_SEND,
                    packageDetected = pkg,
                    resolvedPhone = phoneCandidate,
                    userFacingMessage = "Draft opened in WhatsApp for $recipientOrPhone ($phoneCandidate). Not sent yet — tap Send in WhatsApp to deliver.",
                    actuallySentVerified = false
                )
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, body)
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (shareIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(shareIntent)
                    val reason = if (recipientOrPhone.isNotBlank() && !hasReadContactsPermission(context)) {
                        "Draft opened in WhatsApp (grant READ_CONTACTS to auto-find '$recipientOrPhone'). Not sent yet."
                    } else {
                        "Draft opened in WhatsApp — pick recipient and tap Send. Not sent yet."
                    }
                    WhatsAppActionReport(
                        status = WhatsAppDispatchStatus.DRAFT_OPENED_AWAITING_USER_SEND,
                        packageDetected = pkg,
                        resolvedPhone = null,
                        userFacingMessage = reason,
                        actuallySentVerified = false
                    )
                } else {
                    WhatsAppActionReport(
                        status = WhatsAppDispatchStatus.FAILED,
                        packageDetected = pkg,
                        resolvedPhone = null,
                        userFacingMessage = "WhatsApp could not handle the draft intent.",
                        actuallySentVerified = false
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp draft launch failed", e)
            WhatsAppActionReport(
                status = WhatsAppDispatchStatus.FAILED,
                packageDetected = pkg,
                resolvedPhone = phoneCandidate,
                userFacingMessage = "Could not open WhatsApp: ${e.localizedMessage ?: "error"}",
                actuallySentVerified = false
            )
        }
    }

    fun sendWhatsAppMessage(
        context: Context,
        recipientOrPhone: String,
        message: String
    ): PhoneExecutionResult {
        val report = prepareWhatsAppDraftVerified(context, recipientOrPhone, message, userConfirmedOpen = true)
        return PhoneExecutionResult(
            success = report.status == WhatsAppDispatchStatus.DRAFT_OPENED_AWAITING_USER_SEND ||
                report.status == WhatsAppDispatchStatus.API_SENT_VERIFIED,
            statusHindi = report.userFacingMessage
        )
    }

    /**
     * Opens WhatsApp Web in the real external browser so existing session/cookies stay secure
     * and QR authentication works natively. Never pretends a message was sent.
     */
    fun openWhatsAppWebInBrowser(context: Context): PhoneExecutionResult {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(WHATSAPP_WEB_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) {
                PhoneExecutionResult(false, "No external browser found to open WhatsApp Web.")
            } else {
                context.startActivity(intent)
                PhoneExecutionResult(true, "Opened WhatsApp Web in browser. Sign in via QR if needed — no message was sent.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp Web launch failed", e)
            PhoneExecutionResult(false, "Could not open WhatsApp Web: ${e.localizedMessage ?: "error"}")
        }
    }

    /**
     * Safely opens a public http(s) URL in the real external browser. Blocks unsafe schemes.
     */
    fun openSupportedWebUrl(context: Context, rawUrl: String): PhoneExecutionResult {
        val clean = rawUrl.trim()
        val uri = try {
            Uri.parse(clean)
        } catch (_: Exception) {
            return PhoneExecutionResult(false, "Invalid URL format.")
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https" && scheme != "http") {
            return PhoneExecutionResult(false, "Blocked unsafe URL scheme. Only https:// or http:// allowed.")
        }
        if (uri.host.isNullOrBlank()) {
            return PhoneExecutionResult(false, "URL is missing a host.")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) {
                PhoneExecutionResult(false, "No browser app available to open URL.")
            } else {
                context.startActivity(intent)
                PhoneExecutionResult(true, "Opened ${uri.host} in browser (view only — no automation ran).")
            }
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Could not open browser: ${e.localizedMessage ?: "error"}")
        }
    }

    fun sanitizeEmailRecipient(rawEmail: String): String {
        val candidate = rawEmail.trim()
        val emailRegex = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
        return if (emailRegex.matches(candidate)) candidate else ""
    }

    /**
     * Opens Gmail (with fallback to the default email app) using Android's standard
     * zero-permission ACTION_SENDTO mailto: intent. Never sends emails silently.
     */
    fun composeGmailEmail(
        context: Context,
        recipientEmail: String,
        subject: String,
        body: String
    ): PhoneExecutionResult {
        val safeRecipient = sanitizeEmailRecipient(recipientEmail)
        val uri = if (safeRecipient.isNotEmpty()) {
            Uri.parse("mailto:${Uri.encode(safeRecipient)}")
        } else {
            Uri.parse("mailto:")
        }
        return try {
            val baseIntent = Intent(Intent.ACTION_SENDTO, uri).apply {
                putExtra(Intent.EXTRA_SUBJECT, subject.trim())
                putExtra(Intent.EXTRA_TEXT, body.trim())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val gmailIntent = Intent(baseIntent).apply { setPackage("com.google.android.gm") }
            if (gmailIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(gmailIntent)
                PhoneExecutionResult(true, "Gmail draft opened${if (safeRecipient.isNotEmpty()) " for $safeRecipient" else ""} (not sent yet — tap Send in Gmail).")
            } else {
                val chooser = Intent.createChooser(baseIntent, "Send Email")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                PhoneExecutionResult(true, "Gmail not found; opened email draft chooser (not sent yet).")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gmail compose failed", e)
            PhoneExecutionResult(false, "No email app available on this device.")
        }
    }

    /**
     * Opens the device SMS app pre-filled using standard zero-permission ACTION_SENDTO smsto:.
     */
    fun composeSmsMessage(
        context: Context,
        recipientOrPhone: String,
        message: String
    ): PhoneExecutionResult {
        val phoneCandidate = if (recipientOrPhone.any { it.isDigit() } && recipientOrPhone.count { it.isLetter() } == 0) {
            recipientOrPhone.filter { it.isDigit() || it == '+' }
        } else if (recipientOrPhone.isNotBlank()) {
            lookupContactPhone(context, recipientOrPhone)?.filter { it.isDigit() || it == '+' }
        } else {
            null
        }
        return try {
            val target = if (!phoneCandidate.isNullOrBlank()) "smsto:${Uri.encode(phoneCandidate)}" else "smsto:"
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse(target)).apply {
                putExtra("sms_body", message.trim())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
            PhoneExecutionResult(true, "Opened SMS compose${if (!phoneCandidate.isNullOrBlank()) " for $phoneCandidate" else ""}.")
        } catch (e: Exception) {
            Log.e(TAG, "SMS compose failed", e)
            PhoneExecutionResult(false, "No SMS app available on this device.")
        }
    }

    fun setAlarm(context: Context, timeHint: String, label: String): PhoneExecutionResult {
        val parts = Regex("(\\d{1,2})[:.](\\d{2})").find(timeHint)
        val cal = Calendar.getInstance()
        val hour = parts?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23)
            ?: ((cal.get(Calendar.HOUR_OF_DAY) + 1) % 24)
        val minute = parts?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val title = label.ifBlank { "Rani AI अलार्म" }

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, title)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val hh = hour.toString().padStart(2, '0')
            val mm = minute.toString().padStart(2, '0')
            PhoneExecutionResult(true, "$hh:$mm का अलार्म सेट किया जा रहा है।")
        } catch (e: Exception) {
            Log.e(TAG, "Set alarm failed", e)
            PhoneExecutionResult(false, "अलार्म ऐप नहीं खुल सका।")
        }
    }

    fun setReminder(context: Context, minutesHint: String, title: String): PhoneExecutionResult {
        val mins = Regex("\\d+").find(minutesHint)?.value?.toIntOrNull()
        val label = title.ifBlank { "Rani AI रिमाइंडर" }
        return try {
            if (mins != null && mins > 0) {
                val timerIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, mins * 60)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(timerIntent)
                PhoneExecutionResult(true, "$mins मिनट का रिमाइंडर टाइमर सेट किया जा रहा है।")
            } else {
                val calIntent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, label)
                    putExtra(
                        CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                        System.currentTimeMillis() + 30 * 60_000L
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(calIntent)
                PhoneExecutionResult(true, "'$label' के लिए रिमाइंडर खोला गया है।")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Set reminder failed", e)
            PhoneExecutionResult(false, "रिमाइंडर सेट नहीं हो सका।")
        }
    }

    fun shareToSocialMedia(
        context: Context,
        title: String,
        caption: String,
        hashtags: String
    ): PhoneExecutionResult {
        val fullPost = buildString {
            appendLine(title)
            appendLine()
            appendLine(caption)
            if (hashtags.isNotBlank()) {
                appendLine()
                append(hashtags)
            }
        }
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, fullPost)
            }
            val chooser = Intent.createChooser(intent, "सोशल मीडिया पर अपलोड / शेयर करें")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            PhoneExecutionResult(true, "ऑटो-अपलोड शेयर शीट खोली गई है।")
        } catch (e: Exception) {
            Log.e(TAG, "Share failed", e)
            PhoneExecutionResult(false, "Could not open share sheet.")
        }
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, title: String = "RaniAI"): PhoneExecutionResult {
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
            val safeName = title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24).ifBlank { "RaniAI" }
            val fileName = "${safeName}_$stamp.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/RaniAI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return PhoneExecutionResult(false, "Could not create gallery entry.")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                PhoneExecutionResult(true, "Image saved to Pictures/RaniAI.")
            } else {
                shareBitmapImage(context, bitmap, title)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Save image failed", e)
            PhoneExecutionResult(false, "Save failed: ${e.localizedMessage ?: "Error"}")
        }
    }

    fun shareBitmapImage(context: Context, bitmap: Bitmap, title: String = "Rani AI Image"): PhoneExecutionResult {
        return try {
            val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val outFile = File(dir, "rani_studio_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Image")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            PhoneExecutionResult(true, "Image share sheet opened.")
        } catch (e: Exception) {
            Log.e(TAG, "Share image failed", e)
            PhoneExecutionResult(false, "Could not share image: ${e.localizedMessage ?: "Error"}")
        }
    }

    fun copyBitmapToClipboard(context: Context, bitmap: Bitmap, label: String = "Rani AI Image"): PhoneExecutionResult {
        return try {
            val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val outFile = File(dir, "rani_copy_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                ?: return PhoneExecutionResult(false, "Clipboard service unavailable.")
            val clip = android.content.ClipData.newUri(context.contentResolver, label, uri)
            clipboard.setPrimaryClip(clip)
            PhoneExecutionResult(true, "Image copied to clipboard.")
        } catch (e: Exception) {
            Log.e(TAG, "Copy image failed", e)
            PhoneExecutionResult(false, "Could not copy image: ${e.localizedMessage ?: "Error"}")
        }
    }

    fun saveChatImageFile(context: Context, bitmap: Bitmap): String? {
        return try {
            val dir = File(context.filesDir, "rani_images").apply { mkdirs() }
            val file = File(dir, "rani_img_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving chat image file", e)
            null
        }
    }

    fun loadBitmapFromFile(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        return try {
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        } catch (_: Exception) {
            null
        }
    }

    fun searchMapsPlaces(context: Context, query: String): PhoneExecutionResult {
        val clean = query.trim().ifBlank { "restaurants near me" }
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
        return try {
            val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (geoIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(geoIntent)
            } else {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            }
            PhoneExecutionResult(true, "Opened Google Maps places for \"$clean\".")
        } catch (e: Exception) {
            Log.e(TAG, "Maps search failed", e)
            PhoneExecutionResult(false, "Could not open Google Maps.")
        }
    }

    fun setFlashlight(context: Context, enable: Boolean): PhoneExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return PhoneExecutionResult(false, "Camera hardware unavailable.")
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return PhoneExecutionResult(false, "Flashlight not available on this device.")
            cm.setTorchMode(camId, enable)
            PhoneExecutionResult(true, if (enable) "Flashlight turned ON." else "Flashlight turned OFF.")
        } catch (e: Exception) {
            Log.w(TAG, "Flashlight control failed", e)
            PhoneExecutionResult(false, "Flashlight unavailable: ${e.localizedMessage ?: "error"}")
        }
    }

    fun adjustMediaVolume(context: Context, raise: Boolean): PhoneExecutionResult {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return PhoneExecutionResult(false, "Audio service unavailable.")
            val direction = if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            PhoneExecutionResult(true, if (raise) "Media volume raised." else "Media volume lowered.")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Could not adjust volume.")
        }
    }

    fun openDevicePanel(context: Context, target: String): PhoneExecutionResult {
        val norm = target.trim().lowercase(Locale.ROOT)
        return try {
            val intent = when {
                "wifi" in norm || "internet" in norm -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                    } else {
                        Intent(Settings.ACTION_WIFI_SETTINGS)
                    }
                }
                "blue" in norm -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                "vol" in norm || "sound" in norm -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Intent(Settings.Panel.ACTION_VOLUME)
                    } else {
                        Intent(Settings.ACTION_SOUND_SETTINGS)
                    }
                }
                "disp" in norm || "bright" in norm -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
                "home" in norm -> {
                    context.packageManager.getLaunchIntentForPackage("com.google.android.apps.chromecast.app")
                        ?: Intent(Settings.ACTION_SETTINGS)
                }
                else -> Intent(Settings.ACTION_SETTINGS)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            PhoneExecutionResult(true, "Opened $target settings.")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Could not open $target settings.")
        }
    }

    private fun lookupContactPhone(context: Context, contactName: String): String? {
        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContacts) return null

        return try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                uri,
                projection,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$contactName%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(1)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Contact lookup failed", e)
            null
        }
    }
}
