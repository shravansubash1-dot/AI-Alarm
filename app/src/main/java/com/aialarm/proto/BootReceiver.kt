package com.aialarm.proto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Alarms are wiped when the phone restarts or the app updates, so put them back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs(context).alarmEnabled) AlarmScheduler.scheduleDaily(context)
    }
}
