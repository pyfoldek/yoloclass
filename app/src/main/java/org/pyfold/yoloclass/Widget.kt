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
import java.time.ZoneId

/** Lessons of a day on the home screen, never marks: anybody can see the home screen. */
class Widget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        // the chosen day is kept for a while, then the widget returns to the current one by itself
        if (intent.action == TURN && id != 0) turned[id] = intent.getStringExtra("day").orEmpty() to System.currentTimeMillis()
        if (intent.action == TURN || intent.action == BELL) Draw.later(this)
    }
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Draw.later(this)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = Draw.later(this)
    override fun onDeleted(context: Context, ids: IntArray) { ids.forEach { turned.remove(it) } }

    companion object {
        const val TURN = "org.pyfold.yoloclass.TURN"
        const val BELL = "org.pyfold.yoloclass.BELL"
        val turned = java.util.concurrent.ConcurrentHashMap<Int, Pair<String, Long>>()
        fun refresh() { Data.scope.launch(Dispatchers.IO) { Draw.all() } }
    }
}

/** One line: the lesson that is on or the one that comes. */
class NextWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Draw.later(this)
}

private object Draw {
    fun later(w: AppWidgetProvider) {
        val wait = w.goAsync()
        Data.scope.launch(Dispatchers.IO) { try { all() } finally { wait?.finish() } }
    }

    private fun ids(c: Context, m: AppWidgetManager, w: Class<*>) = m.getAppWidgetIds(ComponentName(c, w))

    @Synchronized
    fun all() {
        val c = App.it
        val m = AppWidgetManager.getInstance(c) ?: return
        val big = ids(c, m, Widget::class.java)
        val small = ids(c, m, NextWidget::class.java)
        if (big.isEmpty() && small.isEmpty()) return
        val today = LocalDate.now()
        val now = minute()
        val a = Data.account()
        // when only the widget is alive, the names and the own timetable are not loaded yet
        if (a != null && Data.me == null) Data.names(a)
        val days = if (a == null) emptyList() else listOf(today.monday(), today.monday().plusWeeks(1)).flatMap { Data.remembered(a, it).orEmpty() }.filter { it.lessons.isNotEmpty() }
        val day = nextDay(days, today, now)
        for (id in big) m.updateAppWidget(id, schedule(c, m, id, a != null, days, day, today, now))
        for (id in small) m.updateAppWidget(id, next(c, a != null, day, today, now))
        bell(c, days.firstOrNull { it.date == today }, today, now)
    }

    private fun open(c: Context) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    private fun name(l: Lesson) = Mine.looks[l.subject]?.title?.ifBlank { null } ?: l.subject
    private fun icon(v: RemoteViews, l: Lesson) {
        v.setImageViewResource(R.id.icon, signOf(l.subject)?.icon ?: R.drawable.ic_menu_book)
        v.setInt(R.id.icon, "setColorFilter", paints[paintOf(l.subject)].first.toInt())
    }

    private fun schedule(c: Context, m: AppWidgetManager, id: Int, known: Boolean, days: List<Day>, usual: Day?, today: LocalDate, now: Int): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget)
        v.setOnClickPendingIntent(R.id.root, open(c))
        v.removeAllViews(R.id.rows)
        val turned = Widget.turned[id]?.takeIf { System.currentTimeMillis() - it.second < 600_000 }?.first
        val day = days.firstOrNull { it.date.toString() == turned } ?: usual
        v.setTextViewText(R.id.title, if (!known) "Войди в YoloClass" else if (day == null) "Уроков пока нет" else dayName(day.date))
        val at = days.indexOf(day)
        for ((view, to) in listOf(R.id.prev to days.getOrNull(at - 1), R.id.next to if (at < 0) null else days.getOrNull(at + 1))) {
            v.setViewVisibility(view, if (day == null) View.GONE else if (to == null) View.INVISIBLE else View.VISIBLE)
            if (to != null) v.setOnClickPendingIntent(view, PendingIntent.getBroadcast(c, id * 2 + if (view == R.id.next) 1 else 0,
                Intent(c, Widget::class.java).setAction(Widget.TURN).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("day", to.date.toString()), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        if (day == null) return v
        val room = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
        val fit = ((room - 60) / 38).coerceIn(1, 10)
        val on = if (day.date == today) day.lessons.indexOfFirst { it.to > now } else -1
        val list = if (day.lessons.size > fit && on > 0) day.lessons.drop(minOf(on, day.lessons.size - fit)) else day.lessons
        for (l in list.take(fit)) {
            val r = RemoteViews(c.packageName, R.layout.widget_row)
            icon(r, l)
            r.setTextViewText(R.id.time, if (l.from >= 0) clock(l.from) else "")
            r.setTextViewText(R.id.name, name(l))
            r.setTextViewText(R.id.place, l.room)
            r.setViewVisibility(R.id.place, if (l.room.isBlank()) View.GONE else View.VISIBLE)
            r.setInt(R.id.row, "setBackgroundResource", if (on >= 0 && day.lessons[on] == l) R.drawable.widget_now else 0)
            v.addView(R.id.rows, r)
        }
        return v
    }

    private fun next(c: Context, known: Boolean, day: Day?, today: LocalDate, now: Int): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_next)
        v.setOnClickPendingIntent(R.id.root, open(c))
        val l = day?.lessons?.firstOrNull { day.date > today || it.to > now }
        v.setViewVisibility(R.id.icon, if (l == null) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.name, l?.let(::name) ?: if (known) "Уроков пока нет" else "Войди в YoloClass")
        if (l == null || day == null) { v.setViewVisibility(R.id.time, View.GONE); return v }
        v.setViewVisibility(R.id.time, View.VISIBLE)
        icon(v, l)
        val time = when {
            l.from < 0 -> dayName(day.date)
            day.date == today && now >= l.from -> "Идёт до ${clock(l.to)}"
            day.date == today -> "В ${clock(l.from)}"
            else -> "${dayName(day.date).substringBefore(',')} в ${clock(l.from)}"
        }
        v.setTextViewText(R.id.time, listOf(time, l.room.ifBlank { null }?.let { "каб. $it" }).filterNotNull().joinToString(" · "))
        return v
    }

    /** The next bell moves the mark, but does not wake a sleeping phone. */
    private fun bell(c: Context, day: Day?, today: LocalDate, now: Int) {
        val next = day?.lessons?.flatMap { listOf(it.from, it.to) }?.filter { it > now }?.minOrNull() ?: return
        val again = PendingIntent.getBroadcast(c, -1, Intent(c, Widget::class.java).setAction(Widget.BELL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val time = today.atStartOfDay().plusMinutes(next.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, time + 5_000, again)
    }
}

/** Today while there is something left of it, then the next day with lessons. */
fun nextDay(days: List<Day>, today: LocalDate, now: Int): Day? =
    days.firstOrNull { it.lessons.isNotEmpty() && (it.date > today || it.date == today && it.lessons.maxOf { l -> l.to }.let { end -> end < 0 || end > now }) }
