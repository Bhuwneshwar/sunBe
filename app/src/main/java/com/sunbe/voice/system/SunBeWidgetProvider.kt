package com.sunbe.voice.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.sunbe.voice.R
import com.sunbe.voice.SunBeApp
import com.sunbe.voice.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SunBeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_TOGGLE) {
            val app = context.applicationContext as SunBeApp
            val pending = goAsync()
            app.container.appScope.launch(Dispatchers.Main) {
                try {
                    val settings = app.container.repository.getSettings()
                    val next = !settings.listeningEnabled
                    app.container.repository.updateSettings { it.copy(listeningEnabled = next) }
                    if (next) {
                        ServiceWatchdogWorker.schedule(context)
                        try {
                            VoiceMonitorService.start(context)
                        } catch (_: Exception) {
                        }
                    } else {
                        ServiceWatchdogWorker.cancel(context)
                        VoiceMonitorService.stop(context)
                    }
                    updateAll(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_TOGGLE = "com.sunbe.voice.ACTION_WIDGET_TOGGLE"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SunBeWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val app = context.applicationContext as SunBeApp
            val active = app.container.isServiceRunning.value
            val views = RemoteViews(context.packageName, R.layout.widget_sunbe_control)

            views.setTextViewText(
                R.id.widget_status,
                context.getString(if (active) R.string.widget_status_listening else R.string.widget_status_paused)
            )

            val openAppIntent = PendingIntent.getActivity(
                context,
                30,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)

            val toggleIntent = PendingIntent.getBroadcast(
                context,
                31,
                Intent(context, SunBeWidgetProvider::class.java).apply { action = ACTION_WIDGET_TOGGLE },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, toggleIntent)

            manager.updateAppWidget(widgetId, views)
        }
    }
}
