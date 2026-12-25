package com.collegemanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val WheelItemHeight = 38.dp

/**
 * iOS-style snap wheel: a LazyColumn that magnetically snaps to the center
 * number. Center item renders large/bold/opaque; neighbors fade + shrink
 * to simulate a 3D cylinder. Emits the settled value via [onValueChange].
 */
@Composable
fun NumberWheel(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val values = remember(range) { range.toList() }
    val itemPx = with(LocalDensity.current) { WheelItemHeight.toPx() }
    val camDistance = with(LocalDensity.current) { 14.dp.toPx() }
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = (value - range.first).coerceIn(0, values.lastIndex)
    )
    // Single derived read of layout info — items below observe this instead of
    // hitting LazyListState.layoutInfo directly during composition.
    val wheelInfo: androidx.compose.foundation.lazy.LazyListLayoutInfo by remember {
        derivedStateOf { state.layoutInfo }
    }

    // Exact center-item tracking: pick the visible item whose physical center
    // is closest to the viewport center — never firstVisibleItemIndex.
    val centerItemIndex by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val viewportCenter =
                info.viewportStartOffset + info.viewportSize.height / 2f
            info.visibleItemsInfo.minByOrNull { item ->
                abs(item.offset + item.size / 2f - viewportCenter)
            }?.index ?: -1
        }
    }
    LaunchedEffect(centerItemIndex, state.isScrollInProgress) {
        if (!state.isScrollInProgress && centerItemIndex >= 0) {
            values.getOrNull(centerItemIndex)?.let { onValueChange(it) }
        }
    }
    // Mechanical tick: micro-vibration each time a new row enters the lens.
    val tickHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(centerItemIndex) {
        if (state.isScrollInProgress) {
            tickHaptic.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
            )
        }
    }

    Box(
        modifier = modifier
            .width(56.dp)
            .height(WheelItemHeight * 3)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center
    ) {
        // center selection band
        Box(
            Modifier
                .fillMaxWidth()
                .height(WheelItemHeight)
                .align(Alignment.Center)
        )
        LazyColumn(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                vertical = WheelItemHeight
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(values, key = { _, v -> v }) { index, v ->
                // distance-based fade/scale + cylinder bow (translationX)
                // Fixed center lens: scale/color driven ONLY by physical distance
                // from the viewport center — never by touch or selection state.
                val magnifier = 1.4f
                val layoutInfo = wheelInfo
                val viewportCenter =
                    layoutInfo.viewportStartOffset + layoutInfo.viewportSize.height / 2f
                val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                val distanceFromCenter = if (itemInfo != null) {
                    abs(viewportCenter - (itemInfo.offset + itemInfo.size / 2f))
                } else Float.MAX_VALUE
                // fraction: 1.0 dead-center → 0.0 at viewport edge
                val fraction = if (distanceFromCenter == Float.MAX_VALUE) 0f else
                    (1f - (distanceFromCenter /
                        (layoutInfo.viewportSize.height / 2f).coerceAtLeast(1f))
                        .coerceIn(0f, 1f))
                val inLens = distanceFromCenter < itemPx * 0.5f
                val dist = distanceFromCenter / itemPx.coerceAtLeast(1f)
                val signedDist = if (itemInfo != null) {
                    ((itemInfo.offset + itemInfo.size / 2f) - viewportCenter) / itemPx
                } else 0f
                val alpha = (0.4f + fraction * 0.6f)
                val scale = (0.8f + fraction * (magnifier - 0.8f))
                    .coerceIn(0.8f, magnifier)
                // Cylinder bow + odometer tilt, proportional to signed distance.
                val bow = -dist.coerceAtMost(1.6f) * 14f
                val tilt = (signedDist * 30f).coerceIn(-45f, 45f)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WheelItemHeight)
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = scale
                            scaleY = scale
                            translationX = bow
                            rotationX = tilt
                            cameraDistance = camDistance
                        }
                ) {
                    Text(
                        text = v.toString(),
                        fontSize = if (inLens) 24.sp else 18.sp,
                        fontWeight = if (inLens) FontWeight.Bold else FontWeight.Normal,
                        color = if (inLens) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** Two side-by-side wheels for a two-digit value (tens + ones). */
@Composable
fun NumberWheelPair(
    value: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tensRange: IntRange? = null
) {
    val tensMax = tensRange?.last ?: (maxValue / 10).coerceAtMost(9)
    val tens = remember(value) { (value / 10).coerceIn(0, tensMax) }
    val ones = remember(value) { (value % 10).coerceIn(0, 9) }
    // Wheels scroll freely as physical dials — bounds are enforced by the
    // caller via a warning + coerce-on-save, never by mutating the list.
    Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        NumberWheel(
            value = tens,
            range = 0..tensMax,
            onValueChange = { t -> onValueChange(t * 10 + ones) }
        )
        NumberWheel(
            value = ones,
            range = 0..9,
            onValueChange = { o -> onValueChange(tens * 10 + o) }
        )
    }
}
