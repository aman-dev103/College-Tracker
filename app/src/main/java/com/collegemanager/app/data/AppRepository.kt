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

    // ---------- Backup / Restore ----------

    private fun subjectJson(s: Subject) = org.json.JSONObject()
        .put("id", s.id).put("name", s.name)
        .put("professor", s.professor).put("credits", s.credits)

    private fun scheduleJson(s: ClassSchedule) = org.json.JSONObject()
        .put("id", s.id).put("subjectId", s.subjectId)
        .put("dayOfWeek", s.dayOfWeek)
        .put("startMinutes", s.startMinutes).put("endMinutes", s.endMinutes)

    private fun attendanceJson(a: Attendance) = org.json.JSONObject()
        .put("id", a.id).put("subjectId", a.subjectId)
        .put("date", a.date).put("status", a.status)

    private fun marksJson(m: Marks) = org.json.JSONObject()
        .put("subjectId", m.subjectId).put("ct1", m.ct1).put("ct2", m.ct2)
        .put("internalAssessment", m.internalAssessment)
        .put("internalsCombined", m.internalsCombined)
        .put("finalExam", m.finalExam).put("directTotal", m.directTotal)

    private fun semesterJson(r: SemesterRecord) = org.json.JSONObject()
        .put("semesterNumber", r.semesterNumber)
        .put("sgpa", r.sgpa).put("credits", r.credits)

    /** Exports every Room table plus key preferences as a JSON string. */
    suspend fun exportBackup(): String {
        val subs = db.subjectDao().getAll().first()
        val scheds = db.scheduleDao().getAllWithSubject().first().map {
            ClassSchedule(it.id, it.subjectId, it.dayOfWeek, it.startMinutes, it.endMinutes)
        }
        val att = db.attendanceDao().getAll().first()
        val mrk = db.marksDao().getAll().first()
        val sems = db.semesterDao().getAll().first()

        fun arr(list: List<org.json.JSONObject>) = org.json.JSONArray(list)
        return org.json.JSONObject()
            .put("app", "college_tracker")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("subjects", arr(subs.map { subjectJson(it) }))
            .put("schedules", arr(scheds.map { scheduleJson(it) }))
            .put("attendance", arr(att.map { attendanceJson(it) }))
            .put("marks", arr(mrk.map { marksJson(it) }))
            .put("semesters", arr(sems.map { semesterJson(it) }))
            .put(
                "settings", org.json.JSONObject()
                    .put("marksStructure", com.collegemanager.app.settings.AppSettings.marksStructure.value)
                    .put("currentSemester", com.collegemanager.app.settings.AppSettings.currentSemester.value)
                    .put("themeMode", com.collegemanager.app.settings.AppSettings.themeMode.value)
            )
            .toString(2)
    }

    /** Validates and restores a backup JSON, replacing all existing data. */
    suspend fun importBackup(json: String) {
        val root = org.json.JSONObject(json)
        require(root.optString("app") == "college_tracker") { "Not a College Tracker backup" }
        require(root.optInt("version", 0) >= 1) { "Unsupported backup version" }

        fun parseArray(key: String): org.json.JSONArray =
            root.optJSONArray(key) ?: org.json.JSONArray()

        val subjects = (0 until parseArray("subjects").length()).map { i ->
            val o = parseArray("subjects").getJSONObject(i)
            Subject(
                id = o.optLong("id", 0), name = o.optString("name"),
                professor = o.optString("professor"), credits = o.optInt("credits", 4)
            )
        }
        val schedules = (0 until parseArray("schedules").length()).map { i ->
            val o = parseArray("schedules").getJSONObject(i)
            ClassSchedule(
                id = o.optLong("id", 0), subjectId = o.optLong("subjectId"),
                dayOfWeek = o.optInt("dayOfWeek", 1),
                startMinutes = o.optInt("startMinutes", 0),
                endMinutes = o.optInt("endMinutes", 0)
            )
        }
        val attendance = (0 until parseArray("attendance").length()).map { i ->
            val o = parseArray("attendance").getJSONObject(i)
            Attendance(
                id = o.optLong("id", 0), subjectId = o.optLong("subjectId"),
                date = o.optString("date"), status = o.optString("status", "PRESENT")
            )
        }
        val marks = (0 until parseArray("marks").length()).map { i ->
            val o = parseArray("marks").getJSONObject(i)
            Marks(
                subjectId = o.optLong("subjectId"),
                ct1 = o.optInt("ct1", -1), ct2 = o.optInt("ct2", -1),
                internalAssessment = o.optInt("internalAssessment", -1),
                internalsCombined = o.optInt("internalsCombined", -1),
                finalExam = o.optInt("finalExam", -1),
                directTotal = o.optInt("directTotal", -1)
            )
        }
        val semesters = (0 until parseArray("semesters").length()).map { i ->
            val o = parseArray("semesters").getJSONObject(i)
            SemesterRecord(
                semesterNumber = o.optInt("semesterNumber", 1),
                sgpa = o.optDouble("sgpa", 0.0), credits = o.optInt("credits", 20)
            )
        }

        db.withTransaction {
            db.attendanceDao().deleteAll()
            db.scheduleDao().deleteAll()
            db.marksDao().deleteAll()
            db.semesterDao().deleteAll()
            db.subjectDao().deleteAll()
            subjects.forEach { db.subjectDao().upsert(it) }
            schedules.forEach { db.scheduleDao().upsert(it) }
            attendance.forEach { db.attendanceDao().upsert(it) }
            marks.forEach { db.marksDao().upsert(it) }
            semesters.forEach { db.semesterDao().upsert(it) }
        }
        refreshWidget()

        // Restore a small set of preferences when present.
        root.optJSONObject("settings")?.let { s ->
            if (s.has("marksStructure")) {
                com.collegemanager.app.settings.AppSettings.setMarksStructure(
                    s.optInt("marksStructure", 0)
                )
            }
            if (s.has("currentSemester")) {
                com.collegemanager.app.settings.AppSettings.setCurrentSemester(
                    s.optInt("currentSemester", 1)
                )
            }
        }
    }

    /** Deletes every row in every table — fresh state. */
    suspend fun wipeAllData() {
        db.withTransaction {
            db.attendanceDao().deleteAll()
            db.scheduleDao().deleteAll()
            db.marksDao().deleteAll()
            db.semesterDao().deleteAll()
            db.subjectDao().deleteAll()
        }
        refreshWidget()
    }
}
