package com.cybermate.app.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.cybermate.app.CyberMateApp
import com.cybermate.app.model.NotificationTag
import com.cybermate.app.model.TriggerType
import com.cybermate.app.security.PrivacyGuard
import com.cybermate.app.widget.CyberMateWidgetProvider

class CyberMateNotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || sbn.isOngoing || PrivacyGuard.isSensitivePackage(pkg)) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val app = applicationContext as? CyberMateApp ?: return
        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)

        val captured = app.notificationRepository.record(pkg, appLabel, title, text) ?: return
        if (captured.tag == NotificationTag.PICKUP_CODE) {
            CyberMateWidgetProvider.refreshAll(applicationContext)
        }

        val fullText = "${captured.appLabel} ${captured.title} ${captured.text} ${captured.tag.label}"
        val triggerContext = "【触发通知上下文】来源=${captured.appLabel} | 标题=${captured.title} | 正文=${captured.text.take(200)}"
        app.automationRepository.rules.value
            .filter { it.enabled && it.triggerType == TriggerType.NOTIFICATION_RECEIVED }
            .filter { rule ->
                val kw = rule.triggerValue.trim()
                kw.isEmpty() || fullText.contains(kw, ignoreCase = true)
            }
            .forEach { rule ->
                app.scheduler.runNow(rule.id, isTestRun = false, triggerContext = triggerContext)
            }
    }
}
