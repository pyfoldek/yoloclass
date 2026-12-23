package org.pyfold.yoloclass

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Looks for new marks from the phone itself: no Google services and no server in between. */
class Watch : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        job = Data.scope.launch {
            val again = try { tell(this@Watch, Data.look()); false } catch (e: Trouble) { !e.login }
            withContext(Dispatchers.IO) { runCatching { remind(this@Watch) } }
            Widget.refresh()
            jobFinished(params, again)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }

    companion object {
        fun plan() {
            val c = App.it
            val s = c.getSystemService(JobScheduler::class.java)
            if (Prefs.watch == 0 || Data.me == null) return s.cancel(1)
            // planning the same thing again would start its clock anew at every opening of the app
            if (s.getPendingJob(1)?.intervalMillis == Prefs.watch * 60_000L) return
            s.schedule(
                JobInfo.Builder(1, ComponentName(c, Watch::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(Prefs.watch * 60_000L).setPersisted(true).build(),
            )
        }

        fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** Once in the afternoon before a work. */
        private fun remind(c: Context) {
            if (!Prefs.remind || !allowed(c) || minute() < 14 * 60 || Prefs.reminded == LocalDate.now().toString()) return
            val list = Data.tomorrow()
            if (list.isEmpty()) return
            Data.account()?.let { if (Data.me == null) Data.names(it) }
            val m = c.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel("works", "Завтра СОР или СОЧ", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).setAction("today"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            m.notify(2, Notification.Builder(c, "works").setSmallIcon(R.drawable.ic_event).setContentTitle("Завтра " + list.map { it.kind.short }.distinct().joinToString(" и "))
                .setContentText(list.joinToString(", ") { titleOf(it.subject) }).setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build())
            Prefs.reminded = LocalDate.now().toString()
        }

        private fun tell(c: Context, list: List<Mark>) {
            if (list.isEmpty() || !allowed(c)) return
            val m = c.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel("marks", "Новые оценки", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction("marks"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // without a separate permission the notification keeps quiet about what and where
            val lines = if (Prefs.tell) list.map { "${titleOf(it.subject)}: ${it.kind.short} ${num(it.value)} из ${num(it.max)}" } else listOf("Открой YoloClass, чтобы посмотреть")
            val style = Notification.InboxStyle()
            lines.take(6).forEach { style.addLine(it) }
            m.notify(1, Notification.Builder(c, "marks").setSmallIcon(R.drawable.ic_star).setContentTitle(plural(list.size, "новая оценка", "новые оценки", "новых оценок"))
                .setContentText(lines.first()).setStyle(style).setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build())
        }
    }
}
