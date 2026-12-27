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
        val app = applicationContext as CyberMateApp
        val rule = app.automationRepository.getRule(ruleId) ?: return Result.success()
        if (!rule.enabled) return Result.success()

        val result = app.agentEngine.runAutonomousTask(rule.actionPrompt)
        return if (result.isSuccess) {
            val summary = result.getOrNull().orEmpty().ifBlank { "执行完成" }
            val autoDisabled = app.automationRepository.recordExecution(rule.id, rule.name, true, summary)
            if (autoDisabled) app.scheduler.cancelRule(rule.id)
            Result.success()
        } else {
            val err = result.exceptionOrNull()?.message ?: "执行失败"
            val autoDisabled = app.automationRepository.recordExecution(rule.id, rule.name, false, err)
            if (autoDisabled) {
                app.scheduler.cancelRule(rule.id)
                Result.success()
            } else {
                Result.retry()
            }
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
        private const val CHANNEL_ID = "cybermate_bg_task"
        private const val NOTIFICATION_ID = 2049
    }
}
