package com.collegemanager.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.collegemanager.app.ui.components.LocalScreenHeaderInset
import com.collegemanager.app.ui.components.listBottomClearance
import com.collegemanager.app.ui.components.ThemedProgress
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SafeGreen = Color(0xFF2E7D32)
private val LogDateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

@androidx.compose.runtime.Immutable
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var showSimulator by remember { mutableStateOf(false) }

    val holidayDates by vm.holidayDates.collectAsState()
    // CANCELLED lectures and holiday dates never count toward percentages.
    // Grouping/counting runs on Dispatchers.Default — keeps composition jank-free
    // even with a full semester of attendance rows.
    val agg by produceState<AttendanceAgg?>(null, attendance, holidayDates) {
        value = withContext(Dispatchers.Default) {
            val counted = attendance.filter {
                it.status != "CANCELLED" && it.date !in holidayDates
            }
            val counts = counted.groupBy { it.subjectId }.mapValues { (_, list) ->
                val present = list.count { it.status == "PRESENT" }
                present to list.size
            }
            val presentTotal = counted.count { it.status == "PRESENT" }
            AttendanceAgg(
                counted = counted,
                counts = counts,
                totals = Triple(counted.size, presentTotal, counted.size - presentTotal)
            )
        }
    }
    val countedAttendance = agg?.counted ?: emptyList()
    val attendanceCounts = agg?.counts ?: emptyMap()
    val totals = agg?.totals ?: Triple(0, 0, 0)
    val overallPct = remember(totals) {
        if (totals.first > 0) totals.second * 100.0 / totals.first else null
    }
    // Milestone sparkles: crossing back above the 75% safe threshold.
    var safeSparkle by remember { mutableIntStateOf(0) }
    LaunchedEffect(overallPct) {
        if ((overallPct ?: 0.0) >= 75.0) safeSparkle++
    }

    // Pending attendance for today (consolidated from the old Attendance tab).
    val today = LocalDate.now().toString()
    val todayDow = LocalDate.now().dayOfWeek.value
    val todayAttendance = remember(attendance, today) {
        attendance.filter { it.date == today }
            .associate { it.subjectId to it.status }
    }
    // Optimistic overrides: taps update the UI instantly while Room persists
    // asynchronously; cleared as soon as the real flow emits the write.
    val optimisticMarks = remember { mutableStateMapOf<Long, String>() }
    LaunchedEffect(attendance) { optimisticMarks.clear() }
    val mergedToday = todayAttendance.toMutableMap().apply { putAll(optimisticMarks) }
    val pendingToday = schedules
        .filter { it.dayOfWeek == todayDow }
        .filter { mergedToday[it.subjectId] == null }
        .sortedBy { it.startMinutes }

    ScreenScaffold(
        title = "Stats",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings))
    ) { padding ->
        val headerInset = LocalScreenHeaderInset.current
        val bottomPad = listBottomClearance()
        if (subjects.isEmpty() && attendance.isEmpty()) {
            Box(Modifier.padding(padding).padding(top = headerInset)) {
                EmptyState(
                    title = "No data yet",
                    subtitle = "Add subjects and record attendance to see your stats."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = headerInset + 8.dp,
                    bottom = bottomPad
                ),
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
                                Box {
                                    com.collegemanager.app.ui.components.RollingNumberText(
                                        text = overallPct?.let { "%.1f%%".format(it) } ?: "—",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            overallPct == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                            overallPct >= 75 -> SafeGreen
                                            else -> MaterialTheme.colorScheme.error
                                        }
                                    )
                                    com.collegemanager.app.ui.components.SparkleBurst(
                                        safeSparkle,
                                        Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(start = 26.dp)
                                            .size(40.dp),
                                        color = SafeGreen
                                    )
                                }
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

                // ---- Attendance heatmap (GitHub-style contribution grid) ----
                if (countedAttendance.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        AttendanceHeatmap(countedAttendance)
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
                                    pendingToday.forEach { optimisticMarks[it.subjectId] = "PRESENT" }
                                    vm.markAllTodayAttendance(true)
                                }) { Text("All Present") }
                                TextButton(onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    pendingToday.forEach { optimisticMarks[it.subjectId] = "ABSENT" }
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
                                        optimisticMarks[cls.subjectId] = "PRESENT"
                                        vm.markAttendance(cls.subjectId, cls.id, true)
                                    }) { Text("Present") }
                                    TextButton(onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        optimisticMarks[cls.subjectId] = "ABSENT"
                                        vm.markAttendance(cls.subjectId, cls.id, false)
                                    }) { Text("Absent") }
                                    TextButton(onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        optimisticMarks[cls.subjectId] = "CANCELLED"
                                        vm.markClassCancelled(cls.id, cls.subjectId, today)
                                    }) { Text("Cancelled") }
                                }
                            }
                        }
                    }
                }

                // ---- Bunk simulator ----
                if (attendanceCounts.isNotEmpty() && schedules.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        AppCard(appAnimateItem(), onClick = { showSimulator = true }) {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Bunk Simulator",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "What-if sandbox — skipping classes never touches real data",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "Open",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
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
                                    com.collegemanager.app.ui.components.RollingNumberText(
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
                                        com.collegemanager.app.ui.components.RollingNumberText(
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

    if (showSimulator) {
        BunkSimulatorSheet(
            subjects = subjects,
            schedules = schedules,
            attendanceCounts = attendanceCounts,
            percentages = percentages,
            onDismiss = { showSimulator = false }
        )
    }
}

// ---------- Attendance heatmap ----------

@androidx.compose.runtime.Immutable
private data class AttendanceAgg(
    val counted: List<com.collegemanager.app.data.Attendance>,
    val counts: Map<Long, Pair<Int, Int>>,
    val totals: Triple<Int, Int, Int>
)

@androidx.compose.runtime.Immutable
private data class HeatStats(
    val weeks: List<List<HeatCell>>,
    val streak: Int,
    val mostSkipped: java.time.DayOfWeek?
)

/** Builds the 16-week grid, streak and most-skipped day — pure CPU work. */
private fun buildHeatStats(
    attendance: List<com.collegemanager.app.data.Attendance>,
    today: LocalDate
): HeatStats {
    // Last 16 weeks (Mon-Sun columns), oldest → newest.
    val byDate = attendance.groupBy { it.date }.mapValues { (_, list) ->
        val p = list.count { it.status == "PRESENT" }
        p to list.size
    }
    val startMonday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        .minusWeeks(15)
    val weeks = (0 until 16).map { w ->
        (1..7).map { dow ->
            val d = startMonday.plusWeeks(w.toLong()).plusDays((dow - 1).toLong())
            val counts = byDate[d.toString()]
            HeatCell(
                date = d.takeIf { !it.isAfter(today) },
                present = counts?.first ?: 0,
                total = counts?.second ?: 0
            )
        }
    }

    // Streak: consecutive days (walking back from today) with >= 1 present.
    // Days with no records are neutral; a day with records but 0 present breaks it.
    val byDateRaw = attendance.groupBy { it.date }
    var streak = 0
    var d = today
    while (true) {
        val list = byDateRaw[d.toString()]
        if (list == null) { d = d.minusDays(1); if (d.isBefore(today.minusDays(60))) break; continue }
        if (list.any { it.status == "PRESENT" }) { streak++; d = d.minusDays(1) }
        else break
        if (d.isBefore(today.minusDays(60))) break
    }

    // Most skipped day of week.
    val mostSkipped = attendance.filter { it.status == "ABSENT" }
        .groupBy { LocalDate.parse(it.date).dayOfWeek }
        .maxByOrNull { it.value.size }
        ?.key

    return HeatStats(weeks, streak, mostSkipped)
}

@androidx.compose.runtime.Immutable
private data class HeatCell(
    val date: LocalDate?,
    val present: Int,
    val total: Int
)

@Composable
private fun AttendanceHeatmap(attendance: List<com.collegemanager.app.data.Attendance>) {
    val today = LocalDate.now()
    var selected by remember { mutableStateOf<HeatCell?>(null) }

    // 16-week grid + streak + most-skipped built off the main thread.
    val heatStats by produceState<HeatStats?>(null, attendance) {
        value = withContext(Dispatchers.Default) { buildHeatStats(attendance, today) }
    }
    val weeks = heatStats?.weeks ?: emptyList()
    val streak = heatStats?.streak ?: 0
    val mostSkipped = heatStats?.mostSkipped

    AppCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Attendance Heatmap",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Last 16 weeks • tap a cell for details",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row {
                // Weekday letter labels aligned with each row.
                Column(Modifier.padding(end = 4.dp)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                        Box(
                            Modifier.height(17.dp).width(10.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(
                        weeks.size,
                        key = { "week_$it" },
                        contentType = { "heatmap_week" }
                    ) { w ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            weeks[w].forEach { cell ->
                                val color = when {
                                    cell.date == null -> Color.Transparent
                                    cell.total == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                    cell.present == 0 -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                    else -> SafeGreen.copy(
                                        alpha = (0.25f + 0.75f * (cell.present.toFloat() / cell.total)).coerceIn(0.25f, 1f)
                                    )
                                }
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(color)
                                        .then(
                                            if (cell.date != null && cell.total > 0)
                                                Modifier.clickable {
                                                    selected = cell
                                                }
                                            else Modifier
                                        )
                                )
                            }
                        }
                    }
                }
            }
            selected?.let { cell ->
                Spacer(Modifier.height(8.dp))
                Text(
                    "${cell.date!!.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))} • ${cell.present}/${cell.total} Present",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            // 7-day streak milestone sparkle.
            var streakSparkle by remember { mutableIntStateOf(0) }
            LaunchedEffect(streak) { if (streak == 7) streakSparkle++ }
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) {
                    Column {
                        Text(
                            "Current streak",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        com.collegemanager.app.ui.components.RollingNumberText(
                            "$streak day${if (streak == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    com.collegemanager.app.ui.components.SparkleBurst(
                        streakSparkle,
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(44.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Most skipped",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        mostSkipped?.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()) ?: "—",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ---------- Bunk simulator ----------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BunkSimulatorSheet(
    subjects: List<com.collegemanager.app.data.Subject>,
    schedules: List<com.collegemanager.app.data.ScheduleWithSubject>,
    attendanceCounts: Map<Long, Pair<Int, Int>>,
    percentages: Map<Long, Double>,
    onDismiss: () -> Unit
) {
    // skipN / attendN per subject — purely in-memory simulation state.
    val skip = remember { mutableStateMapOf<Long, Int>() }
    val attend = remember { mutableStateMapOf<Long, Int>() }
    val skippedDays = remember { mutableStateMapOf<Int, Boolean>() }
    val haptics = LocalHapticFeedback.current

    // Upcoming occurrences per (subjectId, dayOfWeek) in the next 14 days.
    val upcomingByDay = remember(schedules) {
        val today = LocalDate.now()
        buildMap<Int, MutableMap<Long, Int>> {
            for (offset in 0..13) {
                val d = today.plusDays(offset.toLong())
                val dow = d.dayOfWeek.value
                schedules.filter { it.dayOfWeek == dow }
                    .groupBy { it.subjectId }
                    .forEach { (sid, list) ->
                        val m = getOrPut(dow) { mutableMapOf() }
                        m[sid] = (m[sid] ?: 0) + list.size
                    }
            }
        }
    }

    fun simulatedPct(subjectId: Long): Double? {
        val (p, t) = attendanceCounts[subjectId] ?: return percentages[subjectId]
        var s = skip[subjectId] ?: 0
        var a = attend[subjectId] ?: 0
        skippedDays.forEach { (dow, on) ->
            if (on) s += upcomingByDay[dow]?.get(subjectId) ?: 0
        }
        val denom = t + s + a
        if (denom <= 0) return null
        return (p + a) * 100.0 / denom
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.fillMaxHeight(0.92f)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Bunk Simulator",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Read-only what-if — real attendance is never changed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    skip.clear(); attend.clear(); skippedDays.clear()
                }) { Text("Reset") }
            }
            Spacer(Modifier.height(12.dp))

            Text("Skip entire days", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { dow ->
                    val on = skippedDays[dow] == true
                    FilterChip(
                        selected = on,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            skippedDays[dow] = !on
                        },
                        label = {
                            Text(
                                java.time.DayOfWeek.of(dow)
                                    .getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault())
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            subjects.filter { attendanceCounts.containsKey(it.id) }.forEach { subject ->
                val before = percentages[subject.id]
                val after = simulatedPct(subject.id)
                val belowTarget = after != null && after < 75.0
                AppCard(Modifier.padding(vertical = 4.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    subject.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${before?.let { "%.1f%%".format(it) } ?: "—"} → " +
                                        (after?.let { "%.1f%%".format(it) } ?: "—"),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (belowTarget) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary
                                )
                            }
                            if (belowTarget) {
                                Text(
                                    "Below 75%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Skip", style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f))
                            Stepper(
                                value = skip[subject.id] ?: 0,
                                onMinus = { skip[subject.id] = ((skip[subject.id] ?: 0) - 1).coerceAtLeast(0) },
                                onPlus = { skip[subject.id] = (skip[subject.id] ?: 0) + 1 }
                            )
                            Spacer(Modifier.width(16.dp))
                            Text("Attend", style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f))
                            Stepper(
                                value = attend[subject.id] ?: 0,
                                onMinus = { attend[subject.id] = ((attend[subject.id] ?: 0) - 1).coerceAtLeast(0) },
                                onPlus = { attend[subject.id] = (attend[subject.id] ?: 0) + 1 }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stepper(value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onMinus() }) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "$value",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(24.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPlus() }) {
            Text("+", style = MaterialTheme.typography.titleLarge)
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
