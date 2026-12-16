package com.blacklauncher.app.services

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationSummary(
    val count: Int,
    val latestTitle: String?,
    val latestText: String?
) {
    val previewLine: String?
        get() = listOfNotNull(
            latestTitle?.takeIf { it.isNotBlank() },
            latestText?.takeIf { it.isNotBlank() }
        ).joinToString(": ").takeIf { it.isNotBlank() }
}

class BlackNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        publishActiveSummaries()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _summaries.value = emptyMap()
        _activePackages.value = emptySet()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        publishActiveSummaries()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        publishActiveSummaries()
    }

    private fun publishActiveSummaries() {
        val map = LinkedHashMap<String, NotificationSummary>()
        runCatching {
            val active = activeNotifications ?: return@runCatching
            for (sbn in active) {
                if (!sbn.isClearable || sbn.isOngoing) continue
                val pkg = sbn.packageName ?: continue
                val extras = sbn.notification?.extras
                val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                val prev = map[pkg]
                map[pkg] = if (prev == null) {
                    NotificationSummary(1, title, text)
                } else {
                    prev.copy(
                        count = prev.count + 1,
                        latestTitle = prev.latestTitle ?: title,
                        latestText = prev.latestText ?: text
                    )
                }
            }
        }
        _summaries.value = map
        _activePackages.value = map.keys
    }

    companion object {
        private val _summaries = MutableStateFlow<Map<String, NotificationSummary>>(emptyMap())
        val summaries: StateFlow<Map<String, NotificationSummary>> = _summaries.asStateFlow()

        private val _activePackages = MutableStateFlow<Set<String>>(emptySet())
        val activePackages: StateFlow<Set<String>> = _activePackages.asStateFlow()

        fun isEnabled(context: Context): Boolean =
            runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }.getOrDefault(false)
    }
}
