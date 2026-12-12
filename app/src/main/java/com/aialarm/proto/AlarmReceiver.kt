package com.aialarm.proto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at alarm time. Starts a new "morning" (unless it's a snooze) and shows the full-screen alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        val snooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        if (!snooze) {
            prefs.snoozeCount = 0
            if (prefs.alarmEnabled) AlarmScheduler.scheduleDaily(context) // queue tomorrow right away
        }
        AlarmScheduler.showAlarmNotification(context, snooze)
    }
}
