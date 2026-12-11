package com.aliazizdbab.cycleopstimer.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class PhaseTransitionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TimerForegroundService.ACTION_ALARM_WAKEUP) {
            val serviceIntent = Intent(context, TimerForegroundService::class.java).apply {
                action = TimerForegroundService.ACTION_ALARM_WAKEUP
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }
}
