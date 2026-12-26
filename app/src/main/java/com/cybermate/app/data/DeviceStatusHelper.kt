package com.cybermate.app.data

import android.Manifest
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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cybermate.app.MainActivity
import com.cybermate.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DeviceSnapshot(
    val batteryPct: Int,
    val isCharging: Boolean,
    val isWifiConnected: Boolean,
    val mediaVolumePct: Int,
    val currentTimeText: String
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

        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm (EEE)", Locale.CHINA).format(Date())
        return DeviceSnapshot(pct, isCharging, isWifi, volPct, timeText)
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

    fun sendNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return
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

        runCatching {
            nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
        }
    }
}
