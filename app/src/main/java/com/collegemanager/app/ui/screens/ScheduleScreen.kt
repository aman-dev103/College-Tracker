package com.collegemanager.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import com.collegemanager.app.ui.components.NumberWheel
import com.collegemanager.app.ui.components.NumberWheelPair
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.collegemanager.app.ui.theme.LocalCyber
import com.collegemanager.app.ui.theme.LocalTerminalMode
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val schedules by vm.schedules.collectAsState()
    val subjects by vm.subjects.collectAsState()
    var selectedDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }

    var fabMenu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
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
    // Shared entrance state: every card plays its staggered drop-in on first composition.
    val listEntrance = remember {
        MutableTransitionState(false).apply { targetState = true }
    }

    ScreenScaffold(
        title = "Schedule",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings)),
        floatingActionButton = {
            val terminal = LocalTerminalMode.current
            Box {
                if (terminal) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.clickable {
                            com.collegemanager.app.ui.components.TerminalBus.command.value =
                                "> ./create_entry"
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            fabMenu = true
                        }
                    ) {
                        Text(
                            "> CREATE_",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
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
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Segmented glass pill day picker — no boxes, sliding selection.
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = if (LocalCyber.current) BorderStroke(1.dp, Color(0x33FFFFFF)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(Modifier.padding(4.dp)) {
                    dayOrder.forEach { dow ->
                        val isSel = selectedDay == dow
                        val dayScale by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (isSel) 1.22f else 1f,
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy
                            ),
                            label = "dayScale"
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSel) {
                                        if (androidx.compose.foundation.isSystemInDarkTheme())
                                            Color(0xFF00E5FF)
                                        else MaterialTheme.colorScheme.primary
                                    } else Color.Transparent
                                )
                                .clickable {
                                    if (selectedDay != dow) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    selectedDay = dow
                                }
                                .padding(vertical = 10.dp)
                                .graphicsLayer { scaleX = dayScale; scaleY = dayScale },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                DayOfWeek.of(dow)
                                    .getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                color = if (isSel) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (subjects.isEmpty() && schedules.isEmpty()) {
                EmptyState(
                    title = "No subjects yet",
                    subtitle = "Tap the + button to add your first subject and build your timetable."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Column(Modifier.padding(vertical = 4.dp)) {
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
                            Text(
                                todayLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                        Text(
                            "Classes — ${dayName(selectedDay)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    val dayClasses = schedules.filter { it.dayOfWeek == selectedDay }
                        .sortedBy { it.startMinutes }
                    if (dayClasses.isEmpty()) {
                        item {
                            Text(
                                "No classes on this day.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        itemsIndexed(dayClasses, key = { _, s -> "cls_${s.id}" }) { index, s ->
                            // Staggered drop-in: 50ms per row.
                            AnimatedVisibility(
                                visibleState = listEntrance,
                                enter = fadeIn(tween(300, delayMillis = index * 50)) +
                                    slideInVertically(
                                        initialOffsetY = { 150 },
                                        animationSpec = tween(400, delayMillis = index * 50)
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
                            AppCard(
                                appAnimateItem().then(
                                    if (statusBorder != null)
                                        Modifier.border(
                                            0.5.dp, statusBorder,
                                            RoundedCornerShape(20.dp)
                                        )
                                    else Modifier
                                ),
                                onLongClick = { customizingClass = s }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(
                                        start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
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
                                        Text(
                                            "${fmt(s.startMinutes, time24)} – ${fmt(s.endMinutes, time24)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ItemOverflowMenu(
                                        listOf(
                                            OverflowAction("Edit") {
                                                editingClass = s
                                                showClassDialog = true
                                            },
                                            OverflowAction("Delete") {
                                                requestDelete("this class") { vm.deleteSchedule(s.id) }
                                            }
                                        )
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
                    vm.addSchedule(cls.subjectId, cls.dayOfWeek, cls.startMinutes, cls.endMinutes)
                } else {
                    vm.updateSchedule(cls.id, cls.subjectId, cls.dayOfWeek,
                        cls.startMinutes, cls.endMinutes)
                }
                showClassDialog = false
                editingClass = null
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
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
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
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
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

@OptIn(ExperimentalMaterial3Api::class)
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
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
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
                                endMinutes = endH * 60 + endM
                            )
                        )
                    }
                )
            }
        }
    }
}

/** Hour wheel (0-23) + minute dual-wheel (tens 0-5, ones 0-9) row. */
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
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NumberWheel(
                value = hour,
                range = 0..23,
                onValueChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onHour(it)
                }
            )
            Text(":", style = MaterialTheme.typography.titleLarge)
            NumberWheelPair(
                value = minute,
                maxValue = 59,
                tensRange = 0..5,
                onValueChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onMinute(it)
                }
            )
        }
    }
}
