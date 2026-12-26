package com.collegemanager.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collegemanager.app.data.SemesterRecord
import com.collegemanager.app.domain.Grading
import com.collegemanager.app.settings.AppSettings
import com.collegemanager.app.ui.AppViewModel
import com.collegemanager.app.ui.components.AppCard
import com.collegemanager.app.ui.components.appAnimateItem
import com.collegemanager.app.ui.components.OverflowAction
import com.collegemanager.app.ui.components.ScreenScaffold
import com.collegemanager.app.ui.components.LocalScreenHeaderInset
import com.collegemanager.app.ui.components.listBottomClearance
import kotlin.math.roundToInt


@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
fun CGPAScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val subjects by vm.subjects.collectAsState()
    val marksBySubject by vm.marksBySubject.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val currentSem by AppSettings.currentSemester.collectAsState()
    val finalMax by AppSettings.predictorFinalMax.collectAsState()
    val haptics = LocalHapticFeedback.current
    var finishDialog by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val totalMax = Grading.totalMax(finalMax)

    // Live current-semester SGPA from entered marks (credit-weighted).
    val live = remember(subjects, marksBySubject, totalMax) {
        var weighted = 0.0
        var credits = 0
        subjects.forEach { s ->
            val m = marksBySubject[s.id] ?: return@forEach
            if (!Grading.hasAnyMarks(m)) return@forEach
            val direct = Grading.directPercentage(m)
            if (direct != null) {
                weighted += Grading.gradePoint(direct) * s.credits
                credits += s.credits
                return@forEach
            }
            val earned = Grading.nonFinalTotal(m) +
                (if (m.finalExam >= 0) m.finalExam else 0)
            weighted += Grading.gradePoint(earned * 100.0 / totalMax) * s.credits
            credits += s.credits
        }
        if (credits > 0) weighted / credits to credits else null
    }

    // Completed semesters = records for semesters before the selected one.
    val completed = remember(semesters, currentSem) {
        semesters.filter { it.semesterNumber < currentSem }
    }
    val histWeighted = completed.sumOf { it.sgpa * it.credits }
    val histCredits = completed.sumOf { it.credits }
    val historicalCgpa = if (histCredits > 0) histWeighted / histCredits else null

    val projected = remember(historicalCgpa, histCredits, live) {
        val (liveSgpa, liveCredits) = live ?: (null to 0)
        when {
            historicalCgpa != null && liveSgpa != null ->
                (histWeighted + liveSgpa * liveCredits) / (histCredits + liveCredits)
            historicalCgpa != null -> historicalCgpa
            liveSgpa != null -> liveSgpa
            else -> null
        }
    }

    ScreenScaffold(
        title = "CGPA",
        overflowActions = listOf(OverflowAction("Settings", onOpenSettings))
    ) { padding ->
        val headerInset = LocalScreenHeaderInset.current
        val bottomPad = listBottomClearance()
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = headerInset + 8.dp,
                bottom = bottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ---- Semester pill strip ----
            item {
                Text(
                    "Current Semester",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                SemesterWheel(currentSem) { AppSettings.setCurrentSemester(it) }
            }

            // ---- Live CGPA summary card ----
            item {
                Spacer(Modifier.height(8.dp))
                AppCard(appAnimateItem()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Historical CGPA",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                com.collegemanager.app.ui.components.RollingNumberText(
                                    text = historicalCgpa?.let { "%.2f".format(it) } ?: "—",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Sem $currentSem live SGPA",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                com.collegemanager.app.ui.components.RollingNumberText(
                                    text = live?.first?.let { "%.2f".format(it) } ?: "—",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Projected Overall CGPA",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            com.collegemanager.app.ui.components.RollingNumberText(
                                text = projected?.let { "%.2f".format(it) } ?: "—",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (live == null && historicalCgpa == null) {
                            Text(
                                "Enter marks in the Marks tab or add past semesters below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ---- Prior semester inputs ----
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Previous Semesters",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
            }
            if (currentSem == 1) {
                item {
                    Text(
                        "No prior semesters — you're on Semester 1.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items((1 until currentSem).toList(), key = { "sem_$it" }) { semNum ->
                    val record = semesters.firstOrNull { it.semesterNumber == semNum }
                    PriorSemesterCard(
                        semNum = semNum,
                        initial = record,
                        onSave = { sgpa, credits ->
                            vm.saveSemester(
                                SemesterRecord(semNum, sgpa, credits)
                            )
                        }
                    )
                }
            }

            // ---- Finish semester (destructive — pinned to the very bottom so it
            // can't be tapped by accident) ----
            if (currentSem < 8) {
                item {
                    Spacer(Modifier.height(12.dp))
                    AppCard(appAnimateItem()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Finish Semester ${currentSem}?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Ends the current term & clears all subjects, timetable classes, " +
                                    "attendance records and marks — then starts Sem ${currentSem + 1} fresh.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    finishDialog = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Text("Finish Semester → Sem ${currentSem + 1}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (finishDialog) {
        val liveSgpa = live?.first ?: historicalCgpa ?: 0.0
        val liveCredits = live?.second?.takeIf { it > 0 } ?: 20
        var sgpaText by remember { mutableStateOf("%.2f".format(liveSgpa)) }
        var creditsText by remember { mutableStateOf(liveCredits.toString()) }
        ModalBottomSheet(
            onDismissRequest = { finishDialog = false },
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Warning header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Finish Semester ${currentSem}?",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            "This cannot be undone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // What gets wiped
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        listOf(
                            "All current subjects",
                            "Weekly timetable classes",
                            "Attendance records",
                            "Marks & attendance streaks"
                        ).forEach { item ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    item,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text(
                    "Sem $currentSem's final SGPA & credits are archived into your CGPA " +
                        "history first, then you move to Sem ${currentSem + 1}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = sgpaText,
                    onValueChange = {
                        if (it.length <= 5 && it.all { c -> c.isDigit() || c == '.' }) sgpaText = it
                    },
                    label = { Text("Final SGPA (0–10)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next
                    ),
                    trailingIcon = { ClearFieldIcon(sgpaText) { sgpaText = "" } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = {
                        if (it.length <= 3 && it.all { c -> c.isDigit() }) creditsText = it
                    },
                    label = { Text("Credits") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number, imeAction = ImeAction.Done
                    ),
                    trailingIcon = { ClearFieldIcon(creditsText) { creditsText = "" } },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { finishDialog = false },
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                    ) { Text("Cancel", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    Button(
                        onClick = {
                            val sgpa = sgpaText.toDoubleOrNull()?.coerceIn(0.0, 10.0)
                                ?: return@Button
                            val credits = (creditsText.toIntOrNull() ?: 20).coerceIn(1, 60)
                            vm.finishSemester(sgpa, credits) { sem ->
                                finishDialog = false
                                android.widget.Toast.makeText(
                                    context,
                                    "Sem $sem archived! Welcome to Sem ${sem + 1}.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier.weight(1.3f).heightIn(min = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                    ) {
                        Text(
                            "Finish & Clear",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** Horizontal pill strip: Sem 1..8 — scrolls sideways, never fights page scroll. */
@Composable
private fun SemesterWheel(selected: Int, onSelect: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // Extra end padding so Sem 8 is always fully reachable when scrolled.
        contentPadding = PaddingValues(start = 0.dp, end = 16.dp)
    ) {
        items(
            8,
            key = { "sem_${it + 1}" },
            contentType = { "semester_pill" }
        ) { idx ->
            val sem = idx + 1
            val isSel = sem == selected
            val bg by animateColorAsState(
                targetValue = if (isSel) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "semPillBg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSel) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "semPillFg"
            )
            val scale by animateFloatAsState(
                targetValue = if (isSel) 1.05f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "semPillScale"
            )
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .border(
                        1.dp,
                        if (isSel) Color.Transparent
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(50)
                    )
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(sem)
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    "Sem $sem",
                    fontSize = 14.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PriorSemesterCard(
    semNum: Int,
    initial: SemesterRecord?,
    onSave: (Double, Int) -> Unit
) {
    var sgpaText by remember(semNum, initial) {
        mutableStateOf(initial?.sgpa?.let { "%.2f".format(it) } ?: "")
    }
    var creditsText by remember(semNum, initial) {
        mutableStateOf(initial?.credits?.toString() ?: "20")
    }

    LaunchedEffect(sgpaText, creditsText) {
        val sgpa = sgpaText.toDoubleOrNull()
        val credits = creditsText.toIntOrNull() ?: 20
        if (sgpa != null && sgpa in 0.0..10.0) {
            onSave(sgpa, credits.coerceIn(1, 40))
        }
    }

    AppCard(Modifier) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Sem $semNum",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp)
            )
            OutlinedTextField(
                value = sgpaText,
                onValueChange = { v ->
                    if (v.length <= 5 && v.all { it.isDigit() || it == '.' }) sgpaText = v
                },
                label = { Text("SGPA") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next
                ),
                trailingIcon = { ClearFieldIcon(sgpaText) { sgpaText = "" } },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = creditsText,
                onValueChange = { v -> if (v.length <= 3 && v.all { it.isDigit() }) creditsText = v },
                label = { Text("Credits") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number, imeAction = ImeAction.Done
                ),
                trailingIcon = { ClearFieldIcon(creditsText) { creditsText = "" } },
                singleLine = true,
                modifier = Modifier.width(96.dp)
            )
        }
    }
}

/** Subtle trailing × shown inside a text field while it has content. */
@Composable
private fun ClearFieldIcon(value: String, onClear: () -> Unit) {
    if (value.isNotEmpty()) {
        IconButton(onClick = onClear) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Clear",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
