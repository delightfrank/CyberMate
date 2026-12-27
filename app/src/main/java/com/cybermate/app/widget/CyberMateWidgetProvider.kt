package com.cybermate.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.cybermate.app.CyberMateApp
import com.cybermate.app.MainActivity
import com.cybermate.app.R
import com.cybermate.app.automation.AutomationScheduler

class CyberMateWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CyberMateWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateAppWidget(context, manager, id)
                }
            }
        }

        private fun updateAppWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val app = context.applicationContext as? CyberMateApp
            val pet = app?.petRepository?.petState?.value
            val snap = app?.deviceHelper?.getSnapshot()
            val pickups = app?.notificationRepository?.recentPickupCodes(hours = 48).orEmpty()
            val nextRule = app?.automationRepository?.rules?.value
                ?.firstOrNull { it.enabled && !it.archived }

            val views = RemoteViews(context.packageName, R.layout.widget_cyber_mate)
            val title = if (pet != null) "${pet.mood.emoji} ${pet.name} · Lv.${pet.level}" else "CyberMate · Lv.1"
            val status = if (snap != null) "电量 ${snap.batteryPct}% ${if (snap.isCharging) "⚡充电中" else ""}" else ""
            val bubble = pet?.statusBubble ?: "点击唤醒你的赛博搭子"
            val summaryParts = buildList {
                if (pickups.isNotEmpty()) {
                    val latestCode = pickups.first().extractedCode?.takeIf { it.isNotBlank() }
                        ?: pickups.first().title.take(12)
                    add("📦 取件:${pickups.size}条($latestCode)")
                }
                if (nextRule != null) {
                    val nextLabel = AutomationScheduler.formatNextTriggerLabel(nextRule.triggerType, nextRule.triggerValue)
                    if (nextLabel.isNotBlank()) add("⏰ ${nextRule.name}:$nextLabel")
                }
            }
            val summaryText = summaryParts.joinToString(" | ").ifBlank { "暂无待取快递或定时提醒" }

            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_status, status)
            views.setTextViewText(R.id.widget_bubble, bubble)
            views.setTextViewText(R.id.widget_summary, summaryText)

            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
