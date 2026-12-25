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
        if (result.predictions.isEmpty()) {
            Box(Modifier.padding(padding).padding(top = headerInset)) {
                EmptyState(
                    title = "Nothing to predict yet",
                    subtitle = "Enter marks for your subjects in the Marks tab to see how many final-exam marks you need."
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
                            PredictionRow(
                                "Target 1 (≥${target1Pct.toInt()}%)",
                                needed?.first,
                                finalMax
                            )
                            PredictionRow(
                                "Target 2 (≥${target2Pct.toInt()}%)",
                                needed?.second,
                                finalMax
                            )
                            PredictionRow(
                                "For CGPA ≥ %.1f".format(targetCgpa),
                                p.neededForTargetCgpa,
                                finalMax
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
private fun PredictionRow(label: String, needed: Int?, max: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        val valueText = when {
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
                    needed == null -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
