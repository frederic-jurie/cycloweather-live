package com.cycloweather.tracker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences(TrackerService.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(TrackerService.KEY_RUNNING, false)) return

        val svcIntent = Intent(context, TrackerService::class.java).apply {
            action = TrackerService.ACTION_TICK
        }
        context.startForegroundService(svcIntent)
    }
}
