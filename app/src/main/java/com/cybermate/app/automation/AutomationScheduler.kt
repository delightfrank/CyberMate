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
            TriggerType.ONE_SHOT_TIME -> {
                wm.cancelUniqueWork(uniqueName)
                val triggerAt = computeOneShotTriggerMillis(rule.triggerValue)
                scheduleExactOrIdleAlarm(rule.id, triggerAt)
            }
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

    fun scheduleDelayedRetryAlarm(ruleId: String, delayMinutes: Int) {
        val triggerAt = System.currentTimeMillis() + delayMinutes.coerceIn(1, 60) * 60_000L
        scheduleExactOrIdleAlarm(ruleId, triggerAt)
    }

    private fun scheduleDailyAlarm(ruleId: String, hhmm: String) {
        val triggerAt = computeNextDailyTriggerMillis(hhmm)
        scheduleExactOrIdleAlarm(ruleId, triggerAt)
    }

    private fun scheduleExactOrIdleAlarm(ruleId: String, triggerAtMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildAlarmPendingIntent(ruleId) ?: return
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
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

        fun computeOneShotTriggerMillis(
            value: String,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val clean = value.trim().lowercase(Locale.ROOT)
            val relMinMatch = Regex("^\\+?(\\d+)\\s*m(?:in)?$").find(clean)
            if (relMinMatch != null) {
                val mins = relMinMatch.groupValues[1].toLongOrNull()?.coerceIn(1L, 10080L) ?: 10L
                return nowMillis + mins * 60_000L
            }
            val relHourMatch = Regex("^\\+?(\\d+)\\s*h(?:our)?$").find(clean)
            if (relHourMatch != null) {
                val hours = relHourMatch.groupValues[1].toLongOrNull()?.coerceIn(1L, 168L) ?: 1L
                return nowMillis + hours * 3_600_000L
            }
            val fullDateRegex = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})\\s+(\\d{1,2}):(\\d{2})$")
            fullDateRegex.find(clean)?.let { m ->
                val y = m.groupValues[1].toInt()
                val mo = m.groupValues[2].toInt().coerceIn(1, 12) - 1
                val d = m.groupValues[3].toInt().coerceIn(1, 31)
                val h = m.groupValues[4].toInt().coerceIn(0, 23)
                val min = m.groupValues[5].toInt().coerceIn(0, 59)
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, mo)
                    set(Calendar.DAY_OF_MONTH, d)
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, min)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                return cal.timeInMillis.coerceAtLeast(nowMillis + 5_000L)
            }
            val mdRegex = Regex("^(\\d{1,2})-(\\d{1,2})\\s+(\\d{1,2}):(\\d{2})$")
            mdRegex.find(clean)?.let { m ->
                val mo = m.groupValues[1].toInt().coerceIn(1, 12) - 1
                val d = m.groupValues[2].toInt().coerceIn(1, 31)
                val h = m.groupValues[3].toInt().coerceIn(0, 23)
                val min = m.groupValues[4].toInt().coerceIn(0, 59)
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.MONTH, mo)
                    set(Calendar.DAY_OF_MONTH, d)
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, min)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                return cal.timeInMillis.coerceAtLeast(nowMillis + 5_000L)
            }
            return computeNextDailyTriggerMillis(value, nowMillis)
        }

        fun containsAmbiguousDateText(raw: String): Boolean {
            val clean = raw.trim()
            if (clean.isEmpty()) return false
            if (Regex("^\\d{4}-\\d{1,2}-\\d{1,2}\\s+\\d{1,2}:\\d{2}$").matches(clean)) return false
            if (Regex("^\\+?\\d+\\s*[mh](?:in|our)?$", RegexOption.IGNORE_CASE).matches(clean)) return false
            return listOf("明天", "后天", "大后天", "下周", "号").any { clean.contains(it) }
        }

        fun formatExactResolvedDateTime(
            triggerType: TriggerType,
            triggerValue: String,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            val ts = when (triggerType) {
                TriggerType.ONE_SHOT_TIME -> computeOneShotTriggerMillis(triggerValue, nowMillis)
                TriggerType.DAILY_TIME -> computeNextDailyTriggerMillis(triggerValue, nowMillis)
                else -> return ""
            }
            val cal = Calendar.getInstance().apply { timeInMillis = ts }
            val weekday = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.SUNDAY -> "周日"
                Calendar.MONDAY -> "周一"
                Calendar.TUESDAY -> "周二"
                Calendar.WEDNESDAY -> "周三"
                Calendar.THURSDAY -> "周四"
                Calendar.FRIDAY -> "周五"
                else -> "周六"
            }
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            val hm = SimpleDateFormat("HH:mm", Locale.CHINA)
            return "${sdf.format(Date(ts))} ($weekday) ${hm.format(Date(ts))}"
        }

        fun formatNextTriggerLabel(
            triggerType: TriggerType,
            triggerValue: String,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            return when (triggerType) {
                TriggerType.ONE_SHOT_TIME -> {
                    "一次性：" + formatExactResolvedDateTime(triggerType, triggerValue, nowMillis)
                }
                TriggerType.DAILY_TIME -> {
                    "下次：" + formatExactResolvedDateTime(triggerType, triggerValue, nowMillis)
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
