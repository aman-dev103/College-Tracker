package com.collegemanager.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "subjects")
@androidx.compose.runtime.Immutable
data class Subject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val professor: String,
    val credits: Int
)

@Entity(
    tableName = "class_schedules",
    foreignKeys = [androidx.room.ForeignKey(
        entity = Subject::class,
        parentColumns = ["id"],
        childColumns = ["subjectId"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )],
    indices = [androidx.room.Index("subjectId")]
)
@androidx.compose.runtime.Immutable
data class ClassSchedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    // 1 = Monday ... 7 = Sunday (java.time.DayOfWeek value)
    val dayOfWeek: Int,
    // minutes since midnight
    val startMinutes: Int,
    val endMinutes: Int,
    // optional room / lab tag, e.g. "Room 204", "IT Lab 2"
    val room: String = ""
)

/** A date marked as a holiday — classes that day are dimmed and never counted. */
@Entity(tableName = "holidays")
@androidx.compose.runtime.Immutable
data class Holiday(
    @PrimaryKey val date: String // ISO local date, e.g. "2026-11-06"
)

/** One-off class logged for a specific date (makeup / extra lecture). */
@Entity(tableName = "extra_classes")
@androidx.compose.runtime.Immutable
data class ExtraClass(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    // ISO local date
    val date: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val room: String = ""
)

/** Countdown event shown on the Schedule screen (exam / viva / assignment). */
@Entity(tableName = "exam_events")
@androidx.compose.runtime.Immutable
data class ExamEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subjectName: String = "",
    // epoch millis at start of day
    val dateMillis: Long,
    // "EXAM", "VIVA" or "ASSIGNMENT"
    val type: String = "EXAM"
)

@Entity(
    tableName = "attendance",
    indices = [androidx.room.Index(value = ["subjectId", "date"], unique = true)]
)
@androidx.compose.runtime.Immutable
data class Attendance(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    // ISO local date, e.g. "2026-11-06"
    val date: String,
    // "PRESENT" or "ABSENT"
    val status: String
)

@Entity(tableName = "marks")
@androidx.compose.runtime.Immutable
data class Marks(
    @PrimaryKey val subjectId: Long,
    // -1 means "not yet entered"
    val ct1: Int = -1,          // max 15
    val ct2: Int = -1,          // max 15
    val internalAssessment: Int = -1, // max 10
    // Combined internals block (colleges that merge CT1+CT2+IA into one 40-mark component)
    val internalsCombined: Int = -1,  // max 40, -1 = not used
    val finalExam: Int = -1,     // max 60
    // "Direct (Out of 100)" mode: single total out of 100, -1 = not used
    val directTotal: Int = -1
) {
    companion object {
        const val MAX_CT1 = 15
        const val MAX_CT2 = 15
        const val MAX_INTERNAL = 10
        const val MAX_INTERNALS_COMBINED = 40
        const val MAX_FINAL = 60
        const val MAX_TOTAL = 100
    }
}

@Entity(tableName = "semester_records")
@androidx.compose.runtime.Immutable
data class SemesterRecord(
    @PrimaryKey val semesterNumber: Int, // 1 to 8
    val sgpa: Double,
    val credits: Int = 20
)
