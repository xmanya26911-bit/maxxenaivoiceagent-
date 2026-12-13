package com.example.services

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Monochrome Home Screen AppWidget with one-tap Voice Ask and Morning Briefing launchers.
 */
class MaxxenWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_maxxen_voice)

            val askIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_ASSIST
                putExtra(MainActivity.EXTRA_START_LISTENING, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val askPending = PendingIntent.getActivity(
                context,
                501,
                askIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val briefingIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_RUN_BRIEFING, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val briefingPending = PendingIntent.getActivity(
                context,
                502,
                briefingIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            views.setOnClickPendingIntent(R.id.widget_ask_btn, askPending)
            views.setOnClickPendingIntent(R.id.widget_root, askPending)
            views.setOnClickPendingIntent(R.id.widget_briefing_btn, briefingPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
