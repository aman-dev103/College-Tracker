package com.collegemanager.app.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.collegemanager.app.CollegeManagerApp
import com.collegemanager.app.R
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DailyReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val nm = context.getSystemService(NotificationManager::class.java)
        DailyReminderScheduler.ensureChannel(context)

        val canPost = Notifications.canPost(context)
        when (action) {
            DailyReminderScheduler.ACTION_MORNING -> {
                val summary = intent.getStringExtra(DailyReminderScheduler.EXTRA_SUMMARY)
                    ?: return
                val lines = intent.getStringExtra(DailyReminderScheduler.EXTRA_LINES)
                    ?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()
                if (canPost) {
                    Notifications.notify(context, NOTIF_MORNING, morningNotification(context, summary, lines))
                }
            }
            DailyReminderScheduler.ACTION_EVENING -> {
                if (canPost) {
                    // Attendance actions need today's subjects — fetch async, then post.
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            postGroupedEvening(context)
                        } catch (e: Exception) { /* ignore */ } finally {
                            pending.finish()
                        }
                    }
                }
                // Re-arm next day's alarms.
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        DailyReminderScheduler.scheduleAll(context)
                    } catch (e: Exception) { /* ignore */ }
                }
                return
            }
            else -> return
        }

        // Re-arm the next day's alarms so the cycle continues.
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                DailyReminderScheduler.scheduleAll(context)
            } catch (e: Exception) { /* ignore */ } finally {
                pending.finish()
            }
        }
    }

    /** Distinct subjects scheduled today that have NO attendance record yet. */
    private suspend fun pendingSubjects(context: Context):
        List<Pair<Long, String>> {
        val app = context.applicationContext as CollegeManagerApp
        val today = java.time.LocalDate.now()
        val all = app.repository.schedules.first()
            .filter { it.dayOfWeek == today.dayOfWeek.value }
        val marked = app.repository.attendance.first()
            .filter { it.date == today.toString() }
            .map { it.subjectId }.toSet()
        return all
            .distinctBy { it.subjectId }
            .filter { it.subjectId !in marked }
            .sortedBy { it.startMinutes }
            .map { it.subjectId to it.subjectName }
    }

    private fun openAppIntent(context: Context, openAttendance: Boolean): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.apply {
                if (openAttendance) {
                    putExtra(DailyReminderScheduler.EXTRA_OPEN_ATTENDANCE, true)
                }
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        return PendingIntent.getActivity(
            context, if (openAttendance) 1 else 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun attendanceAction(
        context: Context,
        subjectId: Long,
        subjectName: String,
        present: Boolean,
        requestCode: Int,
        notificationId: Int,
        remainingIds: LongArray = longArrayOf()
    ): NotificationCompat.Action {
        val intent = Intent(
            context,
            AttendanceReceiver::class.java
        ).apply {
            action = if (present) AttendanceReceiver.ACTION_PRESENT
            else AttendanceReceiver.ACTION_ABSENT
            putExtra(AttendanceReceiver.EXTRA_SUBJECT_ID, subjectId)
            putExtra(AttendanceReceiver.EXTRA_DATE, java.time.LocalDate.now().toString())
            putExtra(AttendanceReceiver.EXTRA_SUBJECT_NAME, subjectName)
            putExtra(AttendanceReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(AttendanceReceiver.EXTRA_REMAINING_IDS, remainingIds)
        }
        val pi = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(
            0,
            (if (present) "✓ " else "✗ ") + subjectName,
            pi
        ).build()
    }

    private fun morningNotification(
        context: Context,
        summary: String,
        lines: List<String>
    ): android.app.Notification {
        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle("Today's Schedule")
        lines.forEach { inbox.addLine(it) }
        return NotificationCompat.Builder(context, DailyReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle("First class in 30 mins!")
            .setContentText(summary)
            .setStyle(inbox)
            .setContentIntent(openAppIntent(context, openAttendance = false))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    /** All-at-once grouped blast for an explicit subject list. */
    internal suspend fun postGroupedList(
        context: Context,
        items: List<Pair<Long, String>>
    ) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val pending = items
        if (pending.isEmpty()) {
            nm.cancel(NOTIF_EVENING)
            nm.cancel(NOTIF_EVENING_SUMMARY)
            return
        }
        pending.forEachIndexed { i, (subjectId, name) ->
            val notifId = NOTIF_EVENING_BASE + i
            val builder = NotificationCompat.Builder(context, DailyReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(name)
                .setContentText("Did you attend this class today?")
                .setGroup(AttendanceReceiver.GROUP_ID)
                .setContentIntent(openAppIntent(context, openAttendance = true))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
            builder.addAction(
                attendanceAction(context, subjectId, name, true, notifId * 10, notifId)
            )
            builder.addAction(
                attendanceAction(context, subjectId, name, false, notifId * 10 + 1, notifId)
            )
            Notifications.notify(context, notifId, builder.build())
        }
        Notifications.notify(
            context,
            NOTIF_EVENING_SUMMARY,
            NotificationCompat.Builder(context, DailyReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle("Pending attendance")
                .setContentText("${pending.size} class${if (pending.size == 1) "" else "es"} to mark")
                .setStyle(
                    NotificationCompat.InboxStyle().also { style ->
                        style.setSummaryText("Pending Attendance")
                        pending.forEach { (_, n) -> style.addLine(n) }
                    }
                )
                .setGroup(AttendanceReceiver.GROUP_ID)
                .setGroupSummary(true)
                .setContentIntent(openAppIntent(context, openAttendance = true))
                .build()
        )
    }

    /** All-at-once grouped blast for today's pending subjects. */
    internal suspend fun postGroupedEvening(context: Context) =
        postGroupedList(context, pendingSubjects(context))

    /** Sequential queue: show ONLY the first pending class — no grouping. */
    private suspend fun showFirstPending(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val pending = pendingSubjects(context)
        val first = pending.firstOrNull()
        if (first == null) {
            // Queue empty — clear any stale prompt.
            nm.cancel(NOTIF_EVENING)
            return
        }
        val (subjectId, name) = first
        val rest = pending.drop(1).map { it.first }.toLongArray()
        postSingle(context, subjectId, name, rest)
    }

    /** Posts the single ungrouped Present/Absent prompt for one subject. */
    internal fun postSingle(
        context: Context,
        subjectId: Long,
        name: String,
        remainingIds: LongArray = longArrayOf()
    ) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val builder = NotificationCompat.Builder(context, DailyReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(name)
            .setContentText("Did you attend this class today?")
            .setContentIntent(openAppIntent(context, openAttendance = true))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        builder.addAction(
            attendanceAction(context, subjectId, name, true,
                NOTIF_EVENING * 10, NOTIF_EVENING, remainingIds)
        )
        builder.addAction(
            attendanceAction(context, subjectId, name, false,
                NOTIF_EVENING * 10 + 1, NOTIF_EVENING, remainingIds)
        )
        Notifications.notify(context, NOTIF_EVENING, builder.build())
    }

    companion object {
        private const val NOTIF_MORNING = 7101
        private const val NOTIF_EVENING = 7102
        private const val NOTIF_EVENING_BASE = 7200
        private const val NOTIF_EVENING_SUMMARY = 7299

        /** Entry point: blast the full grouped pending-attendance stack. */
        fun triggerNextEveningNotification(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    DailyReminderReceiver().postGroupedEvening(context)
                } catch (e: Exception) { /* ignore */ }
            }
        }

        /**
         * Debug: always produce a visible prompt. Uses the real pending queue when
         * possible, otherwise falls back to ANY scheduled subject so the UI can be
         * tested on days with no classes or when everything is already marked.
         */
        fun debugEvening(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val receiver = DailyReminderReceiver()
                    val pending = receiver.pendingSubjects(context)
                    if (pending.isNotEmpty()) {
                        receiver.postGroupedEvening(context)
                        return@launch
                    }
                    // Fallback: ALL subjects from the DB, ignoring date/attendance —
                    // forces the full grouped stack for UI testing.
                    val app = context.applicationContext as CollegeManagerApp
                    val all = app.repository.schedules.first()
                        .distinctBy { it.subjectId }
                        .map { it.subjectId to it.subjectName }
                    if (all.isNotEmpty()) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(
                                context,
                                "No pending classes — forcing test group",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        receiver.postGroupedList(context, all)
                    } else {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(
                                context,
                                "Database is empty — add a subject first",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } catch (e: Exception) { /* ignore */ }
            }
        }
    }
}
