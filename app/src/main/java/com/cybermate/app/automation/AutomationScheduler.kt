package com.cybermate.app.automation

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.TriggerType
import java.util.Calendar
import java.util.concurrent.TimeUnit

class AutomationScheduler(private val context: Context) {

    fun scheduleRule(rule: AutomationRule) {
        val wm = WorkManager.getInstance(context)
        val uniqueName = "cybermate_rule_${rule.id}"
        if (!rule.enabled) {
            wm.cancelUniqueWork(uniqueName)
            return
        }

        val inputData = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, rule.id)
            .build()

        when (rule.triggerType) {
            TriggerType.DAILY_TIME -> {
                val delayMinutes = computeInitialDelayMinutes(rule.triggerValue)
                val req = PeriodicWorkRequestBuilder<AutomationWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                    .setInputData(inputData)
                    .build()
                wm.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            TriggerType.INTERVAL_HOURS -> {
                val hours = rule.triggerValue.toLongOrNull()?.coerceAtLeast(1L) ?: 4L
                val req = PeriodicWorkRequestBuilder<AutomationWorker>(hours, TimeUnit.HOURS)
                    .setInputData(inputData)
                    .build()
                wm.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            else -> Unit
        }
    }

    fun runNow(ruleId: String) {
        val inputData = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, ruleId)
            .build()
        val req = OneTimeWorkRequestBuilder<AutomationWorker>()
            .setInputData(inputData)
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }

    fun cancelRule(ruleId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("cybermate_rule_$ruleId")
    }

    private fun computeInitialDelayMinutes(hhmm: String): Long {
        val parts = hhmm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        return ((target.timeInMillis - now.timeInMillis) / 60000L).coerceAtLeast(1L)
    }
}
