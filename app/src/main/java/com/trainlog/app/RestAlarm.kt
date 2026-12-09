package com.trainlog.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.trainlog.app.ui.RestTimer

/**
 * Rest timer outside the app: a silent countdown notification (visible on the lock screen),
 * then an alarm at the end time that replaces it with a vibrating "Rest over" alert.
 * Works with the phone locked or the app closed.
 */
object RestAlarm {
    private const val CH_RUNNING = "rest_running"
    private const val CH_DONE = "rest_done"
    private const val NOTIF_ID = 4201
    const val ACTION_DONE = "com.trainlog.app.REST_DONE"
    const val ACTION_SKIP = "com.trainlog.app.REST_SKIP"
    private val VIBRATION = longArrayOf(0, 500, 250, 500, 250, 500)

    fun canNotify(ctx: Context) = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_RUNNING, "Rest timer countdown", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DONE, "Rest timer finished", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = VIBRATION
            },
        )
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun broadcast(ctx: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code,
        Intent(ctx, RestAlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** (Re)schedule for [endAt]. Call again after +/-15s. */
    fun schedule(ctx: Context, endAt: Long, label: String) {
        ensureChannels(ctx)
        if (canNotify(ctx)) {
            val n = NotificationCompat.Builder(ctx, CH_RUNNING)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Resting")
                .setContentText(label)
                .setWhen(endAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(ctx))
                .addAction(0, "Skip", broadcast(ctx, ACTION_SKIP, 2))
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) }
        }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = broadcast(ctx, ACTION_DONE, 1)
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi)
        }
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(broadcast(ctx, ACTION_DONE, 1))
        NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
    }

    fun showDone(ctx: Context) {
        ensureChannels(ctx)
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Rest over 💪")
            .setContentText("Time for your next set")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(ctx))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) }
    }
}

class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            RestAlarm.ACTION_DONE -> {
                RestTimer.clearLocal()
                RestAlarm.showDone(ctx)
            }
            RestAlarm.ACTION_SKIP -> RestTimer.stop(ctx)
        }
    }
}
