package com.example.services

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.core.security.SensitiveDataFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

data class SafeNotificationItem(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val body: String,
    val postedAt: Long,
)

/**
 * Optional user-enabled NotificationListenerService that buffers non-sensitive notifications
 * in memory and automatically drops OTP, password, or authentication alerts.
 */
class MaxxenNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val MAX_BUFFERED = 25
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val recentItems = CopyOnWriteArrayList<SafeNotificationItem>()

        fun getRecentNotifications(limit: Int = 5): List<SafeNotificationItem> {
            return recentItems.take(limit.coerceIn(1, MAX_BUFFERED))
        }

        fun clearCachedNotifications() {
            recentItems.clear()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        runCatching {
            activeNotifications?.take(MAX_BUFFERED)?.forEach { sbn ->
                recordSafeNotification(sbn)
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        recordSafeNotification(sbn)
    }

    private fun recordSafeNotification(sbn: StatusBarNotification) {
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        // Never collect OTPs, passwords, verification codes, or auth credentials
        if (SensitiveDataFilter.containsSensitiveCredential(title) ||
            SensitiveDataFilter.containsSensitiveCredential(text)
        ) {
            return
        }

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(sbn.packageName)

        val item = SafeNotificationItem(
            packageName = sbn.packageName,
            appLabel = appLabel,
            title = title.take(80),
            body = text.take(180),
            postedAt = sbn.postTime,
        )

        recentItems.add(0, item)
        while (recentItems.size > MAX_BUFFERED) {
            recentItems.removeAt(recentItems.lastIndex)
        }
    }
}
