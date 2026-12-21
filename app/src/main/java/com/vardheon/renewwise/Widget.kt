package com.vardheon.renewwise

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import java.time.LocalDate

/** Home-screen widget showing the document that needs attention first. Reads only the on-phone data. */
class NextRenewalWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        /** Redraws every placed widget. Call after the data changes and after the daily check. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextRenewalWidget::class.java))
            if (ids.isEmpty()) return
            val views = build(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        /** The text for the widget: label, title and status line. Pure so it can be tested. */
        fun content(vehicles: List<Vehicle>, today: LocalDate): Triple<String, String, String> {
            val first = timeline(vehicles).firstOrNull()
                ?: return Triple(tr("RenewWise"), tr("No vehicles yet"), tr("Open the app to add one"))
            val doc = first.doc
            val label = if (doc.daysLeft(today) < 0) tr("Needs attention") else tr("Next renewal")
            val title = "${tr(doc.type.short)} · ${first.vehicle.name}"
            return Triple(label, title, doc.statusSentence(today).replaceFirstChar { it.uppercase() })
        }

        private fun build(context: Context): RemoteViews {
            val today = LocalDate.now()
            val vehicles = Store(context).loadVehicles()
            val (label, title, status) = content(vehicles, today)
            val views = RemoteViews(context.packageName, R.layout.widget_next)
            views.setTextViewText(R.id.widget_label, label)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_status, status)
            val first = timeline(vehicles).firstOrNull()
            val color = when (first?.doc?.status(today)) {
                Status.EXPIRED -> Color.parseColor("#FF8A80")
                Status.DUE_SOON -> Color.parseColor("#FFCC80")
                else -> Color.WHITE
            }
            views.setTextColor(R.id.widget_status, color)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            return views
        }
    }
}
