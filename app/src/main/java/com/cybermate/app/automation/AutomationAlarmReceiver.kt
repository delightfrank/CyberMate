package com.cybermate.app.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cybermate.app.CyberMateApp
import com.cybermate.app.model.TriggerType

class AutomationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ruleId = intent.getStringExtra(AutomationWorker.KEY_RULE_ID) ?: return
        val app = context.applicationContext as? CyberMateApp ?: return
        val rule = app.automationRepository.getRule(ruleId) ?: return
        if (!rule.enabled) return

        // Only daily recurring alarms automatically reschedule for tomorrow; one-shot runs once.
        if (rule.triggerType == TriggerType.DAILY_TIME) {
            app.scheduler.scheduleRule(rule)
        }
        app.scheduler.runNow(rule.id)
    }
}
