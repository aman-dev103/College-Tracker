package com.collegemanager.app.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

/**
 * Odometer-style rolling number: each digit slides vertically (direction-aware)
 * with a fade when [text] changes; decimals, separators and % stay static.
 * Falls back to a plain [Text] when the system animator scale is 0
 * (reduced-motion / animations disabled).
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun RollingNumberText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified
) {
    val context = LocalContext.current
    // Animator scale 0 = system animations off → render static text.
    val animationsOff = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
    }
    if (animationsOff || text.isEmpty()) {
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing
        )
        return
    }
    Row(modifier = modifier) {
        text.forEachIndexed { i, ch ->
            if (ch.isDigit()) {
                RollingDigit(
                    digit = ch,
                    style = style,
                    color = color,
                    fontWeight = fontWeight,
                    letterSpacing = letterSpacing
                )
            } else {
                Text(
                    text = ch.toString(),
                    style = style,
                    color = color,
                    fontWeight = fontWeight,
                    letterSpacing = letterSpacing
                )
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun RollingDigit(
    digit: Char,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight?,
    letterSpacing: TextUnit
) {
    AnimatedContent(
        targetState = digit,
        transitionSpec = {
            val rollUp = targetState > initialState
            val enter = if (rollUp) {
                slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it }
            } else {
                slideInVertically(tween(280, easing = FastOutSlowInEasing)) { -it }
            } + fadeIn(tween(160))
            val exit = if (rollUp) {
                slideOutVertically(tween(280, easing = FastOutSlowInEasing)) { -it }
            } else {
                slideOutVertically(tween(280, easing = FastOutSlowInEasing)) { it }
            } + fadeOut(tween(160))
            enter togetherWith exit
        },
        label = "rollingDigit"
    ) { d ->
        Text(
            text = d.toString(),
            style = style,
            color = color,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing
        )
    }
}
