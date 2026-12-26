package com.collegemanager.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Threshold morph palette for the scrub bar: red → amber → green → magenta.
 * Fractions are positions within [0f, 1f] of the value range.
 */
private fun scrubColor(fraction: Float, primary: Color, error: Color): Color = when {
    fraction < 0.4f -> error
    fraction < 0.6f -> Color(0xFFF59E0B)
    fraction < 0.85f -> Color(0xFF22C55E)
    else -> Color(0xFFE879F9)
}

/**
 * Fluid integer scrub bar: a thick glowing capsule that is fully slidable
 * (drag or tap anywhere) and snaps strictly to whole integers, flanked by
 * − / + steppers. Live color-morphs across pass/grade thresholds with a
 * haptic tick per integer step.
 *
 * @param value current integer value (already coerced into [0, maxValue])
 * @param maxValue upper bound of the range
 * @param onValueChange called with each snapped integer
 * @param label short caption drawn above the readout (e.g. "CT1")
 * @param suffix unit shown next to the readout (e.g. "/ 15")
 * @param presets optional quick chips shown under the bar (e.g. Pass/Avg/Full)
 */
@Composable
fun FluidMarksScrubBar(
    value: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    suffix: String = "",
    presets: List<Pair<String, Int>> = emptyList(),
    enabled: Boolean = true
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current

    val coerced = value.coerceIn(0, maxValue)
    val fraction = if (maxValue > 0) coerced.toFloat() / maxValue else 0f
    val barColor by animateColorAsState(
        targetValue = scrubColor(fraction, MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.error),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "scrubColor"
    )

    // Track last emitted integer so drags emit exactly one haptic + callback
    // per integer crossing.
    var lastEmitted by remember { mutableIntStateOf(coerced) }
    LaunchedEffect(coerced) { lastEmitted = coerced }

    fun emit(v: Int, force: Boolean = false) {
        val snapped = v.coerceIn(0, maxValue)
        if (snapped != lastEmitted) {
            lastEmitted = snapped
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        // force = explicit commit (typed value / stepper) — always delivered so a
        // literal 0 can be entered even when the bar already displays 0.
        if (force || snapped != coerced) onValueChange(snapped)
    }

    Column(modifier.fillMaxWidth()) {
        if (label.isNotEmpty() || suffix.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (label.isNotEmpty()) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (suffix.isNotEmpty()) {
                    Text(
                        suffix,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // − stepper
            ScrubStepper(
                icon = Icons.Default.Remove,
                enabled = enabled && coerced > 0,
                onClick = { emit(coerced - 1) }
            )

            // Capsule scrub track
            val trackHeight = 56.dp
            Box(
                Modifier
                    .weight(1f)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .border(
                        1.dp,
                        barColor.copy(alpha = 0.55f),
                        RoundedCornerShape(28.dp)
                    )
                    .pointerInput(enabled, maxValue) {
                        if (!enabled || maxValue <= 0) return@pointerInput
                        val widthPx = size.width.toFloat()
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            focusManager.clearFocus()
                            fun xToValue(x: Float) =
                                ((x / widthPx.coerceAtLeast(1f)) * maxValue)
                                    .roundToInt().coerceIn(0, maxValue)
                            emit(xToValue(down.position.x))
                            drag(down.id) { change ->
                                change.consume()
                                emit(xToValue(change.position.x))
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                // Fill grows with value — soft gradient tinted by threshold color.
                val fillFraction = animateFloatAsState(
                    targetValue = fraction,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "scrubFill"
                ).value
                if (fillFraction > 0.01f) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fillFraction)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        barColor.copy(alpha = 0.30f),
                                        barColor.copy(alpha = 0.12f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        // Knob riding the fill edge.
                        Box(
                            Modifier
                                .padding(end = 2.dp)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(barColor)
                        )
                    }
                }
                // Readout centered over the capsule.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScrubValueField(
                        value = coerced,
                        maxValue = maxValue,
                        enabled = enabled,
                        barColor = barColor,
                        onCommit = { v -> emit(v, force = true) }
                    )
                    if (suffix.isNotEmpty()) {
                        Text(
                            " $suffix",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // + stepper
            ScrubStepper(
                icon = Icons.Default.Add,
                enabled = enabled && coerced < maxValue,
                onClick = { emit(coerced + 1) }
            )
        }

        if (presets.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { (labelText, presetValue) ->
                    val active = coerced == presetValue.coerceIn(0, maxValue)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) barColor.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .border(
                                1.dp,
                                if (active) barColor.copy(alpha = 0.7f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = enabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                emit(presetValue)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            labelText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) barColor
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrubStepper(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                CircleShape
            )
            .clickable(enabled = enabled) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Large integer readout; tap to type a value directly. */
@Composable
private fun ScrubValueField(
    value: Int,
    maxValue: Int,
    enabled: Boolean,
    barColor: Color,
    onCommit: (Int) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value.toString()) }
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(value, focused) {
        if (!focused) text = value.toString()
    }
    LaunchedEffect(editing) {
        if (editing) runCatching { focusRequester.requestFocus() }
    }

    if (editing) {
        BasicTextField(
            value = text,
            onValueChange = { input ->
                text = input.filter(Char::isDigit).take(3)
            },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    onCommit(text.toIntOrNull() ?: value)
                    editing = false
                }
            ),
            textStyle = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold,
                color = barColor,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(barColor),
            modifier = Modifier
                .widthIn(min = 72.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (!state.isFocused) {
                        onCommit(text.toIntOrNull() ?: value)
                        editing = false
                    }
                }
                .clickable(enabled = enabled) { editing = true }
        )
    } else {
        Text(
            value.toString(),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold,
                color = barColor
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = 72.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled) {
                    text = value.toString()
                    editing = true
                }
        )
    }
}
