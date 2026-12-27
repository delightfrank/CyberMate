package com.cybermate.app.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cybermate.app.MainActivity
import com.cybermate.app.R
import com.cybermate.app.security.QuietHoursGuard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NotificationDispatchResult(
    val delivered: Boolean,
    val suppressed: Boolean = false,
    val reason: String = "delivered",
    val message: String
) {
    fun toToolReceipt(): String =
        "[delivered=$delivered, suppressed=$suppressed, reason=$reason] $message"
}

data class DeviceSnapshot(
    val batteryPct: Int,
    val isCharging: Boolean,
    val isWifiConnected: Boolean,
    val mediaVolumePct: Int,
    val currentTimeText: String,
    val dndModeLabel: String = "正常",
    val nextAlarmLabel: String = "无",
    val screenBrightnessPct: Int = 50,
    val ringerModeLabel: String = "响铃"
)

class DeviceStatusHelper(private val context: Context) {

    fun getSnapshot(): DeviceSnapshot {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 80
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(network)
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val volPct = (curVol * 100) / maxVol
        val ringerLabel = when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "静音"
            AudioManager.RINGER_MODE_VIBRATE -> "振动"
            else -> "响铃"
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndLabel = when (nm?.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_NONE -> "完全静音勿扰"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "仅重要通知(勿扰中)"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "仅闹钟(勿扰中)"
            else -> "关闭"
        }

        val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nextAlarm = runCatching { alarmMgr?.nextAlarmClock?.triggerTime }.getOrNull()
        val nextAlarmText = if (nextAlarm != null && nextAlarm > 0L) {
            SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(nextAlarm))
        } else {
            "无系统闹钟"
        }

