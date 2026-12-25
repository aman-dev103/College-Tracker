package com.collegemanager.app.data

import android.content.Context
import com.collegemanager.app.notifications.AutoMuteScheduler
import com.collegemanager.app.notifications.DailyReminderScheduler
import com.collegemanager.app.widget.ScheduleWidget
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class AppRepository(private val db: AppDatabase, private val context: Context) {

    val subjects: Flow<List<Subject>> = db.subjectDao().getAll()
    val schedules: Flow<List<ScheduleWithSubject>> = db.scheduleDao().getAllWithSubject()
    val attendance: Flow<List<Attendance>> = db.attendanceDao().getAll()
    val attendancePercentages: Flow<List<SubjectAttendancePct>> =
        db.attendanceDao().getAttendancePercentages()
    val marks: Flow<List<Marks>> = db.marksDao().getAll()
    val attendanceLog: Flow<List<AttendanceLog>> = db.attendanceDao().getLogWithSubject()
    val semesters: Flow<List<SemesterRecord>> = db.semesterDao().getAll()

    suspend fun addSubject(subject: Subject): Long {
        val id = db.subjectDao().upsert(subject)
        refreshWidget()
        return id
    }

    suspend fun updateSubject(subject: Subject) {
        db.subjectDao().upsert(subject)
        refreshWidget()
    }

    suspend fun deleteSubject(id: Long) {
        // Cascade: wipe attendance, schedules and marks for this subject so
        // Stats/history never show orphaned rows.
        db.withTransaction {
            db.subjectDao().deleteAttendanceBySubject(id)
            db.subjectDao().deleteSchedulesBySubject(id)
            db.subjectDao().deleteMarksBySubject(id)
            db.subjectDao().delete(id)
        }
        refreshWidget()
    }

    suspend fun upsertSemester(record: SemesterRecord) {
        db.semesterDao().upsert(record)
    }

    /**
     * Archives the finished semester (SGPA + credits into semester_records),
     * wipes all active subjects/schedules/attendance/marks, and returns the
     * semester number that was completed.
     */
    suspend fun archiveSemester(sgpa: Double, credits: Int): Int {
        val appSettings = com.collegemanager.app.settings.AppSettings
        val sem = appSettings.currentSemester.value
        db.withTransaction {
            db.semesterDao().upsert(SemesterRecord(sem, sgpa, credits))
            db.attendanceDao().deleteAll()
            db.scheduleDao().deleteAll()
            db.marksDao().deleteAll()
            db.subjectDao().deleteAll()
        }
        appSettings.setCurrentSemester(sem + 1)
        refreshWidget()
        return sem
    }

    suspend fun addSchedule(schedule: ClassSchedule) {
        db.scheduleDao().upsert(schedule)
        DailyReminderScheduler.scheduleAll(context)
        AutoMuteScheduler.sync(context)
        refreshWidget()
    }

    suspend fun deleteSchedule(id: Long) {
        db.scheduleDao().delete(id)
        DailyReminderScheduler.scheduleAll(context)
        AutoMuteScheduler.sync(context)
        refreshWidget()
    }

    suspend fun updateSchedule(schedule: ClassSchedule) {
        db.scheduleDao().upsert(schedule)
        DailyReminderScheduler.scheduleAll(context)
        AutoMuteScheduler.sync(context)
        refreshWidget()
    }

    suspend fun getScheduleById(id: Long): ClassSchedule? = db.scheduleDao().getById(id)

    suspend fun markAttendance(scheduleId: Long, subjectId: Long, date: String, present: Boolean) {
        val existing = db.attendanceDao().getForSchedule(scheduleId, date)
        db.attendanceDao().upsert(
            Attendance(
                id = existing?.id ?: 0,
                subjectId = subjectId,
                date = date,
                status = if (present) "PRESENT" else "ABSENT"
            )
        )
        refreshWidget()
    }

    suspend fun markAttendanceForSubject(subjectId: Long, date: String, present: Boolean) {
        val existing = attendance.first().firstOrNull { it.subjectId == subjectId && it.date == date }
        db.attendanceDao().upsert(
            Attendance(
                id = existing?.id ?: 0,
                subjectId = subjectId,
                date = date,
                status = if (present) "PRESENT" else "ABSENT"
            )
        )
        refreshWidget()
    }

    suspend fun rescheduleReminders() {
        DailyReminderScheduler.scheduleAll(context)
        AutoMuteScheduler.sync(context)
    }

    private suspend fun refreshWidget() {
        runCatching { ScheduleWidget().updateAll(context) }
    }

    suspend fun saveMarks(marks: Marks) = db.marksDao().upsert(marks)

    suspend fun getSubjectName(subjectId: Long): String? =
        subjects.first().firstOrNull { it.id == subjectId }?.name
}
