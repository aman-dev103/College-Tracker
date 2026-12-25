package com.collegemanager.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.collegemanager.app.domain.Grading
import com.collegemanager.app.settings.AppSettings
import com.collegemanager.app.ui.AppViewModel
import com.collegemanager.app.ui.components.AppCard
import com.collegemanager.app.ui.components.appAnimateItem
import com.collegemanager.app.ui.components.EmptyState
import com.collegemanager.app.ui.components.OverflowAction
import com.collegemanager.app.ui.components.ScreenScaffold
import com.collegemanager.app.ui.components.ThemedProgress
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SafeGreen = Color(0xFF2E7D32)
private val LogDateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

private data class Advice(val text: String, val color: Color)

/**
 * Safe-to-bunk math. With P present out of T marked classes, missing X more classes
 * keeps P/(T+X) >= 75%  =>  X <= (4P - 3T)/3.
 * Attending Y brings (P+Y)/(T+Y) >= 75%  =>  Y >= 3T - 4P.
 */
@Composable
private fun attendanceAdvice(pct: Double?, counts: Pair<Int, Int>?): Advice? {
    val (present, total) = counts ?: return null
    if (pct == null || total <= 0) return null
    return if (pct >= 75.0) {
        val safeMiss = ((4 * present - 3 * total) / 3).coerceAtLeast(0)
        if (safeMiss > 0) {
            Advice(
                "Safe to miss: $safeMiss class${if (safeMiss == 1) "" else "es"}",
                SafeGreen
            )
        } else {
            Advice("At the limit — attend your next class", MaterialTheme.colorScheme.error)
        }
    } else {
        val needAttend = (3 * total - 4 * present).coerceAtLeast(0)
        Advice(
            "Need to attend: $needAttend consecutive class${if (needAttend == 1) "" else "es"}",
            MaterialTheme.colorScheme.error
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val subjects by vm.subjects.collectAsState()
    val percentages by vm.attendancePercentages.collectAsState()
    val marksBySubject by vm.marksBySubject.collectAsState()
    val attendance by vm.attendance.collectAsState()
    val log by vm.attendanceLog.collectAsState()
    val schedules by vm.schedules.collectAsState()
    val finalMax by AppSettings.predictorFinalMax.collectAsState()
    val totalMax = Grading.totalMax(finalMax)
    val haptics = LocalHapticFeedback.current

    val holidayDates by vm.holidayDates.collectAsState()
    // CANCELLED lectures and holiday dates never count toward percentages.
    val countedAttendance = remember(attendance, holidayDates) {
        attendance.filter { it.status != "CANCELLED" && it.date !in holidayDates }
    }
    val attendanceCounts = remember(countedAttendance) {
        countedAttendance.groupBy { it.subjectId }.mapValues { (_, list) ->
            val present = list.count { it.status == "PRESENT" }
            present to list.size
        }
    }
    val totals = remember(countedAttendance) {
        val present = countedAttendance.count { it.status == "PRESENT" }
        val total = countedAttendance.size
        Triple(total, present, total - present)
    }
    val overallPct = remember(totals) {
        if (totals.first > 0) totals.second * 100.0 / totals.first else null
    }

    // Pending attendance for today (consolidated from the old Attendance tab).
    val today = LocalDate.now().toString()
    val todayDow = LocalDate.now().dayOfWeek.value
    val todayAttendance = remember(attendance, today) {
        attendance.filter { it.date == today }
            .associate { it.subjectId to it.status }
    }
    val pendingToday = remember(schedules, todayAttendance, todayDow) {
        schedules
            .filter { it.dayOfWeek == todayDow }
            .filter { todayAttendance[it.subjectId] == null }
            .sortedBy { it.startMinutes }
    }

    ScreenScaffold(
        title = "Stats",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings))
    ) { padding ->
        if (subjects.isEmpty() && attendance.isEmpty()) {
            Box(Modifier.padding(padding)) {
                EmptyState(
                    title = "No data yet",
                    subtitle = "Add subjects and record attendance to see your stats."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // ---- Semester overview ----
                item {
                    Text(
                        "Semester Overview",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    AppCard(appAnimateItem()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatCell("Held", "${totals.first}", Modifier.weight(1f))
                                StatCell("Attended", "${totals.second}", Modifier.weight(1f))
                                StatCell("Missed", "${totals.third}", Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Overall attendance",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    overallPct?.let { "%.1f%%".format(it) } ?: "—",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        overallPct == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                        overallPct >= 75 -> SafeGreen
                                        else -> MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            ThemedProgress(
                                progress = { ((overallPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = when {
                                    overallPct == null -> MaterialTheme.colorScheme.surfaceVariant
                                    overallPct >= 75 -> SafeGreen
                                    else -> MaterialTheme.colorScheme.error
                                },
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // ---- Mark attendance (moved from the old Attendance tab) ----
                if (schedules.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Mark Attendance",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            if (pendingToday.isNotEmpty()) {
                                TextButton(onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.markAllTodayAttendance(true)
                                }) { Text("All Present") }
                                TextButton(onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.markAllTodayAttendance(false)
                                }) { Text("All Absent") }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (pendingToday.isEmpty()) {
                        item {
                            Text(
                                if (schedules.any { it.dayOfWeek == todayDow })
                                    "All of today's classes are marked."
                                else "No classes scheduled today.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(pendingToday, key = { "pend_${it.id}" }) { cls ->
                            AppCard(appAnimateItem()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            cls.subjectName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "%d:%02d – %d:%02d".format(
                                                cls.startMinutes / 60, cls.startMinutes % 60,
                                                cls.endMinutes / 60, cls.endMinutes % 60
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.markAttendance(cls.subjectId, cls.id, true)
                                    }) { Text("Present") }
                                    TextButton(onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.markAttendance(cls.subjectId, cls.id, false)
                                    }) { Text("Absent") }
                                    TextButton(onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.markClassCancelled(cls.id, cls.subjectId, today)
                                    }) { Text("Cancelled") }
                                }
                            }
                        }
                    }
                }

                // ---- Bunk calculator ----
                if (attendanceCounts.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Bunk Calculator",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "How many classes you can skip or must attend to stay ≥ 75%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    items(subjects.filter { attendanceCounts.containsKey(it.id) },
                        key = { "bunk_${it.id}" }) { subject ->
                        val advice = attendanceAdvice(
                            percentages[subject.id], attendanceCounts[subject.id]
                        ) ?: return@items
                        AppCard(appAnimateItem()) {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        subject.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "%.1f%% attendance".format(percentages[subject.id] ?: 0.0),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    advice.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = advice.color
                                )
                            }
                        }
                    }
                }

                // ---- Subject breakdown ----
                if (subjects.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Subject Breakdown",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    items(subjects, key = { "subj_${it.id}" }) { subject ->
                        val pct = percentages[subject.id]
                        val marks = marksBySubject[subject.id]
                        val attColor = when {
                            pct == null -> MaterialTheme.colorScheme.surfaceVariant
                            pct >= 75 -> SafeGreen
                            else -> MaterialTheme.colorScheme.error
                        }
                        AppCard(appAnimateItem()) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            subject.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            buildString {
                                                append("${subject.credits} credits")
                                                if (subject.professor.isNotBlank()) {
                                                    append(" • ${subject.professor}")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (pct != null) {
                                        Text(
                                            "%.0f%%".format(pct),
                                            color = attColor,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                ThemedProgress(
                                    progress = { ((pct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                                    color = attColor,
                                    trackColor = attColor.copy(alpha = 0.15f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        when {
                                            pct == null -> "No attendance recorded"
                                            pct >= 75 -> "Attendance healthy"
                                            else -> "Attendance at risk"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (marks != null && Grading.hasAnyMarks(marks)) {
                                        val direct = Grading.directPercentage(marks)
                                        if (direct != null) {
                                            Text(
                                                "Marks: ${marks.directTotal}/100 (${Grading.gradeLabel(direct)})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                        val earned = Grading.nonFinalTotal(marks) +
                                            (if (marks.finalExam >= 0) marks.finalExam else 0)
                                        Text(
                                            "Marks: $earned/$totalMax (${Grading.gradeLabel(earned * 100.0 / totalMax)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        }
                                    } else {
                                        Text(
                                            "No marks yet",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                attendanceAdvice(pct, attendanceCounts[subject.id])?.let { advice ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        advice.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = advice.color
                                    )
                                }
                            }
                        }
                    }
                }

                // ---- History log ----
                item {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Attendance History",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (log.isEmpty()) {
                    item {
                        Text(
                            "No attendance records yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(log.take(100), key = { "log_${it.id}" }) { entry ->
                        val present = entry.status == "PRESENT"
                        val color = when (entry.status) {
                            "CANCELLED" -> MaterialTheme.colorScheme.onSurfaceVariant
                            "PRESENT" -> SafeGreen
                            else -> MaterialTheme.colorScheme.error
                        }
                        AppCard(appAnimateItem()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        entry.subjectName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        runCatching {
                                            LocalDate.parse(entry.date)
                                                .format(LogDateFmt)
                                        }.getOrDefault(entry.date),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val (chipText, chipColor) = when (entry.status) {
                                    "CANCELLED" -> "Cancelled" to MaterialTheme.colorScheme.onSurfaceVariant
                                    "PRESENT" -> "Present" to SafeGreen
                                    else -> "Absent" to MaterialTheme.colorScheme.error
                                }
                                AssistChip(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    },
                                    label = {
                                        Text(
                                            chipText,
                                            color = chipColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = color.copy(alpha = 0.12f),
                                        labelColor = color
                                    ),
                                    border = null
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
