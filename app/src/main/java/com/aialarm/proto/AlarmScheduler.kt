package com.aialarm.proto

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import java.util.Calendar

object AlarmScheduler {

    private const val REQ_DAILY = 1
    private const val REQ_SNOOZE = 2
    const val EXTRA_SNOOZE = "snooze"
    const val CHANNEL = "wake_alarm_v1"
    const val NOTIF_ID = 42
    const val SNOOZE_MINUTES = 5

    /** Schedules the next daily alarm (today if the time hasn't passed, else tomorrow). */
    fun scheduleDaily(context: Context): Long {
        val prefs = Prefs(context)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, prefs.hour)
            set(Calendar.MINUTE, prefs.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 1000) add(Calendar.DAY_OF_YEAR, 1)
        }
        setAt(context, cal.timeInMillis, REQ_DAILY, snooze = false)
        return cal.timeInMillis
    }

    fun scheduleSnooze(context: Context) =
        setAt(context, System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L, REQ_SNOOZE, snooze = true)

    /** For testing: fire in [seconds] as a fresh (non-snooze) morning. */
    fun scheduleTest(context: Context, seconds: Int) =
        setAt(context, System.currentTimeMillis() + seconds * 1000L, REQ_SNOOZE, snooze = false)

    fun cancelAll(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(firePending(context, REQ_DAILY, false))
        am.cancel(firePending(context, REQ_SNOOZE, true))
        am.cancel(firePending(context, REQ_SNOOZE, false))
    }

    private fun setAt(context: Context, at: Long, req: Int, snooze: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // setAlarmClock is the most reliable alarm type: exempt from Doze and shown in the status bar.
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), firePending(context, req, snooze))
    }

    private fun firePending(context: Context, req: Int, snooze: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            context, req,
            Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_SNOOZE, snooze),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    // ----- Notification that launches the alarm screen over the lock screen -----

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "Wake-up alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rings and opens the talking alarm"
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
            enableVibration(true)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    fun showAlarmNotification(context: Context, snooze: Boolean) {
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 10,
            Intent(context, AlarmActivity::class.java)
                .putExtra(EXTRA_SNOOZE, snooze)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("Wake up!")
            .setContentText("Tap to talk to your alarm")
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        // Keep ringing until the alarm screen opens (matters when the phone is unlocked and only a banner shows).
        n.flags = n.flags or Notification.FLAG_INSISTENT
        context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
    }

    fun clearNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }
}
