package org.pyfold.yoloclass

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Lessons on the home screen, never marks: anybody can see the home screen. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val wait = goAsync()
        Data.scope.launch(Dispatchers.IO) { try { ids.forEach { draw(context, manager, it) } } finally { wait.finish() } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = onUpdate(context, manager, intArrayOf(id))

    companion object {
        private fun ids(c: Context, m: AppWidgetManager) = m.getAppWidgetIds(ComponentName(c, Widget::class.java))

        fun refresh() {
            val c = App.it
            Data.scope.launch(Dispatchers.IO) { val m = AppWidgetManager.getInstance(c) ?: return@launch; ids(c, m).forEach { draw(c, m, it) } }
        }

        private fun draw(c: Context, m: AppWidgetManager, id: Int) {
            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            v.removeAllViews(R.id.rows)
            val today = LocalDate.now()
            val now = LocalTime.now().let { it.hour * 60 + it.minute }
            val a = Data.account()
            val days = if (a == null) emptyList() else listOf(today.monday(), today.monday().plusWeeks(1)).flatMap { w -> if (a.demo) Parse.week(w, Demo.diary(w), null) else Data.remembered(a, w).orEmpty() }
            val day = nextDay(days, today, now)
            // when only the widget is alive the names given by the person are not loaded yet
            if (a != null && Data.me == null) Data.names(a)
            val names = Mine.looks.toMap()
            v.setTextViewText(R.id.title, when { a == null -> "Войди в YoloClass"; day == null -> "Уроков пока нет"; else -> dayName(day.date) })
            if (day != null) {
                val room = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
                val fit = ((room - 58) / 38).coerceIn(1, 9)
                val at = if (day.date == today) day.lessons.indexOfFirst { it.to > now } else -1
                val list = if (day.lessons.size > fit && at > 0) day.lessons.drop(minOf(at, day.lessons.size - fit)) else day.lessons
                for (l in list.take(fit)) {
                    val r = RemoteViews(c.packageName, R.layout.widget_row)
                    r.setTextViewText(R.id.time, if (l.from >= 0) clock(l.from) else "")
                    r.setTextViewText(R.id.name, names[l.subject]?.title?.ifBlank { null } ?: l.subject)
                    r.setTextViewText(R.id.place, l.room)
                    r.setViewVisibility(R.id.place, if (l.room.isBlank()) View.GONE else View.VISIBLE)
                    r.setInt(R.id.row, "setBackgroundResource", if (at >= 0 && day.lessons[at] == l) R.drawable.widget_now else 0)
                    v.addView(R.id.rows, r)
                }
                // the next bell moves the mark, but does not wake a sleeping phone
                val next = day.lessons.takeIf { day.date == today }?.flatMap { listOf(it.from, it.to) }?.filter { it > now }?.minOrNull()
                if (next != null) {
                    val again = PendingIntent.getBroadcast(c, 1, Intent(c, Widget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids(c, m)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val time = today.atStartOfDay().plusMinutes(next.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, time + 5_000, again)
                }
            }
            m.updateAppWidget(id, v)
        }
    }
}

/** Today while there is something left of it, then the next day with lessons. */
fun nextDay(days: List<Day>, today: LocalDate, now: Int): Day? =
    days.firstOrNull { it.lessons.isNotEmpty() && (it.date > today || it.date == today && it.lessons.maxOf { l -> l.to }.let { end -> end < 0 || end > now }) }
