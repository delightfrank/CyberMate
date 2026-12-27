package com.cybermate.app.automation

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cybermate.app.CyberMateApp
import com.cybermate.app.model.TriggerType
import com.cybermate.app.widget.CyberMateWidgetProvider

class DeviceEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CyberMateApp ?: return
        val snap = app.deviceHelper.getSnapshot()
        app.petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
        CyberMateWidgetProvider.refreshAll(context)

        val action = intent.action ?: return
        val isExactAlarmGranted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (action == Intent.ACTION_BOOT_COMPLETED || isExactAlarmGranted) {
            val expiredIds = app.scheduler.rescheduleAllEnabled(app.automationRepository.rules.value)
            expiredIds.forEach { expiredId ->
                val ruleName = app.automationRepository.getRule(expiredId)?.name.orEmpty()
                app.automationRepository.markExpiredIfPast(expiredId)
                app.memoryRepository.expireMemoriesForRule(expiredId, ruleName)
            }
            return
        }

        val triggerType = when (action) {
            Intent.ACTION_POWER_CONNECTED -> TriggerType.CHARGING_CONNECTED
            Intent.ACTION_BATTERY_LOW -> TriggerType.BATTERY_LOW
            else -> null
        } ?: return

        app.automationRepository.rules.value
            .filter { it.enabled && it.triggerType == triggerType }
            .forEach { rule ->
                app.scheduler.runNow(rule.id)
            }
    }
}
