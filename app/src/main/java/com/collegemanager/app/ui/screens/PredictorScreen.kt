package com.collegemanager.app.ui.screens

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun PredictorScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val subjects by vm.subjects.collectAsState()
    val marksList by vm.marksList.collectAsState()
    val savedTarget by AppSettings.targetCgpa.collectAsState()
    val finalMax by AppSettings.predictorFinalMax.collectAsState()
    val target1Pct by AppSettings.predictorTarget1.collectAsState()
    val target2Pct by AppSettings.predictorTarget2.collectAsState()
    var targetCgpa by remember { mutableFloatStateOf(savedTarget) }

    // Keep slider in sync if the setting changes elsewhere.
    LaunchedEffect(savedTarget) { targetCgpa = savedTarget }

    val result = remember(subjects, marksList, targetCgpa, finalMax) {
        Grading.predict(targetCgpa.toDouble(), subjects, marksList, finalMax)
    }

    // Custom target boundaries — recomputed whenever settings or marks change.
    val customNeeded = remember(result.predictions, finalMax, target1Pct, target2Pct) {
        result.predictions.associate { p ->
            p.subject.id to (
                Grading.finalMarksNeeded(p.marks, target1Pct.toDouble(), finalMax) to
                    Grading.finalMarksNeeded(p.marks, target2Pct.toDouble(), finalMax)
                )
        }
    }

    ScreenScaffold(
        title = "Predictor",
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
            if (result.predictions.isEmpty()) {
                item {
                    EmptyState(
                        title = "Nothing to predict yet",
                        subtitle = "Enter marks for your subjects in the Marks tab to see how many final-exam marks you need."
                    )
                }
            } else {
                item {
                    AppCard {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "Target CGPA: %.1f".format(targetCgpa),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Slider(
                                value = targetCgpa,
                                onValueChange = { targetCgpa = it },
                                valueRange = 6.0f..10.0f,
                                steps = 7,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    activeTickColor = MaterialTheme.colorScheme.onPrimary,
                                    inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            Text(
                                "Projected CGPA if every subject reaches its needed final marks: %.2f"
                                    .format(result.cgpa),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Ideal marks needed in Final Exam (out of $finalMax)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                }

                items(result.predictions, key = { "pred_${it.subject.id}" }) { p ->
                    AppCard(appAnimateItem()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                p.subject.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Current: ${p.currentPercentage?.let { "%.1f%%".format(it) } ?: "—"} " +
                                    "(${p.currentGradePoint?.let { Grading.gradeLabelForGp(it) } ?: "—"})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            if (p.isDirect) {
                                Text(
                                    "Direct entry out of 100 — no exam breakdown.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                            val needed = customNeeded[p.subject.id]
                            val finalScored = p.marks.finalExam >= 0
                            PredictionRow(
                                "Target 1 (≥${target1Pct.toInt()}%)",
                                needed?.first,
                                finalMax,
                                finalScored
                            )
                            PredictionRow(
                                "Target 2 (≥${target2Pct.toInt()}%)",
                                needed?.second,
                                finalMax,
                                finalScored
                            )
                            PredictionRow(
                                "For CGPA ≥ %.1f".format(targetCgpa),
                                p.neededForTargetCgpa,
                                finalMax,
                                finalScored
                            )
                            }
                        }
                    }
                }
            }

            // ---- Standalone CGPA sandbox — fully isolated, never persisted ----
            item { ExperimentSandbox() }
        }
    }
}

/** One editable sandbox row: optional label + grade point + credits. */
private class SandboxRow {
    var label by mutableStateOf("")
    var gp by mutableStateOf("")
    var credits by mutableStateOf("")
}

/**
 * "Experiment CGPA" playground: live Σ(gp·credits)/Σ(credits) over throwaway
 * rows only. Strictly isolated — writes nothing to Room or settings.
 */
@Composable
private fun ExperimentSandbox() {
    val rows = remember { mutableStateListOf(SandboxRow()) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    // Recompute on every keystroke — trivial math, no need to offload.
    var sumGpCr = 0.0
    var sumCr = 0.0
    rows.forEach { r ->
        val gp = r.gp.toDoubleOrNull()
        val cr = r.credits.toDoubleOrNull()
        if (gp != null && cr != null && cr > 0.0 && gp in 0.0..10.0) {
            sumGpCr += gp * cr
            sumCr += cr
        }
    }
    val sandboxCgpa = if (sumCr > 0) sumGpCr / sumCr else null

    AppCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Experiment CGPA (Sandbox)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Isolated playground — never affects saved subjects, marks, SGPA, or official CGPA.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            rows.forEachIndexed { index, row ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = row.label,
                        onValueChange = { row.label = it.take(24) },
                        label = { Text("Subject ${index + 1}") },
                        singleLine = true,
                        maxLines = 1,
                        modifier = Modifier.weight(1.5f)
                    )
                    OutlinedTextField(
                        value = row.gp,
                        onValueChange = { input ->
                            // Digits + at most one dot, hard-capped at 10.0 —
                            // rejects the keystroke immediately when exceeded.
                            val filtered = input
                                .filter { c -> c.isDigit() || c == '.' }
                                .take(5)
                            val singleDot = filtered.count { it == '.' } <= 1
                            val value = filtered.toDoubleOrNull()
                            val acceptable = filtered.isEmpty() || filtered == "." ||
                                (singleDot && (value == null || value <= 10.0))
                            if (acceptable) row.gp = filtered
                        },
                        label = { Text("GP") },
                        singleLine = true,
                        maxLines = 1,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                        ),
                        modifier = Modifier.weight(0.8f)
                    )
                    OutlinedTextField(
                        value = row.credits,
                        onValueChange = { input ->
                            // Simple decimals allowed (1.5, 2.5…): digits +
                            // at most one dot; must stay > 0 when complete.
                            val filtered = input
                                .filter { c -> c.isDigit() || c == '.' }
                                .take(4)
                            val singleDot = filtered.count { it == '.' } <= 1
                            val value = filtered.toDoubleOrNull()
                            val acceptable = filtered.isEmpty() || filtered == "." ||
                                (singleDot && (value == null || value > 0.0))
                            if (acceptable) row.credits = filtered
                        },
                        label = { Text("Cr") },
                        singleLine = true,
                        maxLines = 1,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                        ),
                        modifier = Modifier.weight(0.7f)
                    )
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                            )
                            rows.removeAt(index)
                        }
                    ) {
                        Text(
                            "×",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AssistChip(
                    onClick = {
                        haptics.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                        )
                        rows.add(SandboxRow())
                    },
                    label = { Text("+ Add Subject", fontWeight = FontWeight.Bold) }
                )
                Text(
                    if (sandboxCgpa != null) "Experiment CGPA: %.2f".format(sandboxCgpa)
                    else "Enter grade points (0–10) and credits",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (sandboxCgpa != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PredictionRow(label: String, needed: Int?, max: Int, finalScored: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        val valueText = when {
            finalScored -> "Scored"
            needed == null -> "Impossible"
            needed == 0 -> "Already secured"
            else -> "$needed / $max"
        }
        // Odometer roll: value slides vertically when it changes.
        androidx.compose.animation.AnimatedContent(
            targetState = valueText,
            transitionSpec = {
                (androidx.compose.animation.slideInVertically { h -> h } +
                    androidx.compose.animation.fadeIn()).togetherWith(
                    androidx.compose.animation.slideOutVertically { h -> -h } +
                        androidx.compose.animation.fadeOut()
                )
            },
            label = "OdometerText"
        ) { text ->
            Text(
                text,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    !finalScored && needed == null -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
