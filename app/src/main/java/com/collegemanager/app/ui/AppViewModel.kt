package com.collegemanager.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collegemanager.app.data.AppRepository
import com.collegemanager.app.data.ClassSchedule
import com.collegemanager.app.data.Marks
import com.collegemanager.app.data.ScheduleWithSubject
import com.collegemanager.app.data.Subject
import com.collegemanager.app.domain.Grading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class AppViewModel(private val repository: AppRepository) : ViewModel() {

    val subjects: StateFlow<List<Subject>> = repository.subjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val schedules: StateFlow<List<ScheduleWithSubject>> = repository.schedules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attendance: StateFlow<List<com.collegemanager.app.data.Attendance>> = repository.attendance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attendancePercentages: StateFlow<Map<Long, Double>> = repository.attendancePercentages
        .map { list -> list.associate { it.subjectId to it.percentage } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val marksList: StateFlow<List<Marks>> = repository.marks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val marksBySubject: StateFlow<Map<Long, Marks>> = marksList
        .map { it.associateBy { m -> m.subjectId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val semesters: StateFlow<List<com.collegemanager.app.data.SemesterRecord>> =
        repository.semesters
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attendanceLog: StateFlow<List<com.collegemanager.app.data.AttendanceLog>> =
        repository.attendanceLog
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val holidayDates: StateFlow<Set<String>> = repository.holidayDates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val extraClasses: StateFlow<List<com.collegemanager.app.data.ExtraClassWithSubject>> =
        repository.extraClasses
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val examEvents: StateFlow<List<com.collegemanager.app.data.ExamEvent>> =
        repository.examEvents
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun todaySchedules(): List<ScheduleWithSubject> {
        val today = java.time.LocalDate.now().dayOfWeek.value
        return schedules.value.filter { it.dayOfWeek == today }
            .sortedBy { it.startMinutes }
    }

    fun upcomingToday(): List<ScheduleWithSubject> {
        val nowMinutes = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        val today = java.time.LocalDate.now().dayOfWeek.value
        return schedules.value.filter { it.dayOfWeek == today && it.endMinutes >= nowMinutes }
            .sortedBy { it.startMinutes }
    }

    fun addSubject(name: String, professor: String, credits: Int, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.addSubject(Subject(name = name, professor = professor, credits = credits))
            onDone()
        }
    }

    fun updateSubject(subject: Subject) {
        viewModelScope.launch { repository.updateSubject(subject) }
    }

    fun deleteSubject(id: Long) {
        viewModelScope.launch { repository.deleteSubject(id) }
    }

    fun addSchedule(subjectId: Long, dayOfWeek: Int, startMinutes: Int, endMinutes: Int,
                    room: String = "") {
        viewModelScope.launch {
            repository.addSchedule(
                ClassSchedule(subjectId = subjectId, dayOfWeek = dayOfWeek,
                    startMinutes = startMinutes, endMinutes = endMinutes, room = room)
            )
        }
    }

    fun updateSchedule(id: Long, subjectId: Long, dayOfWeek: Int, startMinutes: Int,
                       endMinutes: Int, room: String = "") {
        viewModelScope.launch {
            repository.updateSchedule(
                ClassSchedule(id = id, subjectId = subjectId, dayOfWeek = dayOfWeek,
                    startMinutes = startMinutes, endMinutes = endMinutes, room = room)
            )
        }
    }

    fun deleteSchedule(id: Long) {
        viewModelScope.launch { repository.deleteSchedule(id) }
    }

    fun saveSemester(record: com.collegemanager.app.data.SemesterRecord) {
        viewModelScope.launch { repository.upsertSemester(record) }
    }

    /** Archives current semester, wipes active data, advances to next. */
    fun finishSemester(sgpa: Double, credits: Int, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val sem = repository.archiveSemester(sgpa, credits)
            onDone(sem)
        }
    }

    fun markAttendance(subjectId: Long, scheduleId: Long, present: Boolean) {
        viewModelScope.launch {
            repository.markAttendance(scheduleId, subjectId, LocalDate.now().toString(), present)
        }
    }

    /** Bulk-mark every class scheduled for today. */
    fun markAllTodayAttendance(present: Boolean) {
        val today = LocalDate.now().dayOfWeek.value
        val date = LocalDate.now().toString()
        val todays = schedules.value.filter { it.dayOfWeek == today }
        viewModelScope.launch {
            todays.forEach { cls ->
                repository.markAttendance(cls.id, cls.subjectId, date, present)
            }
        }
    }

    fun saveMarks(marks: Marks) {
        viewModelScope.launch { repository.saveMarks(marks) }
    }

    fun markClassCancelled(scheduleId: Long, subjectId: Long, date: String = LocalDate.now().toString()) {
        viewModelScope.launch {
            repository.markClassCancelled(scheduleId, subjectId, date)
        }
    }

    /** Restores a previous attendance state after an undo (null = no record). */
    fun undoAttendanceMark(subjectId: Long, scheduleId: Long, date: String, previousStatus: String?) {
        viewModelScope.launch {
            when (previousStatus) {
                null -> repository.clearAttendance(subjectId, date)
                "PRESENT" -> repository.markAttendance(scheduleId, subjectId, date, true)
                "ABSENT" -> repository.markAttendance(scheduleId, subjectId, date, false)
                "CANCELLED" -> repository.markClassCancelled(scheduleId, subjectId, date)
            }
        }
    }

    fun toggleHoliday(date: String) {
        viewModelScope.launch { repository.toggleHoliday(date) }
    }

    fun addExtraClass(subjectId: Long, date: String, startMinutes: Int,
                      endMinutes: Int, room: String, present: Boolean) {
        viewModelScope.launch {
            repository.addExtraClass(
                com.collegemanager.app.data.ExtraClass(
                    subjectId = subjectId, date = date,
                    startMinutes = startMinutes, endMinutes = endMinutes, room = room
                ), present
            )
        }
    }

    fun deleteExtraClass(id: Long) {
        viewModelScope.launch { repository.deleteExtraClass(id) }
    }

    fun addExamEvent(title: String, subjectName: String, dateMillis: Long, type: String) {
        viewModelScope.launch {
            repository.addExamEvent(
                com.collegemanager.app.data.ExamEvent(
                    title = title, subjectName = subjectName,
                    dateMillis = dateMillis, type = type
                )
            )
        }
    }

    fun deleteExamEvent(id: Long) {
        viewModelScope.launch { repository.deleteExamEvent(id) }
    }

    fun updateExamEvent(event: com.collegemanager.app.data.ExamEvent) {
        viewModelScope.launch { repository.addExamEvent(event) }
    }

    fun predict(targetCgpa: Double): Grading.CgpaResult =
        Grading.predict(targetCgpa, subjects.value, marksList.value)

    fun refreshReminders() {
        viewModelScope.launch { repository.rescheduleReminders() }
    }

    suspend fun exportBackup(): String = repository.exportBackup()

    suspend fun importBackup(json: String) = repository.importBackup(json)

    suspend fun wipeAllData() = repository.wipeAllData()

    suspend fun timetableQrPayload(): String = repository.timetableQrPayload()

    fun parseQrPayload(payload: String) = repository.parseQrPayload(payload)

    suspend fun importQrTimetable(qr: com.collegemanager.app.data.AppRepository.QrTimetable, replace: Boolean) =
        repository.importQrTimetable(qr, replace)
}
