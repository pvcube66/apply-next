package app.applynext

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.applynext.ui.leftText
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        check().also { Repo.tidy() }
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    private suspend fun check(): Result {
        val c = applicationContext
        // Nothing needs attention at night; the first morning check picks it all up.
        if (LocalTime.now().hour !in 6..22) return Result.success()
        val store = Store(c)
        if (!store.described) return Result.success() // nothing to match against yet
        val stamp = Repo.siteStamp()
        // The second source has no quick "anything new?" check, so it is also read every six hours.
        val due = stamp != store.siteStamp || System.currentTimeMillis() - store.lastRefresh > 6 * 60 * 60 * 1000L
        val jobs = if (due) {
            Repo.download(c)
            Repo.cleanUp(c)
            Repo.judge(c)
        } else Repo.cached(c).ifEmpty { Repo.judge(c) } // nothing new: no need to start Python
        val marks = store.marks()
        val live = jobs.filter { !it.closed && marks[it.id] != Mark.SKIP }

        val before = store.seen
        val fresh = live.filter { it.status != "no" && it.id !in before }.sortedBy { it.status != "yes" }
        if (before.isNotEmpty()) {
            // One alert per job, so each one opens its own job. A big batch is summed up instead.
            if (fresh.size <= 4) fresh.forEach {
                Alerts.show(c, it.id.hashCode(), Alerts.NEW, if (it.status == "yes") "New job for you" else "New job, check once",
                    it.name + " · " + it.leftText() + if (it.contract) " · Contract" else "", it.id)
            } else Alerts.show(c, 1, Alerts.NEW, "${fresh.size} new jobs for you", fresh.joinToString("\n") { it.name })
        }
        store.seen = before + live.map { it.id }
        store.siteStamp = stamp
        store.lastCheck = System.currentTimeMillis()

        val soon = live.filter {
            (it.daysLeft() ?: 99L) <= 3 && marks[it.id] != Mark.APPLIED && (it.status == "yes" || it.id in marks)
        }
        val today = LocalDate.now().toString()
        if (soon.isNotEmpty() && store.remindedOn != today && LocalTime.now().hour >= 8) {
            Alerts.show(c, 2, Alerts.DATES, "${soon.size} job(s) closing within 3 days",
                soon.joinToString("\n") { it.name + " · " + it.leftText() })
            store.remindedOn = today
        }
        return Result.success()
    }

    companion object {
        fun schedule(c: Context) {
            val work = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.UPDATE, work)
        }
    }
}

object Alerts {
    const val NEW = "new-jobs"
    const val DATES = "last-dates"
    const val JOB = "job"

    fun show(c: Context, id: Int, channel: String, title: String, body: String, job: String? = null) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(NEW, "New jobs", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(DATES, "Last dates", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (job != null) intent.putExtra(JOB, job)
        // The id keeps each job's alert pointing at its own job.
        val open = PendingIntent.getActivity(c, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(id, NotificationCompat.Builder(c, channel).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title).setContentText(body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build())
    }
}
