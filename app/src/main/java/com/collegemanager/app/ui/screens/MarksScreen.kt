package com.collegemanager.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.collegemanager.app.data.Marks
import com.collegemanager.app.data.Subject
import com.collegemanager.app.domain.Grading
import com.collegemanager.app.settings.AppSettings
import com.collegemanager.app.ui.AppViewModel
import com.collegemanager.app.ui.components.AppCard
import com.collegemanager.app.ui.components.EmptyState
import com.collegemanager.app.ui.components.OverflowAction
import com.collegemanager.app.ui.components.ScreenScaffold
import com.collegemanager.app.ui.components.LocalScreenHeaderInset
import com.collegemanager.app.ui.components.listBottomClearance

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MarksScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val subjects by vm.subjects.collectAsState()
    val marksBySubject by vm.marksBySubject.collectAsState()
    val marksStructure by AppSettings.marksStructure.collectAsState()
    val finalMax by AppSettings.predictorFinalMax.collectAsState()
    val combined = marksStructure == AppSettings.MARKS_COMBINED
    val direct = marksStructure == AppSettings.MARKS_DIRECT
    var editing by remember { mutableStateOf<Subject?>(null) }
    var expandedId by remember { mutableStateOf<Long?>(null) }
    val haptics = LocalHapticFeedback.current

    ScreenScaffold(
        title = "Marks",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings))
    ) { padding ->
        val headerInset = LocalScreenHeaderInset.current
        val bottomPad = listBottomClearance()
        if (subjects.isEmpty()) {
            Box(Modifier.padding(padding).padding(top = headerInset)) {
                EmptyState(
                    title = "No subjects yet",
                    subtitle = "Add subjects from the Schedule tab, then tap a card here to enter marks."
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
                item {
                    Text(
                        when {
                            direct -> "Single total marks entry out of 100"
                            combined -> "Internals (40) + Final ($finalMax) = ${Grading.totalMax(finalMax)}"
                            else -> "Max weights: CT1 15 • CT2 15 • Internal 10 • Final $finalMax"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
                items(subjects, key = { "marks_${it.id}" }) { subject ->
                    val m = marksBySubject[subject.id]
                    val entered = m?.let { Grading.hasAnyMarks(it) } == true
                    val expanded = expandedId == subject.id
                    val pct = m?.let {
                        Grading.directPercentage(it) ?: run {
                            val total = Grading.nonFinalTotal(it) +
                                (if (it.finalExam >= 0) it.finalExam else 0)
                            if (Grading.hasAnyMarks(it)) total.toDouble() else null
                        }
                    }
                    AppCard(
                        // No animateItem placement + no internal animateContentSize:
                        // the single AnimatedVisibility below owns the size change
                        // so siblings track the expanding card in exact lockstep.
                        modifier = Modifier.clipToBounds(),
                        animateSize = false,
                        onClick = { expandedId = if (expanded) null else subject.id }
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        subject.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        if (entered) {
                                            "${fmtMarks(m!!, combined, direct)}  •  ${Grading.gradeLabel(pct ?: 0.0)}"
                                        } else "No marks entered — tap to expand",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                pct?.let {
                                    Text(
                                        "%.0f%%".format(it),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = {
                                    expandedId = if (expanded) null else subject.id
                                }) {
                                    Icon(
                                        if (expanded) Icons.Outlined.ExpandLess
                                        else Icons.Outlined.ExpandMore,
                                        contentDescription = if (expanded) "Collapse" else "Expand"
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = expanded,
                                enter = androidx.compose.animation.expandVertically(
                                    androidx.compose.animation.core.tween(220)
                                ) + androidx.compose.animation.fadeIn(
                                    androidx.compose.animation.core.tween(180)
                                ),
                                exit = androidx.compose.animation.shrinkVertically(
                                    androidx.compose.animation.core.tween(200)
                                ) + androidx.compose.animation.fadeOut(
                                    androidx.compose.animation.core.tween(150)
                                )
                            ) {
                                Column(Modifier.clipToBounds()) {
                                    Spacer(Modifier.height(8.dp))
                                    HorizontalDivider()
                                    Spacer(Modifier.height(8.dp))
                                    if (m != null && Grading.hasAnyMarks(m)) {
                                        if (direct) {
                                            MarkRow("Total Marks", m.directTotal, 100)
                                        } else if (combined) {
                                            MarkRow("Internals", m.internalsCombined, Marks.MAX_INTERNALS_COMBINED)
                                        } else {
                                            MarkRow("CT1", m.ct1, Marks.MAX_CT1)
                                            MarkRow("CT2", m.ct2, Marks.MAX_CT2)
                                            MarkRow("Internal Assessment", m.internalAssessment, Marks.MAX_INTERNAL)
                                        }
                                        if (!direct) {
                                            MarkRow("Final Exam", m.finalExam, finalMax)
                                            val nonFinal = Grading.nonFinalTotal(m)
                                            val total = nonFinal +
                                                (if (m.finalExam >= 0) m.finalExam else 0)
                                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                                Text(
                                                    "Total (entered components)",
                                                    Modifier.weight(1f),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "$total / 100",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        pct?.let {
                                            Text(
                                                "Grade: ${Grading.gradeLabel(it)} • CGPA points: ${Grading.gradePoint(it)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else {
                                        Text(
                                            "No marks recorded for this subject yet.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                editing = subject
                                            }
                                            .padding(horizontal = 24.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            if (entered) "Edit Marks" else "Enter Marks",
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold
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

    editing?.let { subject ->
        MarksDialog(
            subject = subject,
            existing = marksBySubject[subject.id],
            combined = combined,
            direct = direct,
            finalMax = finalMax,
            onDismiss = { editing = null },
            onSave = { marks -> vm.saveMarks(marks); editing = null }
        )
    }
}

private fun fmtMarks(m: Marks, combined: Boolean, direct: Boolean = false): String {
    fun d(v: Int) = if (v < 0) "–" else v.toString()
    return when {
        direct -> "Total ${d(m.directTotal)} / 100"
        combined -> "Int ${d(m.internalsCombined)} • FE ${d(m.finalExam)}"
        else -> "CT1 ${d(m.ct1)} • CT2 ${d(m.ct2)} • IA ${d(m.internalAssessment)} • FE ${d(m.finalExam)}"
    }
}

@Composable
private fun MarkRow(label: String, value: Int, max: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            if (value < 0) "not entered" else "$value / $max",
            style = MaterialTheme.typography.bodyMedium,
            color = if (value < 0) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (value < 0) FontWeight.Normal else FontWeight.SemiBold
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun MarksDialog(
    subject: Subject,
    existing: Marks?,
    combined: Boolean,
    direct: Boolean = false,
    finalMax: Int = Marks.MAX_FINAL,
    onDismiss: () -> Unit,
    onSave: (Marks) -> Unit
) {
    fun init(v: Int) = if (v < 0) 0 else v
    var ct1 by remember { mutableIntStateOf(init(existing?.ct1 ?: -1)) }
    var ct2 by remember { mutableIntStateOf(init(existing?.ct2 ?: -1)) }
    var ia by remember { mutableIntStateOf(init(existing?.internalAssessment ?: -1)) }
    var internals by remember { mutableIntStateOf(init(existing?.internalsCombined ?: -1)) }
    var fin by remember { mutableIntStateOf(init(existing?.finalExam ?: -1)) }
    var directTotal by remember { mutableIntStateOf(init(existing?.directTotal ?: -1)) }
    val haptics = LocalHapticFeedback.current
    // Wheels can't represent "unset" (-1) — track which sections the user
    // actually scrolled so untouched fields stay -1 instead of saving 0.
    var touched by remember { mutableStateOf(setOf<String>()) }

    fun parse(v: Int, max: Int) = if (v < 0) -1 else v.coerceIn(0, max)
    fun field(key: String, v: Int, max: Int, existingVal: Int) =
        if (key in touched || existingVal >= 0 || v < 0) parse(v, max) else -1

    var expandedSection by remember { mutableStateOf<String?>(null) }

    /** Quick preset chips scaled to each component's max. */
    fun presetsFor(max: Int) = listOf(
        "Pass" to (max * 0.4f).toInt().coerceAtLeast(1),
        "Avg" to kotlin.math.round(max * 0.65f).toInt().coerceAtLeast(1),
        "Full" to max
    )

    @Composable
    fun MarksWheelSection(
        key: String,
        label: String,
        value: Int,
        max: Int,
        existingVal: Int,
        onChange: (Int) -> Unit
    ) {
        // Entered = explicitly set (touched) or already saved; -1 stays "not entered".
        val entered = value >= 0 && (key in touched || existingVal >= 0)
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        expandedSection = if (expandedSection == key) null else key
                    }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f))
                Text(
                    if (entered) "$value/$max" else "not entered",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (entered) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    if (expandedSection == key) Icons.Default.ExpandLess
                    else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = expandedSection == key,
                enter = androidx.compose.animation.expandVertically(
                    androidx.compose.animation.core.tween(200)
                ) + androidx.compose.animation.fadeIn(
                    androidx.compose.animation.core.tween(160)
                ),
                exit = androidx.compose.animation.shrinkVertically(
                    androidx.compose.animation.core.tween(180)
                ) + androidx.compose.animation.fadeOut(
                    androidx.compose.animation.core.tween(140)
                )
            ) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    com.collegemanager.app.ui.components.FluidMarksScrubBar(
                        value = if (value < 0) 0 else value,
                        maxValue = max,
                        onValueChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            touched = touched + key
                            onChange(it)
                        },
                        label = "",
                        suffix = "/ $max",
                        presets = presetsFor(max)
                    )
                    if (entered) {
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                touched = touched + key
                                onChange(-1)
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                "Not Entered",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    } else {
                        Text(
                            "Drag the bar or tap a preset — saved as not entered until you do.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            HorizontalDivider()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Marks — ${subject.name}") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                .imeNestedScroll()) {
                if (direct) {
                    MarksWheelSection("direct", "Total Marks (out of 100)",
                        if (directTotal < 0) 0 else directTotal, 100,
                        existing?.directTotal ?: -1) { directTotal = it }
                } else {
                if (combined) {
                    MarksWheelSection("internals", "Internals (max 40)",
                        internals, Marks.MAX_INTERNALS_COMBINED,
                        existing?.internalsCombined ?: -1) { internals = it }
                } else {
                    MarksWheelSection("ct1", "CT1 (max 15)", ct1, Marks.MAX_CT1,
                        existing?.ct1 ?: -1) { ct1 = it }
                    MarksWheelSection("ct2", "CT2 (max 15)", ct2, Marks.MAX_CT2,
                        existing?.ct2 ?: -1) { ct2 = it }
                    MarksWheelSection("ia", "Internal Assessment (max 10)",
                        ia, Marks.MAX_INTERNAL,
                        existing?.internalAssessment ?: -1) { ia = it }
                }
                MarksWheelSection("final", "Final Exam (max $finalMax)",
                    fin, finalMax, existing?.finalExam ?: -1) { fin = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onSave(
                    if (direct) {
                        Marks(
                            subjectId = subject.id,
                            directTotal = field("direct", directTotal, 100, existing?.directTotal ?: -1)
                        )
                    } else if (combined) {
                        Marks(
                            subjectId = subject.id,
                            internalsCombined = field("internals", internals, Marks.MAX_INTERNALS_COMBINED, existing?.internalsCombined ?: -1),
                            finalExam = field("final", fin, finalMax, existing?.finalExam ?: -1)
                        )
                    } else {
                        Marks(
                            subjectId = subject.id,
                            ct1 = field("ct1", ct1, Marks.MAX_CT1, existing?.ct1 ?: -1),
                            ct2 = field("ct2", ct2, Marks.MAX_CT2, existing?.ct2 ?: -1),
                            internalAssessment = field("ia", ia, Marks.MAX_INTERNAL, existing?.internalAssessment ?: -1),
                            finalExam = field("final", fin, finalMax, existing?.finalExam ?: -1)
                        )
                    }
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
