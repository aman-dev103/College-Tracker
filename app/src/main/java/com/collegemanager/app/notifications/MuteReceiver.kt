package com.collegemanager.app.notifications

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import com.collegemanager.app.CollegeManagerApp
import com.collegemanager.app.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

class MuteReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getStringExtra(AutoMuteScheduler.EXTRA_ACTION) ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(context, action)
            } catch (e: Exception) {
                // Never let a receiver crash the process.
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, action: String) {
        if (!AppSettings.autoMute.value) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted()) return

        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        when (action) {
            AutoMuteScheduler.ACTION_MUTE -> {
                try {
                    val current = audio.ringerMode
                    if (current != AudioManager.RINGER_MODE_SILENT) {
                        prefs.edit().putInt(KEY_PRE_MODE, current).apply()
                        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
                    }
                } catch (e: Exception) {
                    // Notification-policy access revoked between check and set.
                }
            }
            AutoMuteScheduler.ACTION_UNMUTE -> {
                // Back-to-back classes: stay muted while another class is in session.
                if (isClassInSession(context)) return
                val restore = prefs.getInt(KEY_PRE_MODE, AudioManager.RINGER_MODE_NORMAL)
                try {
                    audio.ringerMode = restore
                } catch (e: Exception) {
                }
            }
        }

        // Re-arm the next weekly occurrences so alarms keep firing.
        AutoMuteScheduler.sync(context)
        DailyReminderScheduler.scheduleAll(context)
    }

    /** True if "now" falls inside any of today's scheduled class windows. */
    private suspend fun isClassInSession(context: Context): Boolean {
        val nowMin = LocalTime.now().let { it.hour * 60 + it.minute }
        val today = LocalDate.now().dayOfWeek.value
        val schedules = (context.applicationContext as CollegeManagerApp)
            .repository.schedules.first()
        return schedules.any {
            it.dayOfWeek == today && nowMin >= it.startMinutes && nowMin < it.endMinutes
        }
    }

    companion object {
        private const val PREFS = "auto_mute_state"
        private const val KEY_PRE_MODE = "pre_mute_ringer_mode"
    }
}
