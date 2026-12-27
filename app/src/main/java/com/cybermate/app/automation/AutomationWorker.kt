package com.cybermate.app.automation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.cybermate.app.CyberMateApp
import com.cybermate.app.R

class AutomationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ensureBgChannel()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("CyberMate 正在执行定时任务")
            .setContentText("完成后将自动结束并发送提醒")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result {
        val ruleId = inputData.getString(KEY_RULE_ID) ?: return Result.failure()
        val isTestRun = inputData.getBoolean(KEY_IS_TEST_RUN, false)
        val triggerContext = inputData.getString(KEY_TRIGGER_CONTEXT).orEmpty()
        val app = applicationContext as CyberMateApp
        val rule = app.automationRepository.tryBeginExecution(ruleId, isTestRun) ?: return Result.success()

        try {
            if (!isTestRun && rule.triggerType == com.cybermate.app.model.TriggerType.BATTERY_LOW) {
                val snap = app.deviceHelper.getSnapshot()
                val threshold = rule.triggerValue.toIntOrNull()?.coerceIn(5, 50) ?: 15
                if (snap.isCharging || snap.batteryPct > threshold) {
                    return Result.success()
                }
            }
            val cfg = app.settingsRepository.getConfig()
            val preflight = com.cybermate.app.data.AutomationDiagnostics.runPreflight(applicationContext, cfg)
            val notifOk = preflight.items.firstOrNull { it.name == "通知推送通道" }?.passed ?: true
            if (cfg.apiKey.isBlank()) {
                if (isTestRun) {
                    app.automationRepository.recordTestExecution(rule.id, rule.name, false, "未配置大模型 API Key")
                } else {
                    val outcome = app.automationRepository.recordFailureWithRetryPolicy(
                        rule.id,
                        rule.name,
                        "已到点触发，但未配置大模型 API Key"
                    )
                    if (outcome.autoDisabled) {
                        app.scheduler.cancelRule(rule.id)
                        app.memoryRepository.expireMemoriesForRule(rule.id, rule.name)
                        app.deviceHelper.sendNotification(
                            title = "⚠️ 规则已自动停用：${rule.name}",
                            body = "已到点触发但未配置 API Key，连续失败后已停用。",
                            quietEnabled = cfg.quietHoursEnabled,
                            quietStart = cfg.quietStartHour,
                            quietEnd = cfg.quietEndHour,
                            bypassQuietHours = true
                        )
                    }
                }
                return Result.success()
            }

            val effectivePrompt = if (triggerContext.isNotBlank()) {
                "${rule.actionPrompt}\n\n$triggerContext"
            } else {
                rule.actionPrompt
            }
            val result = app.agentEngine.runAutonomousTask(effectivePrompt)
            return if (result.isSuccess) {
                val rawSummary = result.getOrNull().orEmpty().ifBlank { "执行完成" }
                val receipt = if (!notifOk) "$rawSummary（⚠️ 注意：系统通知权限被回收，未弹出提醒）" else rawSummary
                if (isTestRun) {
                    app.automationRepository.recordTestExecution(rule.id, rule.name, true, receipt)
                } else {
                    val autoDisabled = app.automationRepository.recordExecution(rule.id, rule.name, true, receipt)
                    if (autoDisabled) {
                        app.scheduler.cancelRule(rule.id)
                        app.memoryRepository.expireMemoriesForRule(rule.id, rule.name)
                    } else if (rule.triggerType == com.cybermate.app.model.TriggerType.CHARGING_CONNECTED) {
                        app.scheduler.scheduleChargingCooldownRequeue(rule.id, delayMinutes = 30L)
                    }
                }
                Result.success()
            } else {
                val err = result.exceptionOrNull()?.message ?: "执行失败"
                if (isTestRun) {
                    app.automationRepository.recordTestExecution(rule.id, rule.name, false, err)
                } else {
                    val outcome = app.automationRepository.recordFailureWithRetryPolicy(rule.id, rule.name, err)
                    if (outcome.shouldRetry) {
                        app.scheduler.scheduleDelayedRetryAlarm(rule.id, outcome.retryDelayMinutes)
                    } else if (outcome.autoDisabled) {
                        app.scheduler.cancelRule(rule.id)
                        app.memoryRepository.expireMemoriesForRule(rule.id, rule.name)
                        app.deviceHelper.sendNotification(
                            title = "⚠️ 定时规则多次失败已停用：${rule.name}",
                            body = "失败原因：$err（已自动重试 ${outcome.maxRetries} 次均失败）",
                            quietEnabled = cfg.quietHoursEnabled,
                            quietStart = cfg.quietStartHour,
                            quietEnd = cfg.quietEndHour,
                            bypassQuietHours = true
                        )
                    }
                }
                Result.success()
            }
        } finally {
            app.automationRepository.finishExecution(ruleId)
        }
    }

    private fun ensureBgChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "CyberMate 后台定时任务",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    companion object {
        const val KEY_RULE_ID = "rule_id"
        const val KEY_IS_TEST_RUN = "is_test_run"
        const val KEY_TRIGGER_CONTEXT = "trigger_context"
        private const val CHANNEL_ID = "cybermate_bg_task"
        private const val NOTIFICATION_ID = 2049
    }
}
