package com.cybermate.app.data

import android.Manifest
import android.annotation.SuppressLint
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
        val installGranted = canRequestPackageInstalls(context)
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
                id = "install",
                title = "应用内覆盖安装",
                description = "允许从 Gitee / GitHub 检查更新后直接拉起安装器升级版本。",
                isGranted = installGranted,
                isCritical = true
            ),
            PermissionItemStatus(
                id = "accessibility",
                title = "无障碍服务（跨 App 读屏与操控）",
                description = "开启后搭子可读取当前屏幕并替你自动点击、输入和滑动（含支付/删除拦截）。",
                isGranted = accessibilityGranted,
                isCritical = false
            ),
            PermissionItemStatus(
                id = "notif_listener",
                title = "通知使用权（通知栏感知）",
                description = "开启后搭子可自动提取快递取件码、消费账单与消息摘要，并触发通知规则。",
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
