package com.cybermate.app.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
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

    fun scheduleRule(rule: AutomationRule): Long? {
        val wm = WorkManager.getInstance(context)
        val uniqueName = "cybermate_rule_${rule.id}"
        if (!rule.enabled) {
            wm.cancelUniqueWork(uniqueName)
            cancelDailyAlarm(rule.id)
            return null
        }

        val inputData = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, rule.id)
            .build()

        return when (rule.triggerType) {
            TriggerType.ONE_SHOT_TIME -> {
                wm.cancelUniqueWork(uniqueName)
                val now = System.currentTimeMillis()
                val triggerAt = rule.scheduledTriggerAt?.takeIf { it > now - 30_000L }
                    ?: parseOneShotTrigger(rule.triggerValue, now).triggerAtMillis
                if (triggerAt == null || triggerAt <= now - 30_000L) {
                    cancelDailyAlarm(rule.id)
                    null
                } else {
                    val safeAt = triggerAt.coerceAtLeast(now + 2_000L)
                    scheduleExactOrIdleAlarm(rule.id, safeAt)
                    safeAt
                }
            }
            TriggerType.DAILY_TIME -> {
                wm.cancelUniqueWork(uniqueName)
                val triggerAt = computeNextDailyTriggerMillis(rule.triggerValue)
                scheduleExactOrIdleAlarm(rule.id, triggerAt)
                triggerAt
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
                null
            }
            TriggerType.CHARGING_CONNECTED -> {
                cancelDailyAlarm(rule.id)
                val constraints = Constraints.Builder()
                    .setRequiresCharging(true)
                    .build()
                val req = OneTimeWorkRequestBuilder<AutomationWorker>()
                    .setConstraints(constraints)
                    .setInputData(inputData)
                    .build()
                wm.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, req)
                null
            }
            TriggerType.BATTERY_LOW -> {
                cancelDailyAlarm(rule.id)
                val req = PeriodicWorkRequestBuilder<AutomationWorker>(15, TimeUnit.MINUTES)
                    .setInputData(inputData)
                    .build()
                wm.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.UPDATE, req)
                null
            }
            else -> {
                cancelDailyAlarm(rule.id)
                null
            }
        }
    }

    fun scheduleChargingCooldownRequeue(ruleId: String, delayMinutes: Long = 30L) {
        val wm = WorkManager.getInstance(context)
        val inputData = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, ruleId)
            .build()
        val constraints = Constraints.Builder()
            .setRequiresCharging(true)
            .build()
        val req = OneTimeWorkRequestBuilder<AutomationWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(5L), TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setInputData(inputData)
            .build()
        wm.enqueueUniqueWork("cybermate_rule_$ruleId", ExistingWorkPolicy.REPLACE, req)
    }

    fun rescheduleAllEnabled(rules: List<AutomationRule>): List<String> {
        val expiredOneShotIds = mutableListOf<String>()
        rules.filter { it.enabled }.forEach { rule ->
            val scheduledAt = scheduleRule(rule)
            if (rule.triggerType == TriggerType.ONE_SHOT_TIME && scheduledAt == null) {
                expiredOneShotIds.add(rule.id)
            }
        }
        return expiredOneShotIds
    }

    fun runNow(ruleId: String, isTestRun: Boolean = false, triggerContext: String = "") {
        val builder = Data.Builder()
            .putString(AutomationWorker.KEY_RULE_ID, ruleId)
            .putBoolean(AutomationWorker.KEY_IS_TEST_RUN, isTestRun)
        if (triggerContext.isNotBlank()) {
            builder.putString(AutomationWorker.KEY_TRIGGER_CONTEXT, triggerContext)
        }
        val req = OneTimeWorkRequestBuilder<AutomationWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(builder.build())
            .build()
        val uniqueWorkName = if (isTestRun) "cybermate_test_$ruleId" else "cybermate_exec_$ruleId"
        WorkManager.getInstance(context).enqueueUniqueWork(uniqueWorkName, ExistingWorkPolicy.KEEP, req)
    }

    fun cancelOneShotAlarm(ruleId: String) {
        cancelDailyAlarm(ruleId)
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

    data class OneShotParseResult(
        val triggerAtMillis: Long?,
        val normalizedValue: String,
        val error: String? = null
    )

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

        fun parseOneShotTrigger(
            value: String,
            nowMillis: Long = System.currentTimeMillis()
        ): OneShotParseResult {
            val clean = value.trim()
            val lower = clean.lowercase(Locale.ROOT)
            val normFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)

            val relMinMatch = Regex("^\\+?(\\d+)\\s*m(?:in)?$").find(lower)
            if (relMinMatch != null) {
                val mins = relMinMatch.groupValues[1].toLongOrNull()?.coerceIn(1L, 10080L) ?: 10L
                val ts = nowMillis + mins * 60_000L
                return OneShotParseResult(ts, normFmt.format(Date(ts)), null)
            }
            val relHourMatch = Regex("^\\+?(\\d+)\\s*h(?:our)?$").find(lower)
            if (relHourMatch != null) {
                val hours = relHourMatch.groupValues[1].toLongOrNull()?.coerceIn(1L, 168L) ?: 1L
                val ts = nowMillis + hours * 3_600_000L
                return OneShotParseResult(ts, normFmt.format(Date(ts)), null)
            }

            val fullDateRegex = Regex("^(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})[t\\s]+(\\d{1,2}):(\\d{2})(?::\\d{2})?$")
            fullDateRegex.find(lower)?.let { m ->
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
                val ts = cal.timeInMillis
                if (ts < nowMillis - 30_000L) {
                    return OneShotParseResult(
                        null,
                        normFmt.format(Date(ts)),
                        "设定时间 (${normFmt.format(Date(ts))}) 早于当前时间 (${normFmt.format(Date(nowMillis))})，请核对年份和日期后重新设置"
                    )
                }
                return OneShotParseResult(ts, normFmt.format(Date(ts)), null)
            }

            val mdRegex = Regex("^(\\d{1,2})[-/月](\\d{1,2})日?\\s+(\\d{1,2}):(\\d{2})$")
            mdRegex.find(clean)?.let { m ->
                val mo = m.groupValues[1].toInt().coerceIn(1, 12) - 1
                val d = m.groupValues[2].toInt().coerceIn(1, 31)
                val h = m.groupValues[3].toInt().coerceIn(0, 23)
                val min = m.groupValues[4].toInt().coerceIn(0, 59)
                val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.MONTH, mo)
                    set(Calendar.DAY_OF_MONTH, d)
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, min)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis < nowMillis - 30_000L &&
                    nowCal.get(Calendar.MONTH) == Calendar.DECEMBER &&
                    (mo == Calendar.JANUARY || mo == Calendar.FEBRUARY)
                ) {
                    cal.add(Calendar.YEAR, 1)
                }
                val ts = cal.timeInMillis
                if (ts < nowMillis - 30_000L) {
                    return OneShotParseResult(
                        null,
                        normFmt.format(Date(ts)),
                        "设定时间 (${normFmt.format(Date(ts))}) 早于当前时间 (${normFmt.format(Date(nowMillis))})，请使用完整格式 yyyy-MM-dd HH:mm"
                    )
                }
                return OneShotParseResult(ts, normFmt.format(Date(ts)), null)
            }

            return OneShotParseResult(
                null,
                clean,
                "无法解析一次性时间「$value」，请使用精确格式 yyyy-MM-dd HH:mm（例如 2026-12-28 08:00）或 +30m"
            )
        }

        fun computeOneShotTriggerMillis(
            value: String,
            nowMillis: Long = System.currentTimeMillis()
        ): Long = parseOneShotTrigger(value, nowMillis).triggerAtMillis ?: -1L

        fun containsAmbiguousDateText(raw: String): Boolean {
            val clean = raw.trim()
            if (clean.isEmpty()) return false
            if (Regex("^\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}[T\\s]+\\d{1,2}:\\d{2}(?::\\d{2})?$", RegexOption.IGNORE_CASE).matches(clean)) return false
            if (Regex("^\\+?\\d+\\s*[mh](?:in|our)?$", RegexOption.IGNORE_CASE).matches(clean)) return false
            return listOf("明天", "后天", "大后天", "下周", "号").any { clean.contains(it) }
        }

        fun formatExactResolvedDateTime(
            triggerType: TriggerType,
            triggerValue: String,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            val ts = when (triggerType) {
                TriggerType.ONE_SHOT_TIME -> {
                    val parsed = computeOneShotTriggerMillis(triggerValue, nowMillis)
                    if (parsed <= 0L) return "已过期或格式无效 ($triggerValue)"
                    parsed
                }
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
