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

        when (rule.triggerType) {
            TriggerType.ONE_SHOT_TIME -> {
                val expectedTs = rule.scheduledTriggerAt
                    ?: AutomationScheduler.parseOneShotTrigger(rule.triggerValue).triggerAtMillis
                if (expectedTs == null) {
                    app.scheduler.cancelRule(rule.id)
                    return
                }
                val now = System.currentTimeMillis()
                // Early-fire guard: never fire more than 60s before target timestamp; reschedule instead.
                if (now < expectedTs - 60_000L) {
                    app.scheduler.scheduleRule(rule)
                    return
                }
                // Cancel one-shot alarm immediately so OS cannot redeliver a duplicate broadcast.
                app.scheduler.cancelOneShotAlarm(rule.id)
            }
            TriggerType.DAILY_TIME -> {
                app.scheduler.scheduleRule(rule)
            }
            else -> Unit
        }
        app.scheduler.runNow(rule.id, isTestRun = false)
    }
}
