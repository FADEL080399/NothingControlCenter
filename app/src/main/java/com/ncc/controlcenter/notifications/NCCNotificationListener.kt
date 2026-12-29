package com.ncc.controlcenter.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NCCNotification(val key: String, val app: String, val title: String, val text: String)

class NCCNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() { super.onListenerConnected(); publishActive() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { publishActive() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { publishActive() }

    private fun publishActive() {
        val values = try { activeNotifications.orEmpty().take(40).map { sbn ->
            val extras = sbn.notification.extras
            NCCNotification(sbn.key, sbn.packageName.substringAfterLast('.'), extras.getCharSequence("android.title")?.toString().orEmpty(), extras.getCharSequence("android.text")?.toString().orEmpty())
        } } catch (_: Exception) { emptyList() }
        _items.value = values
    }

    companion object {
        private val _items = MutableStateFlow<List<NCCNotification>>(emptyList())
        val items = _items.asStateFlow()
    }
}
