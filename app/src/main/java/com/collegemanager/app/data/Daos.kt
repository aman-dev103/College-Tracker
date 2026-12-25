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

data class ScheduleWithSubject(
    val id: Long,
    val subjectId: Long,
    val dayOfWeek: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val subjectName: String,
    val credits: Int,
    val professor: String = ""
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

    @Query("""
        SELECT subjectId, 
               SUM(CASE WHEN status = 'PRESENT' THEN 1 ELSE 0 END) * 100.0 / COUNT(*) AS percentage
        FROM attendance
        GROUP BY subjectId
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

data class AttendanceLog(
    val id: Long,
    val subjectId: Long,
    val date: String,
    val status: String,
    val subjectName: String
)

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
