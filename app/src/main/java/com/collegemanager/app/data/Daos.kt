package com.collegemanager.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SubjectDao {
    @Query("SELECT * FROM subjects ORDER BY name")
    fun getAll(): Flow<List<Subject>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(subject: Subject): Long

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM subjects")
    suspend fun deleteAll()

    @Query("DELETE FROM attendance WHERE subjectId = :subjectId")
    suspend fun deleteAttendanceBySubject(subjectId: Long)

    @Query("DELETE FROM class_schedules WHERE subjectId = :subjectId")
    suspend fun deleteSchedulesBySubject(subjectId: Long)

    @Query("DELETE FROM marks WHERE subjectId = :subjectId")
    suspend fun deleteMarksBySubject(subjectId: Long)
}

@Dao
interface SemesterDao {
    @Query("SELECT * FROM semester_records ORDER BY semesterNumber")
    fun getAll(): Flow<List<SemesterRecord>>

    @androidx.room.Upsert
    suspend fun upsert(record: SemesterRecord)

    @Query("DELETE FROM semester_records")
    suspend fun deleteAll()
}

@Dao
interface ScheduleDao {
    @Query("""
        SELECT s.*, sub.name AS subjectName, sub.credits AS credits, sub.professor AS professor
        FROM class_schedules s
        JOIN subjects sub ON sub.id = s.subjectId
        ORDER BY s.dayOfWeek, s.startMinutes
    """)
    fun getAllWithSubject(): Flow<List<ScheduleWithSubject>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: ClassSchedule): Long

    @Query("DELETE FROM class_schedules")
    suspend fun deleteAll()

    @Query("SELECT * FROM class_schedules WHERE id = :id")
    suspend fun getById(id: Long): ClassSchedule?

    @Query("DELETE FROM class_schedules WHERE id = :id")
    suspend fun delete(id: Long)
}

@androidx.compose.runtime.Immutable
data class ScheduleWithSubject(
    val id: Long,
    val subjectId: Long,
    val dayOfWeek: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val subjectName: String,
    val credits: Int,
    val professor: String = "",
    val room: String = ""
)

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance")
    fun getAll(): Flow<List<Attendance>>

    @Query("DELETE FROM attendance")
    suspend fun deleteAll()

    @Query("""
        SELECT a.* FROM attendance a
        JOIN class_schedules s ON s.subjectId = a.subjectId
        WHERE s.id = :scheduleId AND a.date = :date
        LIMIT 1
    """)
    suspend fun getForSchedule(scheduleId: Long, date: String): Attendance?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(attendance: Attendance): Long

    @Query("DELETE FROM attendance WHERE subjectId = :subjectId AND date = :date")
    suspend fun deleteForSubjectDate(subjectId: Long, date: String)

    @Query("""
        SELECT a.subjectId,
               SUM(CASE WHEN a.status = 'PRESENT' THEN 1 ELSE 0 END) * 100.0 / COUNT(*) AS percentage
        FROM attendance a
        WHERE a.status != 'CANCELLED'
          AND NOT EXISTS (SELECT 1 FROM holidays h WHERE h.date = a.date)
        GROUP BY a.subjectId
    """)
    fun getAttendancePercentages(): Flow<List<SubjectAttendancePct>>

    @Query("""
        SELECT a.id AS id, a.subjectId AS subjectId, a.date AS date, a.status AS status,
               sub.name AS subjectName
        FROM attendance a
        JOIN subjects sub ON sub.id = a.subjectId
        ORDER BY a.date DESC, a.id DESC
    """)
    fun getLogWithSubject(): Flow<List<AttendanceLog>>
}

@androidx.compose.runtime.Immutable
data class AttendanceLog(
    val id: Long,
    val subjectId: Long,
    val date: String,
    val status: String,
    val subjectName: String
)

@androidx.compose.runtime.Immutable
data class SubjectAttendancePct(
    val subjectId: Long,
    val percentage: Double
)

@Dao
interface MarksDao {
    @Query("SELECT * FROM marks")
    fun getAll(): Flow<List<Marks>>

    @Query("SELECT * FROM marks WHERE subjectId = :subjectId")
    suspend fun getForSubject(subjectId: Long): Marks?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(marks: Marks)

    @Query("DELETE FROM marks")
    suspend fun deleteAll()
}

@Dao
interface HolidayDao {
    @Query("SELECT date FROM holidays")
    fun getAllDates(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM holidays WHERE date = :date")
    suspend fun isHoliday(date: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(holiday: Holiday)

    @Query("DELETE FROM holidays WHERE date = :date")
    suspend fun delete(date: String)

    @Query("DELETE FROM holidays")
    suspend fun deleteAll()
}

@Dao
interface ExtraClassDao {
    @Query("""
        SELECT e.*, sub.name AS subjectName
        FROM extra_classes e
        JOIN subjects sub ON sub.id = e.subjectId
        ORDER BY e.date, e.startMinutes
    """)
    fun getAllWithSubject(): Flow<List<ExtraClassWithSubject>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(extra: ExtraClass): Long

    @Query("DELETE FROM extra_classes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM extra_classes")
    suspend fun deleteAll()
}

@androidx.compose.runtime.Immutable
data class ExtraClassWithSubject(
    val id: Long,
    val subjectId: Long,
    val date: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val room: String,
    val subjectName: String
)

@Dao
interface ExamEventDao {
    @Query("SELECT * FROM exam_events ORDER BY dateMillis")
    fun getAll(): Flow<List<ExamEvent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: ExamEvent): Long

    @Query("DELETE FROM exam_events WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM exam_events")
    suspend fun deleteAll()
}
