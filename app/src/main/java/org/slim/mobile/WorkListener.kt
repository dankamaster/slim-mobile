package org.slim.mobile

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class WorkListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val channel = Rules.channel(sbn.packageName) ?: return
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        // Package-only diagnostic; no message or contact data recorded.
        prefs.edit().putString("last_$channel", sbn.packageName).apply()
        if (!prefs.getBoolean("enabled", false)) return
        val n = sbn.notification
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0 || (n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        val title = (n.extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: n.extras.getCharSequence(Notification.EXTRA_TITLE))?.toString() ?: return
        // Never read EXTRA_TEXT, messages, OTPs, or unrelated conversation payloads.
        Store(this).use { store ->
            val caseId = store.lookup(channel,title) ?: return
            store.add(caseId,channel,"notification",sbn.postTime,"notification",sbn.key+"|"+sbn.postTime)
        }
    }
}
