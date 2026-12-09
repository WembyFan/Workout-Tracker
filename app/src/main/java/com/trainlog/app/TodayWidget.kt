package com.trainlog.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.trainlog.app.data.AppData
import com.trainlog.app.data.RugbyKind
import com.trainlog.app.data.Store
import com.trainlog.app.data.plannedTemplate
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Home-screen widget: what's planned today. Tap to start (or resume) it in the app. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Store.init(context.applicationContext)
        val views = build(context, Store.data.value)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        const val ACTION_START_TODAY = "com.trainlog.app.START_TODAY"

        /** Redraw every placed widget. Called whenever the app saves. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val views = build(context, Store.data.value)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun build(context: Context, d: AppData): RemoteViews {
            val today = LocalDate.now()
            val day = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK).uppercase()
            val done = d.sessions.filter { it.date == today }
            val plan = plannedTemplate(d, today)
            val rugby = d.rugby.firstOrNull { it.date == today }
            val rugbyText = rugby?.let { if (it.kind == RugbyKind.MATCH) "🏉 Match" + (if (it.opponent.isNotBlank()) " vs ${it.opponent}" else "") else "🏉 Rugby training" }

            val label: String
            val title: String
            val sub: String
            val button: String
            when {
                d.active != null -> {
                    label = "WORKOUT IN PROGRESS"
                    title = d.active.title
                    sub = "Tap to resume"
                    button = "▶"
                }
                done.isNotEmpty() -> {
                    label = "TODAY · $day"
                    title = "✓ " + done.joinToString(" + ") { it.title }
                    sub = rugbyText ?: "Done · ${done.sumOf { it.totalSets }} sets"
                    button = "✓"
                }
                plan != null -> {
                    label = "TODAY · $day"
                    title = plan.name
                    sub = rugbyText?.let { "$it · tap to start" } ?: "${plan.exercises.size} exercises · tap to start"
                    button = "▶"
                }
                rugbyText != null -> {
                    label = "TODAY · $day"
                    title = rugbyText
                    sub = "No gym planned"
                    button = "+"
                }
                else -> {
                    label = "TODAY · $day"
                    title = "Rest day"
                    sub = "Nothing planned · tap to open"
                    button = "+"
                }
            }

            val intent = Intent(context, MainActivity::class.java)
                .setAction(ACTION_START_TODAY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = PendingIntent.getActivity(
                context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return RemoteViews(context.packageName, R.layout.widget_today).apply {
                setTextViewText(R.id.widget_label, label)
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_sub, sub)
                setTextViewText(R.id.widget_action, button)
                setOnClickPendingIntent(R.id.widget_root, pending)
            }
        }
    }
}
