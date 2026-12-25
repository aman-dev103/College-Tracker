package com.collegemanager.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.collegemanager.app.CollegeManagerApp
import com.collegemanager.app.settings.AppSettings
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Schedules ringer-mode alarms at each class start (mute) and end (unmute).
 * The unmute receiver re-checks whether a class is still in session so
 * back-to-back classes don't produce a mute/unmute flicker.
 */
object AutoMuteScheduler {

    const val EXTRA_ACTION = "mute_action"
    const val ACTION_MUTE = "mute"
    const val ACTION_UNMUTE = "unmute"

    /** Rebuilds all mute/unmute alarms from the current schedules. */
    suspend fun sync(context: Context) {
        try {
            syncInternal(context)
        } catch (e: Exception) { /* ignore */ }
    }

    private suspend fun syncInternal(context: Context) {
        val enabled = AppSettings.autoMute.value
        val app = context.applicationContext as CollegeManagerApp
        val schedules = app.repository.schedules.first()
        val am = context.getSystemService(AlarmManager::class.java)

        schedules.forEach { s ->
            // start -> MUTE, end -> UNMUTE
            listOf(s.startMinutes to ACTION_MUTE, s.endMinutes to ACTION_UNMUTE)
                .forEach { (minutes, action) ->
                    val pi = pendingIntent(context, s.id, action == ACTION_MUTE)
                    val trigger = nextOccurrenceMillis(s.dayOfWeek, minutes)
                    if (!enabled || trigger == null) {
                        am.cancel(pi)
                    } else {
                        setAlarm(am, trigger, pi)
                    }
                }
        }
    }

    private fun pendingIntent(context: Context, scheduleId: Long, isStart: Boolean): PendingIntent {
        val intent = Intent(context, MuteReceiver::class.java).apply {
            putExtra(EXTRA_ACTION, if (isStart) ACTION_MUTE else ACTION_UNMUTE)
        }
        return PendingIntent.getBroadcast(
            context,
            (scheduleId * 2 + if (isStart) 0 else 1).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAlarm(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            // Exact-alarm permission revoked or OEM restriction — degrade gracefully.
            am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    /** Next occurrence of a weekly time slot, in epoch millis. */
    internal fun nextOccurrenceMillis(dayOfWeek: Int, minutes: Int): Long? {
        val now = LocalDateTime.now()
        val dow = DayOfWeek.of(dayOfWeek)
        var date = now.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))
        var trigger = LocalDateTime.of(date, LocalTime.of(minutes / 60, minutes % 60))
        if (!trigger.isAfter(now)) {
            date = date.plusWeeks(1)
            trigger = LocalDateTime.of(date, LocalTime.of(minutes / 60, minutes % 60))
        }
        return trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
