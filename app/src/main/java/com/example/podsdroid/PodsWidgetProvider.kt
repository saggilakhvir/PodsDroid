package com.example.podsdroid

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class PodsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PodsWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val views = buildViews(context)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val cache = PodsPreferences(context).loadCachedBattery()
            val views = RemoteViews(context.packageName, R.layout.widget_pods)

            views.setTextViewText(R.id.widget_title, cache.displayName?.takeIf { it.isNotBlank() } ?: "PodsDroid")
            views.setTextViewText(R.id.widget_mode, cache.noiseModeLabel ?: "Tap to open")

            fun fmt(level: Int?, charging: Boolean): String =
                if (level == null) "—" else if (charging) "$level% ⚡" else "$level%"

            views.setTextViewText(R.id.widget_left_val, fmt(cache.left, cache.leftCharging))
            views.setTextViewText(R.id.widget_right_val, fmt(cache.right, cache.rightCharging))
            views.setTextViewText(R.id.widget_case_val, fmt(cache.case, cache.caseCharging))

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            return views
        }
    }
}
