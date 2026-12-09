package com.byarthokobi.dsboly.system

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class BolyNotificationListener : NotificationListenerService() {
    companion object {
        val recentNotifications = mutableListOf<String>()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras ?: return
        val title = extras.getString("android.title") ?: ""
        val text = extras.getCharSequence("android.text")?.toString() ?: ""
        if (title.isNotBlank() || text.isNotBlank()) {
            if (recentNotifications.size > 15) recentNotifications.removeAt(0)
            recentNotifications.add("$title: $text")
        }
    }
}
