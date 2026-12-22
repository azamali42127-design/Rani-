package com.example.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WhatsAppMessagePreview(
    val key: String,
    val sender: String,
    val message: String,
    val timestamp: Long
)

class RaniNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        val pkg = notification.packageName
        if (pkg != WHATSAPP_PACKAGE && pkg != WHATSAPP_BUSINESS_PACKAGE) return

        val extras = notification.notification?.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (sender.isBlank() || text.isBlank()) return
        if (text.contains("checking for new messages", ignoreCase = true)) return

        val item = WhatsAppMessagePreview(
            key = notification.key,
            sender = sender,
            message = text,
            timestamp = notification.postTime
        )
        val current = _unreadMessages.value.filterNot {
            it.sender == sender && it.message == text
        }
        _unreadMessages.value = (listOf(item) + current).take(15)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        _unreadMessages.value = _unreadMessages.value.filterNot { it.key == key }
    }

    companion object {
        private const val WHATSAPP_PACKAGE = "com.whatsapp"
        private const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"

        private val _unreadMessages = MutableStateFlow<List<WhatsAppMessagePreview>>(emptyList())
        val unreadMessages: StateFlow<List<WhatsAppMessagePreview>> = _unreadMessages.asStateFlow()

        fun clearUnread() {
            _unreadMessages.value = emptyList()
        }

        fun isNotificationAccessEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, RaniNotificationListenerService::class.java)
            return flat.split(":").any { entry ->
                ComponentName.unflattenFromString(entry) == component
            }
        }

        fun openNotificationAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
