package com.cybermate.app.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.TriggerType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AutomationScheduler(private val context: Context) {

    fun scheduleRule(rule: AutomationRule) {
        val wm = WorkManager.getInstance(context)
        val uniqueName = "cybermate_rule_${rule.id}"
        if (!rule.enabled) {
            wm.cancelUniqueWork(uniqueName)
            cancelDailyAlarm(rule.id)
            return
        }

        val inputData = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, rule.id)
            .build()

        when (rule.triggerType) {
            TriggerType.DAILY_TIME -> {
                wm.cancelUniqueWork(uniqueName)
                scheduleDailyAlarm(rule.id, rule.triggerValue)
            }
            TriggerType.INTERVAL_HOURS -> {
                cancelDailyAlarm(rule.id)
                val hours = rule.triggerValue.toLongOrNull()?.coerceAtLeast(1L) ?: 4L
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<AutomationWorker>(hours, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setInputData(inputData)
                    .build()
                wm.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            else -> {
                cancelDailyAlarm(rule.id)
            }
        }
    }

    fun rescheduleAllEnabled(rules: List<AutomationRule>) {
        rules.filter { it.enabled }.forEach { scheduleRule(it) }
    }

    fun runNow(ruleId: String) {
        val inputData = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, ruleId)
            .build()
        val req = OneTimeWorkRequestBuilder<AutomationWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(inputData)
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }

    fun cancelRule(ruleId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("cybermate_rule_$ruleId")
        cancelDailyAlarm(ruleId)
    }

    private fun scheduleDailyAlarm(ruleId: String, hhmm: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = computeNextDailyTriggerMillis(hhmm)
        val pi = buildAlarmPendingIntent(ruleId) ?: return
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun cancelDailyAlarm(ruleId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        buildAlarmPendingIntent(ruleId)?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildAlarmPendingIntent(ruleId: String): PendingIntent? {
        val intent = Intent(context, AutomationAlarmReceiver::class.java).apply {
            action = "com.cybermate.app.ACTION_DAILY_RULE_${ruleId}"
            putExtra(AutomationWorker.KEY_RULE_ID, ruleId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, ruleId.hashCode(), intent, flags)
    }

    companion object {
        fun computeNextDailyTriggerMillis(
            hhmm: String,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val parts = hhmm.trim().split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
            val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
            val target = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMillis + 5000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            return target.timeInMillis
        }

        fun formatNextTriggerLabel(
            triggerType: TriggerType,
            triggerValue: String,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            return when (triggerType) {
                TriggerType.DAILY_TIME -> {
                    val next = computeNextDailyTriggerMillis(triggerValue, nowMillis)
                    val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                    "下次预计触发：${sdf.format(Date(next))}"
                }
                TriggerType.INTERVAL_HOURS -> {
                    val hours = triggerValue.toLongOrNull()?.coerceAtLeast(1L) ?: 4L
                    "每 ${hours} 小时联网执行"
                }
                else -> ""
            }
        }
    }
}
