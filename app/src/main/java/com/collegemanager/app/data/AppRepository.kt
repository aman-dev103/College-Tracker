package com.collegemanager.app.data

import android.content.Context
import com.collegemanager.app.notifications.AutoMuteScheduler
import com.collegemanager.app.notifications.DailyReminderScheduler
import com.collegemanager.app.widget.AttendanceWidget
import com.collegemanager.app.widget.NextClassWidget
import com.collegemanager.app.widget.ScheduleWidget
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class AppRepository(private val db: AppDatabase, private val context: Context) {

    val subjects: Flow<List<Subject>> = db.subjectDao().getAll()
    val schedules: Flow<List<ScheduleWithSubject>> = db.scheduleDao().getAllWithSubject()
    val attendance: Flow<List<Attendance>> = db.attendanceDao().getAll()
    val attendancePercentages: Flow<List<SubjectAttendancePct>> =
        db.attendanceDao().getAttendancePercentages()
    val marks: Flow<List<Marks>> = db.marksDao().getAll()
    val attendanceLog: Flow<List<AttendanceLog>> = db.attendanceDao().getLogWithSubject()
    val semesters: Flow<List<SemesterRecord>> = db.semesterDao().getAll()
    val holidayDates: Flow<Set<String>> =
        db.holidayDao().getAllDates().map { it.toSet() }
            .flowOn(kotlinx.coroutines.Dispatchers.Default)
    val extraClasses: Flow<List<ExtraClassWithSubject>> = db.extraClassDao().getAllWithSubject()
    val examEvents: Flow<List<ExamEvent>> = db.examEventDao().getAll()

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
            db.holidayDao().deleteAll()
            db.extraClassDao().deleteAll()
            db.examEventDao().deleteAll()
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

    /** Removes any attendance record for a subject on a date (undo path). */
    suspend fun clearAttendance(subjectId: Long, date: String) {
        db.attendanceDao().deleteForSubjectDate(subjectId, date)
        refreshWidget()
    }

    /** Logs a class as cancelled — excluded from attendance percentages. */
    suspend fun markClassCancelled(scheduleId: Long, subjectId: Long, date: String) {
        val existing = db.attendanceDao().getForSchedule(scheduleId, date)
        db.attendanceDao().upsert(
            Attendance(
                id = existing?.id ?: 0,
                subjectId = subjectId,
                date = date,
                status = "CANCELLED"
            )
        )
        refreshWidget()
    }

    // ---------- Holidays ----------

    suspend fun toggleHoliday(date: String) {
        if (db.holidayDao().isHoliday(date) > 0) db.holidayDao().delete(date)
        else db.holidayDao().upsert(Holiday(date))
    }

    // ---------- Extra / makeup classes ----------

    suspend fun addExtraClass(extra: ExtraClass, present: Boolean) {
        db.withTransaction {
            db.extraClassDao().upsert(extra)
            // Extras count toward attendance like a normal lecture.
            val existing = db.attendanceDao().getAll().first()
                .firstOrNull { it.subjectId == extra.subjectId && it.date == extra.date }
            db.attendanceDao().upsert(
                Attendance(
                    id = existing?.id ?: 0,
                    subjectId = extra.subjectId,
                    date = extra.date,
                    status = if (present) "PRESENT" else "ABSENT"
                )
            )
        }
        refreshWidget()
    }

    suspend fun deleteExtraClass(id: Long) {
        db.extraClassDao().delete(id)
        refreshWidget()
    }

    // ---------- Exam / viva countdown events ----------

    suspend fun addExamEvent(event: ExamEvent): Long = db.examEventDao().upsert(event)

    suspend fun deleteExamEvent(id: Long) = db.examEventDao().delete(id)

    suspend fun rescheduleReminders() {
        DailyReminderScheduler.scheduleAll(context)
        AutoMuteScheduler.sync(context)
    }

    private suspend fun refreshWidget() {
        runCatching {
            ScheduleWidget().updateAll(context)
            NextClassWidget().updateAll(context)
            AttendanceWidget().updateAll(context)
        }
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
        .put("room", s.room)

    private fun extraClassJson(e: ExtraClass) = org.json.JSONObject()
        .put("id", e.id).put("subjectId", e.subjectId).put("date", e.date)
        .put("startMinutes", e.startMinutes).put("endMinutes", e.endMinutes)
        .put("room", e.room)

    private fun examEventJson(e: ExamEvent) = org.json.JSONObject()
        .put("id", e.id).put("title", e.title).put("subjectName", e.subjectName)
        .put("dateMillis", e.dateMillis).put("type", e.type)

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
        val hols = db.holidayDao().getAllDates().first()
        val extras = db.extraClassDao().getAllWithSubject().first()
        val exams = db.examEventDao().getAll().first()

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
            .put("holidays", arr(hols.map { org.json.JSONObject().put("date", it) }))
            .put("extraClasses", arr(extras.map { extraClassJson(
                ExtraClass(it.id, it.subjectId, it.date, it.startMinutes, it.endMinutes, it.room)
            ) }))
            .put("examEvents", arr(exams.map { examEventJson(it) }))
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
                endMinutes = o.optInt("endMinutes", 0),
                room = o.optString("room", "")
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

        val holidays = (0 until parseArray("holidays").length()).map { i ->
            Holiday(parseArray("holidays").getJSONObject(i).optString("date"))
        }
        val extras = (0 until parseArray("extraClasses").length()).map { i ->
            val o = parseArray("extraClasses").getJSONObject(i)
            ExtraClass(
                id = o.optLong("id", 0), subjectId = o.optLong("subjectId"),
                date = o.optString("date"),
                startMinutes = o.optInt("startMinutes", 0),
                endMinutes = o.optInt("endMinutes", 0),
                room = o.optString("room", "")
            )
        }
        val exams = (0 until parseArray("examEvents").length()).map { i ->
            val o = parseArray("examEvents").getJSONObject(i)
            ExamEvent(
                id = o.optLong("id", 0), title = o.optString("title"),
                subjectName = o.optString("subjectName"),
                dateMillis = o.optLong("dateMillis", 0),
                type = o.optString("type", "EXAM")
            )
        }

        db.withTransaction {
            db.attendanceDao().deleteAll()
            db.scheduleDao().deleteAll()
            db.marksDao().deleteAll()
            db.semesterDao().deleteAll()
            db.subjectDao().deleteAll()
            db.holidayDao().deleteAll()
            db.extraClassDao().deleteAll()
            db.examEventDao().deleteAll()
            subjects.forEach { db.subjectDao().upsert(it) }
            schedules.forEach { db.scheduleDao().upsert(it) }
            attendance.forEach { db.attendanceDao().upsert(it) }
            marks.forEach { db.marksDao().upsert(it) }
            semesters.forEach { db.semesterDao().upsert(it) }
            holidays.forEach { db.holidayDao().upsert(it) }
            extras.forEach { db.extraClassDao().upsert(it) }
            exams.forEach { db.examEventDao().upsert(it) }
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

    // ---------- QR timetable sharing ----------

    /** Compact subjects+slots JSON, GZIP+Base64 encoded for a QR payload. */
    suspend fun timetableQrPayload(): String {
        val subs = db.subjectDao().getAll().first()
        val scheds = db.scheduleDao().getAllWithSubject().first()
        val json = org.json.JSONObject()
            .put("app", "college_tracker_qr")
            .put("v", 1)
            .put(
                "subjects", org.json.JSONArray(subs.map {
                    org.json.JSONObject()
                        .put("name", it.name).put("professor", it.professor)
                        .put("credits", it.credits)
                })
            )
            .put(
                "schedules", org.json.JSONArray(scheds.map {
                    org.json.JSONObject()
                        .put("subject", it.subjectName).put("dayOfWeek", it.dayOfWeek)
                        .put("startMinutes", it.startMinutes).put("endMinutes", it.endMinutes)
                        .put("room", it.room)
                })
            )
        return com.collegemanager.app.updater.QrCodec.encodePayload(json.toString())
    }

    @androidx.compose.runtime.Immutable
    data class QrTimetable(
        val subjects: List<Triple<String, String, Int>>, // name, professor, credits
        val schedules: List<org.json.JSONObject>          // raw slot objects
    )

    /** Decodes a scanned payload; null when it isn't a College Tracker QR. */
    fun parseQrPayload(payload: String): QrTimetable? {
        val json = com.collegemanager.app.updater.QrCodec.decodePayload(payload) ?: return null
        return runCatching {
            val root = org.json.JSONObject(json)
            if (root.optString("app") != "college_tracker_qr") return null
            val subs = root.optJSONArray("subjects") ?: return null
            val subjects = (0 until subs.length()).map { i ->
                val o = subs.getJSONObject(i)
                Triple(
                    o.optString("name"), o.optString("professor"), o.optInt("credits", 4)
                )
            }
            val schedArr = root.optJSONArray("schedules") ?: org.json.JSONArray()
            val schedules = (0 until schedArr.length()).map { schedArr.getJSONObject(it) }
            QrTimetable(subjects, schedules)
        }.getOrNull()
    }

    /**
     * Imports a decoded timetable. Merge matches subjects by name and skips
     * duplicate slots; replace wipes the current timetable first.
     */
    suspend fun importQrTimetable(qr: QrTimetable, replace: Boolean) {
        db.withTransaction {
            val existingSubjects = db.subjectDao().getAll().first()
            val nameToId = existingSubjects.associate {
                it.name.trim().lowercase() to it.id
            }.toMutableMap()
            val existingSlots = if (!replace) {
                db.scheduleDao().getAllWithSubject().first().map {
                    Quad(it.subjectId, it.dayOfWeek, it.startMinutes, it.endMinutes)
                }.toMutableSet()
            } else mutableSetOf()

            if (replace) {
                db.extraClassDao().deleteAll()
                db.scheduleDao().deleteAll()
                db.subjectDao().deleteAll()
                // Orphaned attendance/marks reference deleted subject ids.
                db.attendanceDao().deleteAll()
                db.marksDao().deleteAll()
                nameToId.clear()
            }

            qr.subjects.forEach { (name, professor, credits) ->
                val key = name.trim().lowercase()
                if (key !in nameToId) {
                    nameToId[key] = db.subjectDao().upsert(
                        Subject(name = name.trim(), professor = professor, credits = credits)
                    )
                }
            }

            qr.schedules.forEach { o ->
                val subjectName = o.optString("subject").trim().lowercase()
                val sid = nameToId[subjectName] ?: return@forEach
                val slot = Quad(
                    sid, o.optInt("dayOfWeek", 1),
                    o.optInt("startMinutes", 0), o.optInt("endMinutes", 0)
                )
                if (slot in existingSlots) return@forEach
                existingSlots.add(slot)
                db.scheduleDao().upsert(
                    ClassSchedule(
                        subjectId = sid,
                        dayOfWeek = slot.b, startMinutes = slot.c, endMinutes = slot.d,
                        room = o.optString("room", "")
                    )
                )
            }
        }
        DailyReminderScheduler.scheduleAll(context)
        AutoMuteScheduler.sync(context)
        refreshWidget()
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    /** Deletes every row in every table — fresh state. */
    suspend fun wipeAllData() {
        db.withTransaction {
            db.attendanceDao().deleteAll()
            db.scheduleDao().deleteAll()
            db.marksDao().deleteAll()
            db.semesterDao().deleteAll()
            db.subjectDao().deleteAll()
            db.holidayDao().deleteAll()
            db.extraClassDao().deleteAll()
            db.examEventDao().deleteAll()
        }
        refreshWidget()
    }
}
