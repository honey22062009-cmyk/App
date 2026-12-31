package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.FocusSessionPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

class ProductivityWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        widgetScope.launch {
            val snapshot = runCatching {
                FocusSessionPreferences(appContext).snapshotFlow.first()
            }.getOrNull()

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(appContext.packageName, R.layout.widget_productivity)
                val todayMinutes = snapshot?.dailyFocusHistory?.get(LocalDate.now().toEpochDay()) ?: 0
                val hours = todayMinutes / 60
                val minutes = todayMinutes % 60

                views.setTextViewText(R.id.widget_focus_total, "${hours}h ${minutes}m focused today")
                views.setTextViewText(
                    R.id.widget_sessions_total,
                    "${snapshot?.completedSessions ?: 0} completed sessions"
                )

                val focusIntent = Intent(appContext, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_OPEN_FOCUS
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val pendingIntent = PendingIntent.getActivity(
                    appContext,
                    widgetId,
                    focusIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_focus_button, pendingIntent)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
