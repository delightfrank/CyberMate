package com.cybermate.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cybermate.app.accessibility.CyberMateAccessibilityService

data class PermissionItemStatus(
    val id: String,
    val title: String,
    val description: String,
    val isGranted: Boolean,
    val isCritical: Boolean = true
)

object PermissionHelper {

    fun checkAll(context: Context): List<PermissionItemStatus> {
        val notifGranted = isNotificationGranted(context)
        val batteryGranted = isIgnoringBatteryOptimizations(context)
        val exactAlarmGranted = canScheduleExactAlarms(context)
        val installGranted = canRequestPackageInstalls(context)
        val micGranted = isMicrophoneGranted(context)
        val overlayGranted = Settings.canDrawOverlays(context)
        val accessibilityGranted = isAccessibilityEnabled(context)
        val notifListenerGranted = isNotificationListenerEnabled(context)

        return listOf(
            PermissionItemStatus(
                id = "notification",
                title = "通知提醒权限",
                description = "用于接收自动化早报、低电量关心与后台任务结果提醒。",
                isGranted = notifGranted,
                isCritical = true
            ),
            PermissionItemStatus(
                id = "battery",
                title = "后台保活（忽略电池优化）",
                description = "防止系统休眠杀后台，保证定时任务与充电触发稳定运行。",
                isGranted = batteryGranted,
                isCritical = true
            ),
            PermissionItemStatus(
                id = "exact_alarm",
                title = "精准每日定时（闹钟权限）",
                description = "允许按设定分钟（如 08:30）准点唤醒执行早报，不耗电常驻后台。",
                isGranted = exactAlarmGranted,
                isCritical = true
            ),
            PermissionItemStatus(
                id = "install",
                title = "应用内覆盖安装",
                description = "允许从 Gitee / GitHub 检查更新后直接拉起安装器升级版本。",
                isGranted = installGranted,
                isCritical = true
            ),
            PermissionItemStatus(
                id = "microphone",
                title = "麦克风语音输入",
                description = "开启后可在聊天框点击🎤语音输入指令，仅在按下说话时按需唤醒。",
                isGranted = micGranted,
                isCritical = false
            ),
            PermissionItemStatus(
                id = "accessibility",
                title = "无障碍服务（跨 App 读屏与操控）",
                description = "开启后搭子可读取非敏感界面并自动点击、输入和滑动（银行/支付界面默认禁止读取）。",
                isGranted = accessibilityGranted,
                isCritical = false
            ),
            PermissionItemStatus(
                id = "notif_listener",
                title = "通知使用权（通知栏感知）",
                description = "开启后搭子可提取快递取件码与账单摘要（已自动屏蔽敏感支付应用并支持脱敏）。",
                isGranted = notifListenerGranted,
                isCritical = false
            ),
            PermissionItemStatus(
                id = "overlay",
                title = "悬浮窗与后台弹出",
                description = "跨 App 执行操作时在右上角显示「急停」悬浮按钮，随时一键中止。",
                isGranted = overlayGranted,
                isCritical = false
            )
        )
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return true
        return am.canScheduleExactAlarms()
    }

    fun isMicrophoneGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startSafely(context, intent) { openAppDetailsSettings(context) }
        } else {
            openAppDetailsSettings(context)
        }
    }

    fun isNotificationGranted(context: Context): Boolean {
        val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent) { openAppDetailsSettings(context) }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimization(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent) {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startSafely(context, fallback) { openAppDetailsSettings(context) }
        }
    }

    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startSafely(context, intent) { openAppDetailsSettings(context) }
        } else {
            openAppDetailsSettings(context)
        }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent) { openAppDetailsSettings(context) }
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (CyberMateAccessibilityService.instance != null) return true
        val expected = ComponentName(context, CyberMateAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(":").any { it.equals(expected, ignoreCase = true) }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent) { openAppDetailsSettings(context) }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent) { openAppDetailsSettings(context) }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun startSafely(context: Context, intent: Intent, onFailure: () -> Unit) {
        runCatching { context.startActivity(intent) }.onFailure { onFailure() }
    }
}
