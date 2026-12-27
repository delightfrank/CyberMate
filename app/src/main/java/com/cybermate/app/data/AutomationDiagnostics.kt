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
    val summaryText: String,
    val channelHealthSummary: String = "",
    val taskReadinessSummary: String = ""
)

object AutomationDiagnostics {

    fun runPreflight(
        context: Context,
        config: ApiConfig,
        activeRuleCount: Int = -1
    ): PreflightReport {
        val notifOk = PermissionHelper.isNotificationGranted(context)
        val exactOk = PermissionHelper.canScheduleExactAlarms(context)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(context)
        val apiOk = config.apiKey.isNotBlank() && config.baseUrl.isNotBlank()

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val netOk = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val accEnabled = PermissionHelper.isAccessibilityEnabled(context)
        val accBound = com.cybermate.app.accessibility.CyberMateAccessibilityService.instance != null
        val accOk = accEnabled && accBound
        val notifListenerOk = PermissionHelper.isNotificationListenerEnabled(context)

        val coreItems = listOf(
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

        val perceptionItems = buildList {
            add(
                ChannelCheckItem(
                    name = "无障碍服务（读屏与截屏识字）",
                    passed = accOk,
                    detail = when {
                        accOk -> "已连接，支持读屏、跨 App 操作与实时截屏 OCR"
                        accEnabled && !accBound -> "系统无障碍开关已开但服务未绑定，请先关闭再重新开启一次"
                        else -> "未在系统无障碍中开启，read_screen 与 capture_screen_ocr 不可用"
                    }
                )
            )
            add(
                ChannelCheckItem(
                    name = "通知使用权（取件码与账单感知）",
                    passed = notifListenerOk,
                    detail = if (notifListenerOk) "已开启，可自动捕获取件码与通知" else "未开启，get_recent_notifications 无法读取外部应用通知"
                )
            )
            if (activeRuleCount >= 0) {
                add(
                    ChannelCheckItem(
                        name = "已启用定时规则",
                        passed = activeRuleCount > 0,
                        detail = if (activeRuleCount > 0) {
                            "当前有 $activeRuleCount 条生效规则待调度"
                        } else {
                            "当前为 0 条启用规则：通道正常但没有任何待执行的定时任务"
                        }
                    )
                )
            }
        }

        val items = coreItems + perceptionItems
        val coreAllOk = coreItems.all { it.passed }
        val failedCore = coreItems.filter { !it.passed }.joinToString("；") { "${it.name}(${it.detail})" }
        val failedPerception = perceptionItems.filter { it.name != "已启用定时规则" && !it.passed }
            .joinToString("；") { "${it.name}(${it.detail})" }

        val channelHealthSummary = when {
            coreAllOk && failedPerception.isBlank() -> "✅ 通道健康：7 项基础与感知通道全部就绪"
            coreAllOk -> "⚠️ 定时基础 5 项通过；感知扩展未开：$failedPerception"
            else -> "❌ 通道异常：$failedCore"
        }
        val taskReadinessSummary = when {
            activeRuleCount > 0 -> "✅ 任务调度：当前有 $activeRuleCount 条生效规则待执行"
            activeRuleCount == 0 -> "💡 任务状态：当前为 0 条启用规则（默认早报/低电量均为停用），明早不会触发；可在对话里说“明早 08:00 一次性叫醒我”或在规则页启用早报。"
            else -> ""
        }
        val summary = buildString {
            appendLine("【通道健康】$channelHealthSummary")
            if (taskReadinessSummary.isNotBlank()) {
                appendLine("【任务状态】$taskReadinessSummary")
            }
        }.trim()
        return PreflightReport(
            allPassed = items.all { it.passed },
            items = items,
            summaryText = summary,
            channelHealthSummary = channelHealthSummary,
            taskReadinessSummary = taskReadinessSummary
        )
    }
}
