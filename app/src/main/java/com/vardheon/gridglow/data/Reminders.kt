package com.vardheon.gridglow.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.vardheon.gridglow.MainActivity
import com.vardheon.gridglow.R
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** One gentle evening reminder, only if the player hasn't opened the game today. */
object Reminders {
    private const val CHANNEL = "reminders"
    private const val WORK = "daily_reminder"

    fun schedule(context: Context, enabled: Boolean) {
        // WorkManager is absent in plain unit-test environments; skipping the reminder there is harmless.
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (!enabled) { wm.cancelUniqueWork(WORK); return }
        val now = LocalDateTime.now()
        var next = now.withHour(19).withMinute(0).withSecond(0)
        if (next.isBefore(now)) next = next.plusDays(1)
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun show(context: Context, title: String, body: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33) return
        ensureChannel(context)
        val pi = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(1, n) }
    }
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        if (!prefs.reminders || prefs.lastLoginDay == Economy.today()) return Result.success()
        val streak = prefs.loginStreak
        val body = if (streak >= 2) applicationContext.getString(R.string.notif_streak, streak)
        else applicationContext.getString(R.string.notif_daily)
        Reminders.show(applicationContext, applicationContext.getString(R.string.app_name), body)
        return Result.success()
    }
}
