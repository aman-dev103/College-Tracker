package com.collegemanager.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                DailyReminderScheduler.scheduleAll(context)
                AutoMuteScheduler.sync(context)
            } catch (e: Exception) {
                // Never let a receiver crash the process.
            } finally {
                pending.finish()
            }
        }
    }
}
