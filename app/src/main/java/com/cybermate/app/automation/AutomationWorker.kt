package com.cybermate.app.automation

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cybermate.app.CyberMateApp

class AutomationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ruleId = inputData.getString(KEY_RULE_ID) ?: return Result.failure()
        val app = applicationContext as CyberMateApp
        val rule = app.automationRepository.getRule(ruleId) ?: return Result.success()

        val result = app.agentEngine.runAutonomousTask(rule.actionPrompt)
        return if (result.isSuccess) {
            val summary = result.getOrNull().orEmpty().ifBlank { "执行完成" }
            app.automationRepository.recordExecution(rule.id, rule.name, true, summary)
            Result.success()
        } else {
            val err = result.exceptionOrNull()?.message ?: "执行失败"
            app.automationRepository.recordExecution(rule.id, rule.name, false, err)
            Result.retry()
        }
    }

    companion object {
        const val KEY_RULE_ID = "rule_id"
    }
}
