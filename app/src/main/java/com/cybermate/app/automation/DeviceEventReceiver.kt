package com.cybermate.app.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cybermate.app.CyberMateApp
import com.cybermate.app.model.TriggerType
import com.cybermate.app.widget.CyberMateWidgetProvider

class DeviceEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CyberMateApp ?: return
        val snap = app.deviceHelper.getSnapshot()
        app.petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
        CyberMateWidgetProvider.refreshAll(context)

        val triggerType = when (intent.action) {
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
