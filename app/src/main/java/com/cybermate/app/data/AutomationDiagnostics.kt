package com.cybermate.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.cybermate.app.model.ApiConfig

data class ChannelCheckItem(
    val name: String,
    val passed: Boolean,
    val detail: String
)

data class PreflightReport(
    val allPassed: Boolean,
    val items: List<ChannelCheckItem>,
    val summaryText: String
)

object AutomationDiagnostics {

    fun runPreflight(context: Context, config: ApiConfig): PreflightReport {
        val notifOk = PermissionHelper.isNotificationGranted(context)
        val exactOk = PermissionHelper.canScheduleExactAlarms(context)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(context)
        val apiOk = config.apiKey.isNotBlank() && config.baseUrl.isNotBlank()

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val netOk = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val items = listOf(
            ChannelCheckItem(
                name = "通知推送通道",
                passed = notifOk,
                detail = if (notifOk) "正常，可发送提醒通知" else "通知权限未开启或被系统禁止，定时结果将无法弹出"
            ),
            ChannelCheckItem(
                name = "精准定时闹钟",
                passed = exactOk,
                detail = if (exactOk) "已授予精确闹钟权限，可准点唤醒" else "未开精确闹钟权限，可能被系统延迟合并"
            ),
            ChannelCheckItem(
                name = "后台防杀保活",
                passed = batteryOk,
                detail = if (batteryOk) "已忽略电池优化" else "建议开启「忽略电池优化」，防止夜间被系统强杀"
            ),
            ChannelCheckItem(
                name = "当前网络连接",
                passed = netOk,
                detail = if (netOk) "网络可用" else "无有效网络连接，联网型定时规则会失败"
            ),
            ChannelCheckItem(
                name = "大模型 API 配置",
                passed = apiOk,
                detail = if (apiOk) "已配置 (${config.modelName})" else "未填写 API Key 或 Base URL，自动化无法推理"
            )
        )

        val criticalOk = notifOk && netOk && apiOk
        val failedList = items.filter { !it.passed }.joinToString("；") { "${it.name}(${it.detail})" }
        val summary = if (items.all { it.passed }) {
            "✅ 全部 5 项运行通道自检通过，明早或定时到点可正常执行与回执。"
        } else {
            val prefix = if (criticalOk) "⚠️ 关键通道可用，但存在优化项：" else "❌ 检测到阻塞风险："
            "$prefix$failedList"
        }
        return PreflightReport(
            allPassed = items.all { it.passed },
            items = items,
            summaryText = summary
        )
    }
}
