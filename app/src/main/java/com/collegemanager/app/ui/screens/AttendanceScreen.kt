package com.collegemanager.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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

private val SafeGreen = Color(0xFF2E7D32)

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun AttendanceScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val subjects by vm.subjects.collectAsState()
    val percentages by vm.attendancePercentages.collectAsState()
    val schedules by vm.schedules.collectAsState()
    val attendance by vm.attendance.collectAsState()
    val today = LocalDate.now().toString()

    val todayAttendance = remember(attendance, today) {
        attendance.filter { it.date == today }
            .associate { it.subjectId to it.status }
    }
    val todayDow = LocalDate.now().dayOfWeek.value
    val haptics = LocalHapticFeedback.current
    // Pending only: classes without an attendance record for today disappear
    // the moment Present/Absent is written — from the app OR a notification.
    val todaysClasses = remember(schedules, todayAttendance, todayDow) {
        schedules
            .filter { it.dayOfWeek == todayDow }
            .filter { todayAttendance[it.subjectId] == null }
            .sortedBy { it.startMinutes }
    }

    ScreenScaffold(
        title = "Attendance",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings))
    ) { padding ->
        val headerInset = LocalScreenHeaderInset.current
        val bottomPad = listBottomClearance()
        if (subjects.isEmpty()) {
            Box(Modifier.padding(padding).padding(top = headerInset)) {
                EmptyState(
                    title = "No subjects yet",
                    subtitle = "Add subjects and classes from the Schedule tab to track attendance."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize().imeNestedScroll(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = headerInset + 8.dp,
                    bottom = bottomPad
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        "Attendance Overview",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Green ≥ 75% • Red < 75%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }

                items(subjects, key = { "att_${it.id}" }) { subject ->
                    val pct = percentages[subject.id]
                    val color = when {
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
                                        if (pct != null) "%.1f%% attendance".format(pct)
                                        else "No attendance recorded",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (pct != null) {
                                    Text(
                                        "%.0f%%".format(pct),
                                        color = color,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            ThemedProgress(
                                progress = { ((pct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = color,
                                trackColor = color.copy(alpha = 0.15f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (todaysClasses.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Today's classes",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.markAllTodayAttendance(true)
                            }) { Text("All Present") }
                            TextButton(onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.markAllTodayAttendance(false)
                            }) { Text("All Absent") }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    items(todaysClasses, key = { "today_${it.id}" }) { cls ->
                        val status = todayAttendance[cls.subjectId]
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
                                    Text(
                                        when (status) {
                                            "PRESENT" -> "Marked Present"
                                            "ABSENT" -> "Marked Absent"
                                            else -> "Not marked yet"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (status) {
                                            "PRESENT" -> SafeGreen
                                            "ABSENT" -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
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
                            }
                        }
                    }
                }
            }
        }
    }
}
