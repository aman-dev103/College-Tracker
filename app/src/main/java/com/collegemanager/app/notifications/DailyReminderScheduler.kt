package com.collegemanager.app.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.collegemanager.app.settings.AppSettings
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Schedules two daily notifications instead of per-class reminders:
 *  - MORNING_SUMMARY: 30 minutes before the day's first class, listing all classes.
 *  - EVENING_PROMPT:  at 6:30 PM (or just after the last class ends), prompting
 *                     the user to record attendance; tapping opens the Attendance tab.
 *
 * Each alarm is armed for the next day that actually has classes; the receiver
 * re-arms after firing and every data change / boot resyncs via [scheduleAll].
 */
object DailyReminderScheduler {

    const val CHANNEL_ID = "class_reminders"
    const val ACTION_MORNING = "com.collegemanager.app.MORNING_SUMMARY"
    const val ACTION_EVENING = "com.collegemanager.app.EVENING_ATTENDANCE"
    const val EXTRA_SUMMARY = "summary"
    const val EXTRA_LINES = "lines"
    const val EXTRA_OPEN_ATTENDANCE = "open_attendance"

    private const val REQUEST_MORNING = 4101
    private const val REQUEST_EVENING = 4102
    private const val MORNING_LEAD_MINUTES = 30L
    private val EVENING_FALLBACK = LocalTime.of(18, 30)
    private const val EVENING_AFTER_CLASS_BUFFER = 15

    fun ensureChannel(context: Context) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Daily class summaries",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Morning schedule summary and evening attendance reminder" }
            )
        } catch (e: Exception) {
            // Channel creation can throw SecurityException on API 33+ without
            // POST_NOTIFICATIONS on some OEM builds — never let it escape.
        }
    }

    /** Public entry — scheduler failures must never crash the caller. */
    suspend fun scheduleAll(context: Context) {
        try {
            scheduleAllInternal(context)
        } catch (e: Exception) { /* ignore */ }
    }

    private suspend fun scheduleAllInternal(context: Context) {
        ensureChannel(context)
        val app = context.applicationContext as com.collegemanager.app.CollegeManagerApp
        val schedules = app.repository.schedules.first()
        val am = context.getSystemService(AlarmManager::class.java)

        val morningPi = pendingIntent(context, ACTION_MORNING, REQUEST_MORNING)
        val eveningPi = pendingIntent(context, ACTION_EVENING, REQUEST_EVENING)
        am.cancel(morningPi)
        am.cancel(eveningPi)

        if (!AppSettings.notificationsEnabled.value || schedules.isEmpty()) return

        val byDay = schedules.groupBy { it.dayOfWeek }
        val morning = nextTrigger(byDay) { firstStart, _, date ->
            LocalDateTime.of(date, LocalTime.of(firstStart / 60, firstStart % 60))
                .minusMinutes(MORNING_LEAD_MINUTES)
        }
        val evening = nextTrigger(byDay) { _, lastEnd, date ->
            val fallback = LocalDateTime.of(date, EVENING_FALLBACK)
            val afterClass = LocalDateTime.of(date, LocalTime.of(lastEnd / 60, lastEnd % 60))
                .plusMinutes(EVENING_AFTER_CLASS_BUFFER.toLong())
            if (afterClass.isAfter(fallback)) afterClass else fallback
        }

        morning?.let { (at, summary, lines) ->
            val pi = PendingIntent.getBroadcast(
                context, REQUEST_MORNING,
                Intent(context, DailyReminderReceiver::class.java)
                    .setAction(ACTION_MORNING)
                    .putExtra(EXTRA_SUMMARY, summary)
                    .putExtra(EXTRA_LINES, lines),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setExact(am, at, pi)
        }
        evening?.let { trig ->
            val at = trig.millis
            val pi = PendingIntent.getBroadcast(
                context, REQUEST_EVENING,
                Intent(context, DailyReminderReceiver::class.java)
                    .setAction(ACTION_EVENING)
                    .putExtra(EXTRA_OPEN_ATTENDANCE, true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setExact(am, at, pi)
        }
    }

    /**
     * Finds the soonest future trigger across the next 8 days.
     * [triggerFor] receives (firstClassStartMin, lastClassEndMin, date) and returns
     * the candidate LocalDateTime for that date. Returns millis + payload, or null.
     */
    private data class Trigger(val millis: Long, val summary: String, val lines: String)

    private fun nextTrigger(
        byDay: Map<Int, List<com.collegemanager.app.data.ScheduleWithSubject>>,
        triggerFor: (firstStart: Int, lastEnd: Int, date: LocalDate) -> LocalDateTime
    ): Trigger? {
        val now = LocalDateTime.now()
        var best: Trigger? = null
        for (offset in 0..7) {
            val date = LocalDate.now().plusDays(offset.toLong())
            val classes = byDay[date.dayOfWeek.value]?.sortedBy { it.startMinutes } ?: continue
            val firstStart = classes.first().startMinutes
            val lastEnd = classes.maxOf { it.endMinutes }
            val trigger = triggerFor(firstStart, lastEnd, date)
            if (!trigger.isAfter(now)) continue
            val millis = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (best == null || millis < best.millis) {
                best = Trigger(
                    millis,
                    buildSummary(date, classes),
                    buildLines(classes)
                )
            }
        }
        return best
    }

    private fun buildLines(
        classes: List<com.collegemanager.app.data.ScheduleWithSubject>
    ): String = classes.joinToString("\n") { cls ->
        "${formatTime(cls.startMinutes)} - ${cls.subjectName}"
    }

    private fun buildSummary(
        date: LocalDate,
        classes: List<com.collegemanager.app.data.ScheduleWithSubject>
    ): String {
        val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        val list = classes.joinToString(", ") { cls ->
            "${cls.subjectName} at ${formatTime(cls.startMinutes)}"
        }
        return "$dayName: $list"
    }

    private fun formatTime(minutes: Int): String {
        val h24 = minutes / 60
        val m = minutes % 60
        val ampm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 % 12 == 0 -> 12
            else -> h24 % 12
        }
        return "$h12:${"%02d".format(m)} $ampm"
    }

    private fun pendingIntent(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, DailyReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun setExact(am: AlarmManager, atMillis: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        } catch (e: SecurityException) {
            // Exact-alarm permission revoked or OEM restriction — degrade gracefully.
            try {
                am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } catch (e2: Exception) { /* give up silently */ }
        }
    }
}
