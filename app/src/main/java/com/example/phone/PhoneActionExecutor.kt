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

data class PhoneExecutionResult(
    val success: Boolean,
    val statusHindi: String
)

object PhoneActionExecutor {

    fun makePhoneCall(context: Context, target: String): PhoneExecutionResult {
        val cleaned = target.trim()
        if (cleaned.isBlank()) {
            val dialIntent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(dialIntent)
            return PhoneExecutionResult(true, "डायलर खोल दिया गया है।")
        }

        val resolvedNumber = if (cleaned.any { it.isDigit() } && cleaned.count { it.isLetter() } == 0) {
            cleaned
        } else {
            lookupContactPhone(context, cleaned) ?: cleaned
        }

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val isDigits = resolvedNumber.any { it.isDigit() }
        return try {
            if (isDigits && hasCallPermission) {
                val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$resolvedNumber")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(callIntent)
                PhoneExecutionResult(true, "$cleaned को कॉल लगाई जा रही है।")
            } else {
                val dialUri = if (isDigits) Uri.parse("tel:$resolvedNumber") else Uri.parse("tel:")
                val dialIntent = Intent(Intent.ACTION_DIAL, dialUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(dialIntent)
                PhoneExecutionResult(true, "$cleaned के लिए डायलर खोला गया है।")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate call", e)
            PhoneExecutionResult(false, "कॉल शुरू नहीं हो सकी: ${e.localizedMessage ?: "त्रुटि"}")
        }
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

    fun sendWhatsAppMessage(
        context: Context,
        recipientOrPhone: String,
        message: String
    ): PhoneExecutionResult {
        val body = message.trim().ifBlank { "नमस्ते!" }
        val encodedMsg = URLEncoder.encode(body, StandardCharsets.UTF_8.name())
        val phoneCandidate = if (recipientOrPhone.any { it.isDigit() } && recipientOrPhone.count { it.isLetter() } == 0) {
            recipientOrPhone.filter { it.isDigit() || it == '+' }
        } else if (recipientOrPhone.isNotBlank()) {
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
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(waIntent)
                PhoneExecutionResult(true, "$recipientOrPhone को WhatsApp मैसेज भेजने के लिए तैयार है।")
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, body)
                    setPackage("com.whatsapp")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (shareIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(shareIntent)
                    PhoneExecutionResult(true, "WhatsApp खोला गया है, कृपया संपर्क चुनें।")
                } else {
                    val chooser = Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, body)
                        },
                        "मैसेज भेजें"
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(chooser)
                    PhoneExecutionResult(true, "शेयर शीट खोली गई है।")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp send failed", e)
            PhoneExecutionResult(false, "WhatsApp नहीं खुल सका।")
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
                PhoneExecutionResult(true, "Opened Gmail compose${if (safeRecipient.isNotEmpty()) " for $safeRecipient" else ""}.")
            } else {
                val chooser = Intent.createChooser(baseIntent, "Send Email")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
                PhoneExecutionResult(true, "Gmail not found; opened email app chooser.")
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
