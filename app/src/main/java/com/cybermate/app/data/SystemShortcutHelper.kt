package com.cybermate.app.data

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import com.cybermate.app.BuildConfig
import com.cybermate.app.R
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.tile.ScreenOcrTileService
import com.cybermate.app.widget.CyberMateWidgetProvider

data class AppCapabilitiesSnapshot(
    val versionName: String,
    val versionCode: Int,
    val pinnedWidgetCount: Int,
    val pinWidgetSupported: Boolean,
    val quickTileRegistered: Boolean,
    val quickTileAddSupported: Boolean,
    val shareIntentRegistered: Boolean,
    val accessibilityOnline: Boolean,
    val backupSupported: Boolean = true
) {
    fun formatSummary(): String = SystemShortcutHelper.formatCapabilitiesSummary(this)
}

object SystemShortcutHelper {

    fun getCapabilitiesSnapshot(context: Context): AppCapabilitiesSnapshot {
        val widgetManager = AppWidgetManager.getInstance(context)
        val widgetComponent = ComponentName(context, CyberMateWidgetProvider::class.java)
        val widgetIds = runCatching { widgetManager.getAppWidgetIds(widgetComponent) }.getOrDefault(IntArray(0))
        val pinWidgetSupported = runCatching { widgetManager.isRequestPinAppWidgetSupported }.getOrDefault(false)

        val pm = context.packageManager
        val tileIntent = Intent("android.service.quicksettings.action.QS_TILE").apply {
            setPackage(context.packageName)
        }
        val tileRegistered = runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentServices(tileIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(tileIntent, 0)
            }
            resolved.isNotEmpty()
        }.getOrDefault(false)

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(context.packageName)
        }
        val shareRegistered = runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(shareIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(shareIntent, 0)
            }
            resolved.isNotEmpty()
        }.getOrDefault(false)

        return AppCapabilitiesSnapshot(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            pinnedWidgetCount = widgetIds.size,
            pinWidgetSupported = pinWidgetSupported,
            quickTileRegistered = tileRegistered,
            quickTileAddSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            shareIntentRegistered = shareRegistered,
            accessibilityOnline = CyberMateAccessibilityService.instance != null,
            backupSupported = true
        )
    }

    fun formatCapabilitiesSummary(snapshot: AppCapabilitiesSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("📱 CyberMate 客户端能力实况：")
        sb.appendLine("- 当前版本：v${snapshot.versionName} (versionCode ${snapshot.versionCode})")
        sb.appendLine(
            "- 桌面小组件：已添加 ${snapshot.pinnedWidgetCount} 个" +
                if (snapshot.pinWidgetSupported) "（支持应用内一键固定）" else "（当前桌面需手动长按添加）"
        )
        sb.appendLine(
            "- 下拉快捷磁贴「阿米娅看屏」：" +
                (if (snapshot.quickTileRegistered) "已在清单注册" else "未检测到注册") +
                (if (snapshot.quickTileAddSupported) "（支持 Android 13+ 一键弹窗添加）" else "（需下拉控制中心手动编辑拖入）")
        )
        sb.appendLine(
            "- 系统分享直达（「发给阿米娅」）：" +
                if (snapshot.shareIntentRegistered) "已注册（支持文本与图片分享/打开方式）" else "未检测到分享入口"
        )
        sb.appendLine(
            "- 无障碍实时看屏服务：" +
                if (snapshot.accessibilityOnline) "运行中" else "未开启或已被系统回收"
        )
        sb.appendLine(
            "- 本地 JSON 整包备份/恢复：" +
                if (snapshot.backupSupported) "已内置（设置页 -> 备份与恢复，默认剔除 API Key）" else "不可用"
        )
        sb.append("💡 若用户找不到小组件或磁贴，请引导打开「权限中心」顶部的【系统快捷入口】卡片一键添加。")
        return sb.toString()
    }

    fun requestPinWidget(context: Context): String {
        val widgetManager = AppWidgetManager.getInstance(context)
        if (!widgetManager.isRequestPinAppWidgetSupported) {
            return "当前桌面不支持一键固定，请长按桌面空白处 -> 添加小组件 -> 搜索 CyberMate。"
        }
        val provider = ComponentName(context, CyberMateWidgetProvider::class.java)
        val requested = runCatching {
            widgetManager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
        return if (requested) {
            "已向桌面发起添加请求，请在系统弹窗中点击「添加」即可挂到桌面。"
        } else {
            "未能拉起系统固定弹窗，请长按桌面空白处 -> 小组件 -> 搜索 CyberMate 手动添加。"
        }
    }

    fun requestAddQuickSettingsTile(context: Context, onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult("当前系统低于 Android 13，请下拉控制中心 -> 点右上角编辑/铅笔 -> 把「阿米娅看屏」拖入顶部。")
            return
        }
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager == null) {
            onResult("无法访问系统状态栏服务，请下拉控制中心手动编辑并添加「阿米娅看屏」。")
            return
        }
        val tileComponent = ComponentName(context, ScreenOcrTileService::class.java)
        val icon = Icon.createWithResource(context, R.drawable.ic_stat_cybermate)
        val label = context.getString(R.string.tile_screen_ocr_label)
        runCatching {
            statusBarManager.requestAddTileService(
                tileComponent,
                label,
                icon,
                context.mainExecutor
            ) { resultCode ->
                val msg = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "已将「阿米娅看屏」快捷磁贴添加到控制中心！"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "「阿米娅看屏」已在你的控制中心里，下拉即可看到。"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                        "未完成添加，可下拉控制中心点编辑图标手动拖入「阿米娅看屏」。"
                    else ->
                        "系统已返回处理结果（状态码 $resultCode），请下拉控制中心确认。"
                }
                onResult(msg)
            }
        }.onFailure { e ->
            onResult("拉起磁贴添加弹窗失败：${e.message ?: "请下拉控制中心手动编辑添加「阿米娅看屏」"}")
        }
    }

    fun launchShareChooserTest(context: Context): String {
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "CyberMate 分享通道测试")
                putExtra(Intent.EXTRA_TEXT, "测试分享给阿米娅：请帮我记录或解析这条内容。")
            }
            val chooser = Intent.createChooser(sendIntent, "在分享面板中查找「发给阿米娅」")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            "已拉起系统分享面板，请在其中查找「发给阿米娅」或 CyberMate。"
        }.getOrElse { e ->
            "拉起系统分享面板失败：${e.message}"
        }
    }
}
