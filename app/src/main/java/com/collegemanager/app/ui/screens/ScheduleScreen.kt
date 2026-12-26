package com.collegemanager.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collegemanager.app.data.AppRepository
import com.collegemanager.app.data.ClassSchedule
import com.collegemanager.app.data.ScheduleWithSubject
import com.collegemanager.app.data.Subject
import com.collegemanager.app.ui.AppViewModel
import com.collegemanager.app.settings.AppSettings
import com.collegemanager.app.ui.components.AppCard
import com.collegemanager.app.ui.components.CustomizationSheet
import com.collegemanager.app.ui.components.googleFontFamily
import com.collegemanager.app.ui.components.appAnimateItem
import com.collegemanager.app.ui.components.EmptyState
import com.collegemanager.app.ui.components.ItemOverflowMenu
import com.collegemanager.app.ui.components.OverflowAction
import com.collegemanager.app.ui.components.ScreenScaffold
import com.collegemanager.app.ui.components.LocalScreenHeaderInset
import com.collegemanager.app.ui.components.listBottomClearance
import com.collegemanager.app.ui.theme.LocalCyber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private fun fmt(min: Int, h24: Boolean = false): String {
    val h = min / 60
    val m = min % 60
    return if (h24) "%d:%02d".format(h, m)
    else {
        val h12 = if (h % 12 == 0) 12 else h % 12
        "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
    }
}
private fun dayName(dow: Int) =
    DayOfWeek.of(dow).getDisplayName(TextStyle.FULL, Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val schedules by vm.schedules.collectAsState()
    val subjects by vm.subjects.collectAsState()
    var selectedDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }

    var fabMenu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val time24 by AppSettings.timeFormat24h.collectAsState()
    val firstDay by AppSettings.firstDayOfWeek.collectAsState()
    val festivalOn by AppSettings.festivalGreetings.collectAsState()
    val confirmDelete by AppSettings.confirmBeforeDelete.collectAsState()
    val greeting = if (festivalOn)
        com.collegemanager.app.domain.GreetingProvider.greetingFor()
    else com.collegemanager.app.domain.GreetingProvider.timeGreeting()
    val dayOrder = if (firstDay == 7) listOf(7, 1, 2, 3, 4, 5, 6) else (1..7).toList()
    var pendingDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    fun requestDelete(label: String, action: () -> Unit) {
        if (confirmDelete) pendingDelete = label to action else action()
    }
    val todayLabel = LocalDate.now()
        .format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
    var editingSubject by remember { mutableStateOf<Subject?>(null) }
    var showSubjectDialog by remember { mutableStateOf(false) }
    var editingClass by remember { mutableStateOf<ScheduleWithSubject?>(null) }
    var showClassDialog by remember { mutableStateOf(false) }
    var customizingClass by remember { mutableStateOf<ScheduleWithSubject?>(null) }
    val itemStyles by AppSettings.itemStyles.collectAsState()
    val attPct by vm.attendancePercentages.collectAsState()
    val holidayDates by vm.holidayDates.collectAsState()
    val extraClasses by vm.extraClasses.collectAsState()
    val examEvents by vm.examEvents.collectAsState()

    // The day strip selects a day-of-week inside a selectable Mon-Sun week;
    // resolve it to a concrete date so holidays/extras/exams map to real dates.
    // The month drawer can shift selectedWeekMonday to glance at other weeks.
    val todayDate = LocalDate.now()
    var selectedWeekMonday by remember {
        mutableStateOf(
            todayDate.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        )
    }
    val weekMonday = selectedWeekMonday
    val selectedDate = weekMonday.plusDays((selectedDay - 1).toLong())
    val selectedDateStr = selectedDate.toString()
    val isHoliday = selectedDateStr in holidayDates
    // Hoisted out of the LazyColumn content lambda — recomputed only when the
    // underlying data or selected day changes, not on every recomposition.
    val dayClasses = remember(schedules, selectedDay) {
        schedules.filter { it.dayOfWeek == selectedDay }.sortedBy { it.startMinutes }
    }
    val dayExtras = remember(extraClasses, selectedDateStr) {
        extraClasses.filter { it.date == selectedDateStr }.sortedBy { it.startMinutes }
    }
    // Dates that have an exam/viva/assignment — drives the amber activity dot
    // in the day strip and the month drawer.
    val examDates = remember(examEvents) {
        examEvents.map {
            LocalDate.ofInstant(
                java.time.Instant.ofEpochMilli(it.dateMillis),
                java.time.ZoneId.systemDefault()
            )
        }.toSet()
    }

    // ---- Attendance (status pills + swipe-to-mark + month-drawer dots) ----
    val attendance by vm.attendance.collectAsState()
    val attendanceDates = remember(attendance) { attendance.map { it.date }.toSet() }
    val extraDates = remember(extraClasses) { extraClasses.map { it.date }.toSet() }
    // Optimistic overrides for swipe-to-mark; cleared when Room emits.
    val optimisticAtt = remember { mutableStateMapOf<Long, String>() }
    LaunchedEffect(attendance) { optimisticAtt.clear() }
    val todayStr = todayDate.toString()
    fun attStatusFor(subjectId: Long, date: String): String? =
        (if (date == todayStr) optimisticAtt[subjectId] else null)
            ?: attendance.firstOrNull { it.subjectId == subjectId && it.date == date }?.status

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var monthDrawerOpen by remember { mutableStateOf(false) }
    var drawerMonth by remember { mutableStateOf(java.time.YearMonth.from(todayDate)) }

    fun onSwipeMark(cls: ScheduleWithSubject, present: Boolean) {
        val prev = attendance.firstOrNull {
            it.subjectId == cls.subjectId && it.date == todayStr
        }?.status
        optimisticAtt[cls.subjectId] = if (present) "PRESENT" else "ABSENT"
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        vm.markAttendance(cls.subjectId, cls.id, present)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                "Marked ${if (present) "Present" else "Absent"}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                vm.undoAttendanceMark(cls.subjectId, cls.id, todayStr, prev)
            }
        }
    }

    var showExtraSheet by remember { mutableStateOf(false) }
    var showExamSheet by remember { mutableStateOf(false) }
    var editingExam by remember {
        mutableStateOf<com.collegemanager.app.data.ExamEvent?>(null)
    }
    var showQrSheet by remember { mutableStateOf(false) }
    var pendingDeleteExtra by remember { mutableStateOf<com.collegemanager.app.data.ExtraClassWithSubject?>(null) }
    // Per-day entrance state is created inside itemsIndexed (keyed by
    // selectedDay) so every day switch replays the stagger cascade.

    ScreenScaffold(
        title = "Schedule",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings)),
        floatingActionButton = {
            Box {
                FloatingActionButton(
                    onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    fabMenu = true
                },
                    modifier = if (LocalCyber.current) Modifier.shadow(
                        elevation = 12.dp, spotColor = Color.Cyan
                    ) else Modifier
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add")
                }
                com.collegemanager.app.ui.components.ThemedDropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Add Subject") },
                        onClick = {
                            fabMenu = false
                            editingSubject = null
                            showSubjectDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add Class") },
                        onClick = {
                            fabMenu = false
                            editingClass = null
                            showClassDialog = true
                        },
                        enabled = subjects.isNotEmpty()
                    )
                    DropdownMenuItem(
                        text = { Text("Add Extra Class") },
                        onClick = {
                            fabMenu = false
                            showExtraSheet = true
                        },
                        enabled = subjects.isNotEmpty()
                    )
                    DropdownMenuItem(
                        text = { Text("Timetable QR") },
                        onClick = {
                            fabMenu = false
                            showQrSheet = true
                        }
                    )
                }
            }
        }
    ) { padding ->
        val headerInset = LocalScreenHeaderInset.current
        val bottomPad = listBottomClearance()
        Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = headerInset + 8.dp,
                bottom = bottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Two-line day+date picker with activity dots — no boxes, spring selection.
            // Lives inside the list so it scrolls away under the header.
            item {
            // Cyber gets the signature neon gradient border — crisp, no outer glow;
            // other themes keep a clean hairline.
            val cyberStrip = LocalCyber.current
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = if (cyberStrip) null else BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (cyberStrip) Modifier.border(
                            1.3.dp,
                            com.collegemanager.app.ui.theme.CyberBorderBrush,
                            RoundedCornerShape(18.dp)
                        ) else Modifier
                    )
            ) {
                Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    dayOrder.forEach { dow ->
                        val isSel = selectedDay == dow
                        val isToday = dow == todayDate.dayOfWeek.value
                        val cellDate = weekMonday.plusDays((dow - 1).toLong())
                        val cellDateStr = cellDate.toString()
                        val hasClass = schedules.any { it.dayOfWeek == dow } ||
                            extraClasses.any { it.date == cellDateStr }
                        val hasExam = cellDate in examDates
                        val cyber = LocalCyber.current
                        val accent = if (cyber) Color(0xFF00E5FF)
                            else MaterialTheme.colorScheme.primary
                        val fill by androidx.compose.animation.animateColorAsState(
                            targetValue = when {
                                isSel -> accent.copy(alpha = if (cyber) 0.22f else 0.16f)
                                isToday -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                else -> Color.Transparent
                            },
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy
                            ),
                            label = "dayFill"
                        )
                        val borderColor by androidx.compose.animation.animateColorAsState(
                            targetValue = when {
                                isSel -> accent
                                isToday -> MaterialTheme.colorScheme.outlineVariant
                                else -> Color.Transparent
                            },
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy
                            ),
                            label = "dayBorder"
                        )
                        val dayScale by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (isSel) 1.07f else 1f,
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy
                            ),
                            label = "dayScale"
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(fill)
                                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                                .clickable {
                                    if (selectedDay != dow) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    selectedDay = dow
                                }
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                .graphicsLayer { scaleX = dayScale; scaleY = dayScale },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    DayOfWeek.of(dow)
                                        .getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                        .uppercase(),
                                    color = if (isSel) accent
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.5.sp,
                                    maxLines = 1
                                )
                                Text(
                                    cellDate.dayOfMonth.toString(),
                                    color = if (isSel) accent
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                    fontWeight = if (isSel) FontWeight.ExtraBold
                                    else FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1
                                )
                                if (isSel && isToday) {
                                    Text(
                                        "TODAY",
                                        color = accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.sp,
                                        letterSpacing = 0.5.sp,
                                        maxLines = 1
                                    )
                                }
                                // Activity dots: cyan = class, amber = exam.
                                Box(
                                    Modifier.height(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (hasClass) {
                                            Box(
                                                Modifier
                                                    .size(4.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(accent)
                                            )
                                        }
                                        if (hasExam) {
                                            Box(
                                                Modifier
                                                    .size(4.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(Color(0xFFF59E0B))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            // ---- Quick-peek month drawer (animated expand/collapse) ----
            item {
                AnimatedVisibility(
                    visible = monthDrawerOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    MonthCalendar(
                        month = drawerMonth,
                        today = todayDate,
                        selectedDate = selectedDate,
                        hasActivity = { d ->
                            d.toString() in attendanceDates || d.toString() in extraDates
                        },
                        hasExam = { it in examDates },
                        onPrevMonth = { drawerMonth = drawerMonth.minusMonths(1) },
                        onNextMonth = { drawerMonth = drawerMonth.plusMonths(1) },
                        onToday = {
                            selectedWeekMonday = todayDate.with(
                                java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
                            )
                            selectedDay = todayDate.dayOfWeek.value
                            monthDrawerOpen = false
                        },
                        onPick = { d ->
                            selectedWeekMonday = d.with(
                                java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
                            )
                            selectedDay = d.dayOfWeek.value
                            monthDrawerOpen = false
                        }
                    )
                }
            }

            if (subjects.isEmpty() && schedules.isEmpty()) {
                item {
                    EmptyState(
                        title = "No subjects yet",
                        subtitle = "Tap the + button to add your first subject and build your timetable."
                    )
                }
            } else {
                item {
                        // Ambient time-of-day glow drawn on the whole header
                        // column (not the Text) — radius stays smaller than the
                        // distance to every edge so it fades to transparent
                        // before any boundary: zero hard rectangular edges.
                        val hour = LocalTime.now().hour
                        val glowColor = when (hour) {
                            in 5..11 -> Color(0xFFFFB066)   // warm amber morning
                            in 12..17 -> Color(0xFF38BDF8)  // crisp cyan afternoon
                            else -> Color(0xFF8B5CF6)      // deep indigo/violet night
                        }
                        Column(
                            Modifier
                                .padding(vertical = 4.dp)
                                .drawBehind {
                                    // radius < distance to nearest edge (0.35h)
                                    // ⇒ every edge samples fully-transparent stop.
                                    drawRect(
                                        brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                            colors = listOf(
                                                glowColor.copy(alpha = 0.15f),
                                                Color.Transparent
                                            ),
                                            center = androidx.compose.ui.geometry.Offset(
                                                size.width * 0.5f, size.height * 0.35f
                                            ),
                                            radius = size.height * 0.33f
                                        )
                                    )
                                }
                        ) {
                            Text(
                                greeting,
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    shadow = if (LocalCyber.current) androidx.compose.ui.graphics.Shadow(
                                        color = Color(0xFFE0115F), blurRadius = 15f
                                    ) else null,
                                    brush = when (LocalTime.now().hour) {
                                        in 5..11 -> androidx.compose.ui.graphics.Brush.linearGradient(
                                            listOf(Color(0xFFFF7E5F), Color(0xFFFEB47B))
                                        )
                                        in 12..17 -> androidx.compose.ui.graphics.Brush.linearGradient(
                                            listOf(Color(0xFF00C9FF), Color(0xFF92FE9D))
                                        )
                                        else -> androidx.compose.ui.graphics.Brush.linearGradient(
                                            listOf(Color(0xFFE0115F), Color(0xFF8A2387))
                                        )
                                    }
                                )
                            )
                            // Accent-tinted, softly glowing date subheader that
                            // doubles as the month-drawer toggle.
                            val accent = if (LocalCyber.current) Color(0xFF80F5FF)
                                else MaterialTheme.colorScheme.primary
                            val isDarkBg = MaterialTheme.colorScheme.background
                                .luminance() < 0.5f
                            val chevronRot by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = if (monthDrawerOpen) 180f else 0f,
                                animationSpec = androidx.compose.animation.core.spring(
                                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy
                                ),
                                label = "monthChevron"
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        monthDrawerOpen = !monthDrawerOpen
                                    }
                            ) {
                                Text(
                                    todayLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                        shadow = if (isDarkBg || LocalCyber.current)
                                            androidx.compose.ui.graphics.Shadow(
                                                color = accent.copy(alpha = 0.55f),
                                                offset = androidx.compose.ui.geometry.Offset.Zero,
                                                blurRadius = 12f
                                            )
                                        else null
                                    ),
                                    color = accent
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = if (monthDrawerOpen) "Hide month" else "Show month",
                                    tint = accent,
                                    modifier = Modifier
                                        .padding(start = 2.dp)
                                        .graphicsLayer { rotationZ = chevronRot }
                                )
                            }
                        }
                    }
                    // ---- Exam / Viva countdown strip ----
                    item {
                        val upcoming = examEvents
                            .filter { it.dateMillis >= todayDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
                            .sortedBy { it.dateMillis }
                            .take(8)
                        if (upcoming.isNotEmpty() || true) {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Upcoming",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                AssistChip(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showExamSheet = true
                                    },
                                    label = { Text("+ Add", fontWeight = FontWeight.Bold) }
                                )
                            }
                            if (upcoming.isEmpty()) {
                                Text(
                                    "No exams scheduled — tap + to add one.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(upcoming, key = { "exam_${it.id}" }) { ev ->
                                        val daysLeft = java.time.LocalDate.ofInstant(
                                            java.time.Instant.ofEpochMilli(ev.dateMillis),
                                            java.time.ZoneId.systemDefault()
                                        ).toEpochDay() - todayDate.toEpochDay()
                                        val countdown = when {
                                            daysLeft <= 0 -> "Today"
                                            daysLeft == 1L -> "Tomorrow"
                                            else -> "${daysLeft}d left"
                                        }
                                        val accent = when {
                                            daysLeft < 2 -> MaterialTheme.colorScheme.error
                                            daysLeft < 5 -> Color(0xFFD97706)
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                        AppCard(
                                            modifier = Modifier.width(150.dp).clickable {
                                                editingExam = ev
                                                showExamSheet = true
                                            }
                                        ) {
                                            Column(Modifier.padding(10.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        ev.title,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Icon(
                                                        Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete event",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable {
                                                                requestDelete("\"${ev.title}\"") {
                                                                    vm.deleteExamEvent(ev.id)
                                                                }
                                                            }
                                                    )
                                                }
                                                if (ev.subjectName.isNotBlank()) {
                                                    Text(
                                                        ev.subjectName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1
                                                    )
                                                }
                                                Text(
                                                    "${ev.type.lowercase().replaceFirstChar { it.uppercase() }} • $countdown",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            "Subjects",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(subjects, key = { "sub_${it.id}" }) { subject ->
                        AppCard(appAnimateItem()) {
                            Row(
                                Modifier.fillMaxWidth().padding(
                                    start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        subject.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${subject.professor.ifBlank { "—" }}  •  ${subject.credits} credits",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ItemOverflowMenu(
                                    listOf(
                                        OverflowAction("Edit") {
                                            editingSubject = subject
                                            showSubjectDialog = true
                                        },
                                        OverflowAction("Delete") {
                                            requestDelete("this subject") { vm.deleteSubject(subject.id) }
                                        }
                                    )
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Classes — ${dayName(selectedDay)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            // One-tap holiday toggle for the resolved date.
                            AssistChip(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.toggleHoliday(selectedDateStr)
                                },
                                label = {
                                    Text(
                                        if (isHoliday) "Holiday ✓" else "Mark Holiday",
                                        color = if (isHoliday) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (isHoliday)
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = Color.Unspecified
                                ),
                                border = if (isHoliday) null else
                                    androidx.compose.foundation.BorderStroke(
                                        1.dp, MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                        }
                    }
                    if (dayClasses.isEmpty() && dayExtras.isEmpty()) {
                        item {
                            Text(
                                if (isHoliday) "Holiday — no classes."
                                else "No classes on this day.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        itemsIndexed(dayClasses, key = { _, s -> "cls_${s.id}" }) { index, s ->
                            // Fast day-switch cascade: replay per selectedDay with
                            // 25ms/item stagger, 12dp upward slide + fade.
                            val dayEntrance = remember(selectedDay) {
                                MutableTransitionState(false).apply { targetState = true }
                            }
                            // Staggered drop-in: 50ms per row.
                            AnimatedVisibility(
                                visibleState = dayEntrance,
                                enter = fadeIn(tween(180, delayMillis = index * 25)) +
                                    slideInVertically(
                                        initialOffsetY = { with(density) { 12.dp.roundToPx() } },
                                        animationSpec = tween(220, delayMillis = index * 25)
                                    )
                            ) {
                            val style = itemStyles["cls_${s.id}"]
                            // Academic-status glow border.
                            val pct = attPct[s.subjectId] ?: -1.0
                            val statusBorder = when {
                                pct < 0 -> null
                                pct >= 85.0 -> Color(0x6600FF00)
                                pct >= 75.0 -> Color(0x66FFFF00)
                                else -> Color(0x88FF0000)
                            }
                            // Swipe-to-mark is only meaningful for today's lecture —
                            // attendance records are keyed by (subject, today's date).
                            val canSwipeMark = selectedDate == todayDate
                            val attStatus = attStatusFor(s.subjectId, selectedDateStr)
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    if (canSwipeMark) {
                                        when (value) {
                                            SwipeToDismissBoxValue.StartToEnd -> onSwipeMark(s, true)
                                            SwipeToDismissBoxValue.EndToStart -> onSwipeMark(s, false)
                                            SwipeToDismissBoxValue.Settled -> {}
                                        }
                                    }
                                    // Always snap back — the card stays in the list.
                                    false
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = canSwipeMark,
                                enableDismissFromEndToStart = canSwipeMark,
                                gesturesEnabled = canSwipeMark,
                                backgroundContent = {
                                    Row(Modifier.fillMaxSize()) {
                                        Box(
                                            Modifier.weight(1f).fillMaxHeight()
                                                .background(Color(0xFF16A34A).copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Icon(
                                                Icons.Rounded.Check, contentDescription = null,
                                                tint = Color(0xFF4ADE80),
                                                modifier = Modifier.padding(start = 20.dp).size(22.dp)
                                            )
                                        }
                                        Box(
                                            Modifier.weight(1f).fillMaxHeight()
                                                .background(Color(0xFFDC2626).copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close, contentDescription = null,
                                                tint = Color(0xFFF87171),
                                                modifier = Modifier.padding(end = 20.dp).size(22.dp)
                                            )
                                        }
                                    }
                                }
                            ) {
                            AppCard(
                                appAnimateItem().fillMaxWidth().then(
                                    if (statusBorder != null)
                                        Modifier.border(
                                            0.5.dp, statusBorder,
                                            RoundedCornerShape(20.dp)
                                        )
                                    else Modifier
                                ).graphicsLayer { alpha = if (isHoliday) 0.45f else 1f },
                                onLongClick = { customizingClass = s }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(
                                        start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                s.subjectName,
                                                style = MaterialTheme.typography.titleMedium,
                                            fontWeight = when (style?.fontStyle) {
                                                2 -> FontWeight.Bold
                                                else -> FontWeight.SemiBold
                                            },
                                            fontStyle = if (style?.fontStyle == 1)
                                                androidx.compose.ui.text.font.FontStyle.Italic
                                            else androidx.compose.ui.text.font.FontStyle.Normal,
                                            fontFamily = style?.fontName
                                                ?.takeIf { it.isNotEmpty() }
                                                ?.let { googleFontFamily(it) },
                                            color = if (style?.colorArgb != null && style.colorArgb != 0)
                                                androidx.compose.ui.graphics.Color(style.colorArgb)
                                            else Color.Unspecified,
                                            textDecoration = if (style?.underline == true)
                                                androidx.compose.ui.text.style.TextDecoration.Underline
                                            else androidx.compose.ui.text.style.TextDecoration.None
                                            )
                                            if (isHoliday) {
                                                Text(
                                                    "Holiday",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                                                        )
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "${fmt(s.startMinutes, time24)} – ${fmt(s.endMinutes, time24)}" +
                                                    if (s.room.isNotBlank()) " • ${s.room}" else "",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.weight(1f))
                                            AttendanceStatusPill(attStatus)
                                        }
                                    }
                                    ItemOverflowMenu(
                                        buildList {
                                            add(OverflowAction("Edit") {
                                                editingClass = s
                                                showClassDialog = true
                                            })
                                            // Cancelled only makes sense for today's lecture.
                                            if (selectedDay == todayDate.dayOfWeek.value) {
                                                add(OverflowAction("Mark Cancelled") {
                                                    vm.markClassCancelled(
                                                        s.id, s.subjectId, todayDate.toString()
                                                    )
                                                })
                                            }
                                            add(OverflowAction("Delete") {
                                                requestDelete("this class") { vm.deleteSchedule(s.id) }
                                            })
                                        }
                                    )
                                }
                            }
                            }
                            }
                        }
                        // One-off extra / makeup classes logged for this date.
                        items(dayExtras, key = { "xtra_${it.id}" }) { e ->
                            AppCard(appAnimateItem()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(
                                        start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                e.subjectName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "Extra",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "${fmt(e.startMinutes, time24)} – ${fmt(e.endMinutes, time24)} • ${e.date}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (e.room.isNotBlank()) {
                                                Text(
                                                    e.room,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                        )
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    ItemOverflowMenu(
                                        listOf(
                                            OverflowAction("Delete") {
                                                pendingDeleteExtra = e
                                            }
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 88.dp)
        )
        }
    }

    if (showSubjectDialog) {
        SubjectDialog(
            existing = editingSubject,
            onDismiss = { showSubjectDialog = false; editingSubject = null },
            onConfirm = { subject ->
                if (subject.id == 0L) vm.addSubject(subject.name, subject.professor, subject.credits)
                else vm.updateSubject(subject)
                showSubjectDialog = false
                editingSubject = null
            }
        )
    }
    customizingClass?.let { s ->
        CustomizationSheet(
            title = s.subjectName,
            initial = itemStyles["cls_${s.id}"] ?: AppSettings.ItemStyle(),
            onSave = { AppSettings.setItemStyle("cls_${s.id}", it) },
            onDismiss = { customizingClass = null }
        )
    }

    if (showClassDialog) {
        ClassDialog(
            subjects = subjects,
            existing = editingClass,
            onDismiss = { showClassDialog = false; editingClass = null },
            onAddSubject = {
                showClassDialog = false
                editingSubject = null
                showSubjectDialog = true
            },
            onConfirm = { cls ->
                if (cls.id == 0L) {
                    vm.addSchedule(cls.subjectId, cls.dayOfWeek, cls.startMinutes,
                        cls.endMinutes, cls.room)
                } else {
                    vm.updateSchedule(cls.id, cls.subjectId, cls.dayOfWeek,
                        cls.startMinutes, cls.endMinutes, cls.room)
                }
                showClassDialog = false
                editingClass = null
            }
        )
    }

    // Extra / makeup class sheet.
    if (showExtraSheet) {
        ExtraClassSheet(
            subjects = subjects,
            defaultDate = selectedDate,
            onDismiss = { showExtraSheet = false },
            onConfirm = { subjectId, date, startMin, endMin, room, present ->
                vm.addExtraClass(subjectId, date.toString(), startMin, endMin, room, present)
                showExtraSheet = false
            }
        )
    }

    // Offline QR timetable sharing sheet.
    if (showQrSheet) {
        TimetableQrSheet(
            vm = vm,
            onDismiss = { showQrSheet = false },
            // Fresh installs have nothing to share — land them on Import so they
            // can scan a friend's timetable immediately.
            startOnImport = subjects.isEmpty()
        )
    }

    // Exam / viva / assignment countdown sheet (add or edit).
    if (showExamSheet) {
        ExamEventSheet(
            subjects = subjects,
            existingEvents = examEvents,
            editing = editingExam,
            onDismiss = {
                showExamSheet = false
                editingExam = null
            },
            onConfirm = { title, subjectName, date, type ->
                val millis = date.atStartOfDay(java.time.ZoneId.systemDefault())
                    .toInstant().toEpochMilli()
                val ev = editingExam
                if (ev != null) {
                    vm.updateExamEvent(
                        ev.copy(title = title, subjectName = subjectName,
                            dateMillis = millis, type = type)
                    )
                } else {
                    vm.addExamEvent(title, subjectName, millis, type)
                }
                showExamSheet = false
                editingExam = null
            }
        )
    }

    pendingDeleteExtra?.let { e ->
        AlertDialog(
            onDismissRequest = { pendingDeleteExtra = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete extra class?") },
            text = { Text("${e.subjectName} on ${e.date} will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.deleteExtraClass(e.id)
                    pendingDeleteExtra = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteExtra = null }) { Text("Cancel") }
            }
        )
    }

    pendingDelete?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete $label?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    action()
                    pendingDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

/** Soft rounded text field used inside the add/edit bottom sheets. */
@Composable
private fun SheetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    imeAction: androidx.compose.ui.text.input.ImeAction =
        androidx.compose.ui.text.input.ImeAction.Next
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            imeAction = imeAction
        ),
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        Icons.Rounded.Close, contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

/** Full-width Cancel (tonal) + Save (solid) action row for bottom sheets. */
@Composable
private fun SheetActions(
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean,
    saveLabel: String = "Save"
) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f).height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Cancel", fontWeight = FontWeight.SemiBold) }
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onSave()
            },
            enabled = saveEnabled,
            modifier = Modifier.weight(1f).height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(saveLabel, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectDialog(
    existing: Subject?,
    onDismiss: () -> Unit,
    onConfirm: (Subject) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var professor by remember { mutableStateOf(existing?.professor ?: "") }
    var credits by remember { mutableStateOf((existing?.credits ?: 4).toString()) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (existing == null) "Add Subject" else "Edit Subject",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            SheetField(name, { name = it }, "Subject name")
            SheetField(professor, { professor = it }, "Professor")
            SheetField(credits, { credits = it.filter(Char::isDigit) }, "Credits")
            Spacer(Modifier.height(4.dp))
            SheetActions(
                onCancel = onDismiss,
                saveEnabled = name.isNotBlank(),
                onSave = {
                    onConfirm(
                        Subject(
                            id = existing?.id ?: 0,
                            name = name.trim(),
                            professor = professor.trim(),
                            credits = credits.toIntOrNull() ?: 4
                        )
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClassDialog(
    subjects: List<Subject>,
    existing: ScheduleWithSubject?,
    onDismiss: () -> Unit,
    onAddSubject: () -> Unit,
    onConfirm: (ClassSchedule) -> Unit
) {
    var subjectId by remember {
        mutableLongStateOf(existing?.subjectId ?: subjects.firstOrNull()?.id ?: 0L)
    }
    var day by remember { mutableIntStateOf(existing?.dayOfWeek ?: LocalDate.now().dayOfWeek.value) }
    var startH by remember { mutableIntStateOf((existing?.startMinutes ?: 540) / 60) }
    var startM by remember { mutableIntStateOf((existing?.startMinutes ?: 540) % 60) }
    var endH by remember { mutableIntStateOf((existing?.endMinutes ?: 600) / 60) }
    var endM by remember { mutableIntStateOf((existing?.endMinutes ?: 600) % 60) }
    var room by remember { mutableStateOf(existing?.room ?: "") }
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                if (existing == null) "Add Class" else "Edit Class",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (subjects.isEmpty()) {
                Text(
                    "Add a subject first.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onAddSubject, shape = RoundedCornerShape(14.dp)) {
                    Text("Add Subject")
                }
            } else {
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = subjects.firstOrNull { it.id == subjectId }?.name ?: "",
                        onValueChange = {}, readOnly = true,
                        label = { Text("Subject") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        subjects.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.name) },
                                onClick = { subjectId = s.id; expanded = false }
                            )
                        }
                    }
                }
                Text("Day", style = MaterialTheme.typography.labelLarge)
                // Single full-width row of weighted circular chips — no clipping.
                Row(Modifier.fillMaxWidth()) {
                    (1..7).forEach { dow ->
                        FilterChip(
                            selected = day == dow,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                day = dow
                            },
                            label = {
                                Text(
                                    DayOfWeek.of(dow).getDisplayName(
                                        TextStyle.NARROW, Locale.getDefault()
                                    ),
                                    maxLines = 1
                                )
                            },
                            shape = androidx.compose.foundation.shape.CircleShape,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                // Start & End wheels inside one rounded card with a divider.
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        TimeWheelRow("Start", startH, startM,
                            onHour = { startH = it }, onMinute = { startM = it })
                        HorizontalDivider(
                            Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        TimeWheelRow("End", endH, endM,
                            onHour = { endH = it }, onMinute = { endM = it })
                    }
                }
                SheetField(room, { room = it }, "Room / Lab (optional)")
                Spacer(Modifier.height(4.dp))
                SheetActions(
                    onCancel = onDismiss,
                    saveEnabled = subjectId != 0L,
                    onSave = {
                        onConfirm(
                            ClassSchedule(
                                id = existing?.id ?: 0,
                                subjectId = subjectId,
                                dayOfWeek = day,
                                startMinutes = startH * 60 + startM,
                                endMinutes = endH * 60 + endM,
                                room = room.trim()
                            )
                        )
                    }
                )
            }
        }
    }
}

/** Hour + minute scrub bars (integer-only, shared FluidMarksScrubBar). */
@Composable
private fun TimeWheelRow(
    label: String,
    hour: Int,
    minute: Int,
    onHour: (Int) -> Unit,
    onMinute: (Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        com.collegemanager.app.ui.components.FluidMarksScrubBar(
            value = hour,
            maxValue = 23,
            onValueChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onHour(it)
            },
            label = "Hour",
            suffix = ":%02d".format(minute)
        )
        Spacer(Modifier.height(8.dp))
        com.collegemanager.app.ui.components.FluidMarksScrubBar(
            value = minute,
            maxValue = 59,
            onValueChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onMinute(it)
            },
            label = "Minute",
            suffix = ""
        )
    }
}

/** Compact date field that opens the Material 3 date picker dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetDateField(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant().toEpochMilli()
    )
    // readOnly+clickable on the field itself is unreliable — the field consumes
    // the touch for focus. Instead: disabled field (explicit colors so it still
    // looks active) + a transparent overlay that owns the tap.
    Box {
        OutlinedTextField(
            value = date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())),
            onValueChange = {},
            enabled = false,
            label = { Text("Date") },
            placeholder = { Text("Select a date") },
            trailingIcon = {
                Icon(
                    Icons.Rounded.DateRange, contentDescription = "Pick date",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTrailingIconColor = MaterialTheme.colorScheme.primary,
                disabledContainerColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            Modifier
                .matchParentSize()
                .clickable { showPicker = true }
        )
    }
    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onDateChange(
                            java.time.Instant.ofEpochMilli(millis)
                                .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        )
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

/** Subject dropdown shared by the extra-class and exam sheets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectDropdown(
    subjects: List<Subject>,
    selectedId: Long,
    onSelect: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = subjects.firstOrNull { it.id == selectedId }?.name ?: "",
            onValueChange = {}, readOnly = true,
            label = { Text("Subject") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            subjects.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.name) },
                    onClick = { onSelect(s.id); expanded = false }
                )
            }
        }
    }
}

/** Log a one-off extra / makeup class for a specific date. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExtraClassSheet(
    subjects: List<Subject>,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (subjectId: Long, date: LocalDate, startMin: Int, endMin: Int,
                room: String, present: Boolean) -> Unit
) {
    var subjectId by remember {
        mutableLongStateOf(subjects.firstOrNull()?.id ?: 0L)
    }
    var date by remember { mutableStateOf(defaultDate) }
    var startH by remember { mutableIntStateOf(10) }
    var startM by remember { mutableIntStateOf(0) }
    var endH by remember { mutableIntStateOf(11) }
    var endM by remember { mutableIntStateOf(0) }
    var room by remember { mutableStateOf("") }
    var attended by remember { mutableStateOf(true) }
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Add Extra Class",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (subjects.isEmpty()) {
                Text("Add a subject first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                SubjectDropdown(subjects, subjectId) { subjectId = it }
                SheetDateField(date) { date = it }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        TimeWheelRow("Start", startH, startM,
                            onHour = { startH = it }, onMinute = { startM = it })
                        HorizontalDivider(
                            Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        TimeWheelRow("End", endH, endM,
                            onHour = { endH = it }, onMinute = { endM = it })
                    }
                }
                SheetField(room, { room = it }, "Room / Lab (optional)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = attended,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            attended = true
                        },
                        label = { Text("Attended") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !attended,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            attended = false
                        },
                        label = { Text("Missed") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                SheetActions(
                    onCancel = onDismiss,
                    saveEnabled = subjectId != 0L,
                    onSave = {
                        onConfirm(
                            subjectId, date,
                            startH * 60 + startM, endH * 60 + endM,
                            room.trim(), attended
                        )
                    }
                )
            }
        }
    }
}

/** Add an exam / viva / assignment countdown event. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExamEventSheet(
    subjects: List<Subject>,
    existingEvents: List<com.collegemanager.app.data.ExamEvent> = emptyList(),
    editing: com.collegemanager.app.data.ExamEvent? = null,
    onDismiss: () -> Unit,
    onConfirm: (title: String, subjectName: String, date: LocalDate, type: String) -> Unit
) {
    var title by remember { mutableStateOf(editing?.title ?: "") }
    var subjectId by remember {
        mutableLongStateOf(
            editing?.let { e -> subjects.firstOrNull { it.name == e.subjectName }?.id ?: 0L }
                ?: 0L
        )
    }
    var date by remember {
        mutableStateOf(
            editing?.let {
                java.time.LocalDate.ofInstant(
                    java.time.Instant.ofEpochMilli(it.dateMillis),
                    java.time.ZoneId.systemDefault()
                )
            } ?: LocalDate.now().plusDays(7)
        )
    }
    var type by remember { mutableStateOf(editing?.type ?: "EXAM") }
    var duplicateError by remember { mutableStateOf(false) }
    val types = listOf("EXAM", "VIVA", "ASSIGNMENT")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                if (editing != null) "Edit Exam / Event" else "Add Exam / Event",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            SheetField(title, {
                title = it
                duplicateError = false
            }, "Title (e.g. DSA Mid-Sem)")
            if (subjects.isNotEmpty()) {
                SubjectDropdown(subjects, subjectId) { subjectId = it }
            }
            SheetDateField(date) {
                date = it
                duplicateError = false
            }
            Text("Type", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                types.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = {
                            type = t
                            duplicateError = false
                        },
                        label = {
                            Text(
                                t.lowercase().replaceFirstChar { it.uppercase() },
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (duplicateError) {
                Text(
                    "This event is already scheduled for this date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(4.dp))
            SheetActions(
                onCancel = onDismiss,
                saveEnabled = title.isNotBlank(),
                onSave = {
                    val trimmed = title.trim()
                    val millis = date.atStartOfDay(java.time.ZoneId.systemDefault())
                        .toInstant().toEpochMilli()
                    val clash = existingEvents.any {
                        it.id != editing?.id &&
                            it.title.trim().equals(trimmed, ignoreCase = true) &&
                            it.dateMillis == millis
                    }
                    if (clash) {
                        duplicateError = true
                    } else {
                        val subjectName = subjects.firstOrNull { it.id == subjectId }?.name ?: ""
                        onConfirm(trimmed, subjectName, date, type)
                    }
                }
            )
        }
    }
}

/** Share / import the whole timetable as an offline QR code. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimetableQrSheet(
    vm: AppViewModel,
    onDismiss: () -> Unit,
    startOnImport: Boolean = false
) {
    var tab by remember { mutableIntStateOf(if (startOnImport) 1 else 0) } // 0 = Share, 1 = Import
    var payload by remember { mutableStateOf<String?>(null) }
    var qrError by remember { mutableStateOf<String?>(null) }
    var scanned by remember {
        mutableStateOf<AppRepository.QrTimetable?>(null)
    }
    var scanFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(tab) {
        if (tab == 0 && payload == null) {
            payload = runCatching { vm.timetableQrPayload() }
                .onFailure { qrError = it.message }
                .getOrNull()
        }
    }

    // Direct StartActivityForResult + CaptureActivity avoids ScanContract's
    // legacy request-code path ("Can only use lower 16 bits for requestCode").
    val scanLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        try {
            val parsed = com.google.zxing.integration.android.IntentIntegrator
                .parseActivityResult(result.resultCode, result.data)
            val text = parsed?.contents
            if (text == null) {
                scanFailed = true
            } else {
                scanned = vm.parseQrPayload(text)
                scanFailed = scanned == null
            }
        } catch (e: Exception) {
            scanFailed = true
            android.widget.Toast.makeText(
                context, "Scan failed: ${e.message ?: "unknown error"}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    fun launchScanner() {
        try {
            val intent = android.content.Intent(
                context, com.journeyapps.barcodescanner.CaptureActivity::class.java
            ).apply {
                putExtra(
                    com.google.zxing.client.android.Intents.Scan.FORMATS, "QR_CODE"
                )
                putExtra(
                    com.google.zxing.client.android.Intents.Scan.PROMPT_MESSAGE,
                    "Scan timetable QR"
                )
                putExtra(
                    com.google.zxing.client.android.Intents.Scan.BEEP_ENABLED, false
                )
            }
            scanLauncher.launch(intent)
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context, "Scanner unavailable: ${e.message ?: e.javaClass.simpleName}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    // Runtime CAMERA permission gate — request before opening the scanner.
    var cameraDeniedOnce by remember { mutableStateOf(false) }
    var showCameraSettings by remember { mutableStateOf(false) }
    val cameraPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchScanner()
        } else {
            val activity = context as? android.app.Activity
            val canAskAgain = activity
                ?.shouldShowRequestPermissionRationale(
                    android.Manifest.permission.CAMERA
                ) == true
            if (cameraDeniedOnce && !canAskAgain) {
                showCameraSettings = true
            } else {
                cameraDeniedOnce = true
                android.widget.Toast.makeText(
                    context,
                    "Camera permission is needed to scan QR codes",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    if (showCameraSettings) {
        AlertDialog(
            onDismissRequest = { showCameraSettings = false },
            title = { Text("Camera permission needed") },
            text = {
                Text("Camera access was denied. Enable it in App Info to scan timetable QR codes.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showCameraSettings = false
                    try {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:${context.packageName}")
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) { }
                }) { Text("Open App Info") }
            },
            dismissButton = {
                TextButton(onClick = { showCameraSettings = false }) { Text("Cancel") }
            }
        )
    }

    fun onScanClick() {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) launchScanner()
        else cameraPermLauncher.launch(android.Manifest.permission.CAMERA)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Timetable QR",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Share") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Import") })
            }

            if (tab == 0) {
                val subs by vm.subjects.collectAsState()
                val scheds by vm.schedules.collectAsState()
                if (subs.isEmpty()) {
                    // Nothing to encode yet — point users at the Import tab.
                    AppCard {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Add at least one subject to generate a shareable QR code",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { tab = 1 },
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("Scan a friend's QR instead") }
                        }
                    }
                } else {
                Text(
                    "${subs.size} Subjects • ${scheds.size} Weekly Classes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // ZXing encode off the main thread — keeps sheet open jank-free.
                val bmp by produceState<android.graphics.Bitmap?>(null, payload) {
                    value = payload?.let { p ->
                        withContext(Dispatchers.Default) {
                            runCatching {
                                com.collegemanager.app.updater.QrCodec.qrBitmap(p)
                            }.getOrNull()
                        }
                    }
                }
                bmp?.let { qrBmp ->
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = qrBmp.asImageBitmap(),
                            contentDescription = "Timetable QR code",
                            modifier = Modifier.size(260.dp)
                        )
                    }
                    Text(
                        "Fully offline — works without internet. Scan it from another device running College Tracker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } ?: Text(
                    qrError ?: "Generating QR…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                }
            } else {
                if (scanned == null) {
                    Text(
                        "Scan a timetable QR from another device to preview and import it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (scanFailed) {
                        Text(
                            "Couldn't read that code — make sure it's a College Tracker timetable QR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            scanFailed = false
                            onScanClick()
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Scan QR Code", fontWeight = FontWeight.Bold) }
                } else {
                    val qr = scanned!!
                    AppCard {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "${qr.subjects.size} Subjects • ${qr.schedules.size} Weekly Classes",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            qr.subjects.take(4).forEach { s ->
                                Text(
                                    "• ${s.first}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (qr.subjects.size > 4) {
                                Text(
                                    "…and ${qr.subjects.size - 4} more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        "Merge adds missing subjects/classes. Replace wipes your current timetable first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch {
                                    runCatching { vm.importQrTimetable(qr, replace = false) }
                                    scanned = null
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Merge", fontWeight = FontWeight.SemiBold) }
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch {
                                    runCatching { vm.importQrTimetable(qr, replace = true) }
                                    scanned = null
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) { Text("Replace", fontWeight = FontWeight.Bold) }
                    }
                    TextButton(onClick = { scanned = null }) { Text("Scan another") }
                }
            }
        }
    }
}

/** Mini status badge for a class card: Present / Absent / Cancelled / Pending. */
@Composable
private fun AttendanceStatusPill(status: String?) {
    val (label, fg, bg) = when (status) {
        "PRESENT" -> Triple("Present", Color(0xFF4ADE80), Color(0xFF4ADE80).copy(alpha = 0.15f))
        "ABSENT" -> Triple("Absent", Color(0xFFF87171), Color(0xFFF87171).copy(alpha = 0.15f))
        "CANCELLED" -> Triple("Cancelled", Color(0xFFFBBF24), Color(0xFFFBBF24).copy(alpha = 0.15f))
        else -> Triple("Pending", MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant)
    }
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

/**
 * Compact 1-month calendar for the quick-peek drawer: < > month arrows,
 * "Today" pill, activity dots (attendance/extras = accent, exams = amber)
 * and tap-to-select which shifts the visible week and collapses the drawer.
 */
@Composable
private fun MonthCalendar(
    month: java.time.YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    hasActivity: (LocalDate) -> Boolean,
    hasExam: (LocalDate) -> Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    val cyber = LocalCyber.current
    val accent = if (cyber) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary
    AppCard(Modifier.padding(vertical = 4.dp).fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.KeyboardArrowLeft, contentDescription = "Previous month",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                TextButton(onClick = onToday) { Text("Today", fontWeight = FontWeight.Bold) }
                IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.KeyboardArrowRight, contentDescription = "Next month",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            // Weekday header (Monday-start, matching the app's week).
            Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                    Text(
                        d,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            // Day cells: leading blanks for Monday-alignment, then 1..N.
            val first = month.atDay(1)
            val leading = first.dayOfWeek.value - 1
            val cells: List<LocalDate?> =
                List<LocalDate?>(leading) { null } +
                    (1..month.lengthOfMonth()).map { month.atDay(it) } +
                    // Pad trailing blanks so every row has exactly 7 weighted cells.
                    List((7 - ((leading + month.lengthOfMonth()) % 7)) % 7) { null }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val isSel = date == selectedDate
                            val isTodayCell = date == today
                            val act = hasActivity(date)
                            val exam = hasExam(date)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(1.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSel) accent.copy(alpha = if (cyber) 0.28f else 0.18f)
                                        else Color.Transparent
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isSel -> accent
                                            isTodayCell -> MaterialTheme.colorScheme.outlineVariant
                                            else -> Color.Transparent
                                        },
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onPick(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        date.dayOfMonth.toString(),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel || isTodayCell) FontWeight.Bold
                                            else FontWeight.Normal,
                                        color = if (isSel) accent
                                            else MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.height(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (act) {
                                            Box(
                                                Modifier.size(3.dp)
                                                    .clip(RoundedCornerShape(1.5.dp))
                                                    .background(accent)
                                            )
                                        }
                                        if (exam) {
                                            Box(
                                                Modifier.size(3.dp)
                                                    .clip(RoundedCornerShape(1.5.dp))
                                                    .background(Color(0xFFF59E0B))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