        val rawBrightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        val brightnessPct = ((rawBrightness.coerceIn(0, 255) * 100) / 255)

        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm (EEE)", Locale.CHINA).format(Date())
        return DeviceSnapshot(
            batteryPct = pct,
            isCharging = isCharging,
            isWifiConnected = isWifi,
            mediaVolumePct = volPct,
            currentTimeText = timeText,
            dndModeLabel = dndLabel,
            nextAlarmLabel = nextAlarmText,
            screenBrightnessPct = brightnessPct,
            ringerModeLabel = ringerLabel
        )
    }

    fun setMediaVolume(percent: Int): String {
        val clamped = percent.coerceIn(0, 100)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * maxVol) / 100
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        return "已将媒体音量调整为 $clamped% ($target/$maxVol)"
    }

    fun openAppByName(appName: String): String {
        val pm = context.packageManager
        val queries = AppAliasMatcher.expandQueries(appName)
        if (queries.isEmpty()) return "请提供要打开的应用名称"

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)

        val matched = apps.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString().lowercase(Locale.getDefault())
            queries.any { label == it }
        } ?: apps.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString().lowercase(Locale.getDefault())
            val pkg = resolveInfo.activityInfo.packageName.lowercase(Locale.getDefault())
            queries.any { q -> label.contains(q) || pkg.contains(q) }
        } ?: return "未在手机上找到名称包含「$appName」的应用，可先调用 list_installed_apps 核对真实名称。"

        val label = matched.loadLabel(pm).toString()
        val launchIntent = pm.getLaunchIntentForPackage(matched.activityInfo.packageName)
            ?: return "找到应用「$label」，但无法直接启动"
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            "已为你打开「$label」(${matched.activityInfo.packageName})"
        }.getOrElse { err ->
            "无法打开「$label」(${err.message})，请到「权限中心」允许悬浮窗或后台弹出界面权限。"
        }
    }

    fun listInstalledApps(keyword: String = "", limit: Int = 35): String {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val queries = AppAliasMatcher.expandQueries(keyword)
        val filtered = apps.map {
            it.loadLabel(pm).toString() to it.activityInfo.packageName
        }.distinctBy { it.second }.filter { (label, pkg) ->
            if (queries.isEmpty()) true else {
                val l = label.lowercase(Locale.getDefault())
                val p = pkg.lowercase(Locale.getDefault())
                queries.any { q -> l.contains(q) || p.contains(q) }
            }
        }.sortedBy { it.first }.take(limit.coerceIn(1, 60))

        return if (filtered.isEmpty()) {
            "未找到匹配的已安装应用（关键词：$keyword）。若列表一直为空，请前往「权限中心 → 系统应用详情」允许读取应用列表。"
        } else {
            "已安装应用 (${filtered.size}):\n" + filtered.joinToString("\n") { "- ${it.first} (${it.second})" }
        }
    }

    fun getClipboardText(): String {
        var result = ""
        val latch = java.util.concurrent.CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip
                result = if (clip != null && clip.itemCount > 0) {
                    clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                } else {
                    ""
                }
            }
            latch.countDown()
        }
        runCatching { latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS) }
        return if (result.isBlank()) "剪贴板为空（Android 10+ 仅在前台或授权后可读剪贴板）" else "剪贴板内容：$result"
    }

    fun setClipboardText(text: String): String {
        val latch = java.util.concurrent.CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("CyberMate", text))
            }
            latch.countDown()
        }
        runCatching { latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS) }
        return "已复制到剪贴板：${text.take(60)}"
    }

    fun openUrl(url: String): String {
        val clean = url.trim()
        if (clean.isEmpty()) return "请提供有效网址或深链"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "已打开链接：$clean"
        }.getOrElse { err ->
            "无法打开链接「$clean」(${err.message})"
        }
    }

    fun setSystemAlarm(
        hour: Int,
        minute: Int,
        label: String,
        skipUi: Boolean = false
    ): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val timeText = String.format(Locale.CHINA, "%02d:%02d", h, m)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h)
            putExtra(AlarmClock.EXTRA_MINUTES, m)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "CyberMate 叫醒" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "[ok=true, target=system_alarm, time=$timeText] 已发起设置系统原生闹钟 $timeText「${label.ifBlank { "CyberMate 叫醒" }}」（由系统时钟可靠响铃兜底）"
        }.getOrElse { err ->
            "[ok=false, target=system_alarm, time=$timeText] 无法拉起系统闹钟（${err.message}），请确认系统时钟支持或授予设置闹钟权限"
        }
    }

    fun addCalendarEvent(
        title: String,
        startMillis: Long,
        endMillis: Long,
        description: String = ""
    ): String {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "CyberMate 日程提醒" })
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis.coerceAtLeast(startMillis + 15 * 60_000L))
            if (description.isNotBlank()) {
                putExtra(CalendarContract.Events.DESCRIPTION, description)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        return runCatching {
            context.startActivity(intent)
            "[ok=true, target=system_calendar, start=${sdf.format(Date(startMillis))}] 已拉起系统日历写入日程「${title}」（${sdf.format(Date(startMillis))}）"
        }.getOrElse { err ->
            "[ok=false, target=system_calendar] 无法打开系统日历写入日程（${err.message}）"
        }
    }

    fun sendNotification(
        title: String,
        body: String,
        quietEnabled: Boolean = false,
        quietStart: Int = 23,
        quietEnd: Int = 7,
        bypassQuietHours: Boolean = false,
        bypassWhenScreenOn: Boolean = false
    ): NotificationDispatchResult {
        var nightOwlBypassed = false
        var nightOwlNote = ""
        if (quietEnabled && !bypassQuietHours &&
            QuietHoursGuard.isInQuietHours(startHour = quietStart, endHour = quietEnd)
        ) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val isScreenOn = pm?.isInteractive == true
            if (bypassWhenScreenOn && isScreenOn) {
                nightOwlBypassed = true
                nightOwlNote = "（熬夜亮屏活跃例外放行）"
            } else {
                val range = QuietHoursGuard.formatQuietRange(quietStart, quietEnd)
                return NotificationDispatchResult(
                    delivered = false,
                    suppressed = true,
                    reason = "quiet_hours_asleep",
                    message = "处于安静免打扰时段 ($range) 且屏幕已休眠，已静默记录未弹出通知：$title"
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return NotificationDispatchResult(
                delivered = false,
                suppressed = true,
                reason = "missing_post_notifications_permission",
                message = "发送通知失败：缺少系统 POST_NOTIFICATIONS 通知权限，请前往「权限中心」开启。"
            )
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return NotificationDispatchResult(
                delivered = false,
                suppressed = true,
                reason = "system_notifications_disabled",
                message = "发送通知失败：系统层面已关闭 CyberMate 通知总开关，请前往「权限中心」开启。"
            )
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "cybermate_agent_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "CyberMate 搭子提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_cybermate)
            .setContentTitle(title.ifBlank { "CyberMate 提醒" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        return runCatching {
            nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
            val reasonTag = if (nightOwlBypassed) "quiet_hours_screen_on_bypass" else "delivered"
            NotificationDispatchResult(
                delivered = true,
                suppressed = false,
                reason = reasonTag,
                message = "已发送系统通知：$title - ${body}$nightOwlNote"
            )
        }.getOrElse { err ->
            NotificationDispatchResult(
                delivered = false,
                suppressed = false,
                reason = "dispatch_error",
                message = "发送系统通知失败：${err.message}"
            )
        }
    }
}
