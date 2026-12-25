package com.collegemanager.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.collegemanager.app.CollegeManagerApp
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles Present/Absent action buttons on the evening attendance notification.
 * Writes straight to Room in the background — no activity launch needed.
 */
class AttendanceReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val subjectId = intent.getLongExtra(EXTRA_SUBJECT_ID, -1L)
        if (subjectId < 0) return
        val date = intent.getStringExtra(EXTRA_DATE)
            ?: LocalDate.now().toString()
        val present = intent.action == ACTION_PRESENT
        // Payload queue: subject IDs still waiting for an answer.
        val remainingIds = intent.getLongArrayExtra(EXTRA_REMAINING_IDS) ?: longArrayOf()

        // Dismiss this class's notification instantly for UI feedback.
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId >= 0) {
            nm?.cancel(notifId)
        }

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as CollegeManagerApp
                app.repository.markAttendanceForSubject(subjectId, date, present)
                // Insert is a suspending Room write — fully committed here.
                // Brief settle so the pending-query flow observes the new row,
                // then surface the next class's prompt (no race).
                kotlinx.coroutines.delay(50)
                // Let Android's shade register the child cancel, then count
                // remaining NON-summary members of the group. Test-mode safe:
                // doesn't depend on today's schedule matching the DB.
                kotlinx.coroutines.delay(500)
                val remainingChildren = runCatching {
                    nm?.activeNotifications?.count {
                        it.notification.group == GROUP_ID &&
                            (it.notification.flags and
                                android.app.Notification.FLAG_GROUP_SUMMARY) == 0
                    }
                }.getOrNull() ?: 0
                if (remainingChildren == 0) nm?.cancel(GROUP_SUMMARY_ID)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PRESENT = "com.collegemanager.app.MARK_PRESENT"
        const val ACTION_ABSENT = "com.collegemanager.app.MARK_ABSENT"
        const val EXTRA_SUBJECT_ID = "subject_id"
        const val EXTRA_DATE = "date"
        const val EXTRA_SUBJECT_NAME = "subject_name"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_REMAINING_IDS = "remaining_ids"

        const val GROUP_ID = "EVENING_ATTENDANCE_GROUP"
        const val GROUP_SUMMARY_ID = 7299
    }
}
