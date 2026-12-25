package com.collegemanager.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.collegemanager.app.ui.theme.CyberBorderBrush
import com.collegemanager.app.ui.theme.LocalCyber
import com.collegemanager.app.ui.theme.LocalMotion
import com.collegemanager.app.ui.theme.LocalTerminalMode
import com.collegemanager.app.ui.theme.LocalVibrantPop

/** Shared "live terminal log" line shown in the terminal-mode top bar. */
object TerminalBus {
    val command = kotlinx.coroutines.flow.MutableStateFlow("ls ~/")
}

/** Optional terminal-mode tab row rendered under the command header in ScreenScaffold. */
val LocalTerminalNav = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** Opens the About screen — provided by the nav host, consumed by the menu. */
val LocalOpenAbout = compositionLocalOf<(() -> Unit)?> { null }

/** Opens the Help & Feedback screen — provided by the nav host, consumed by the menu. */
val LocalOpenHelp = compositionLocalOf<(() -> Unit)?> { null }

data class OverflowAction(val label: String, val onClick: () -> Unit)

/** LazyColumn item animation driven by the active motion spec (spring or standard). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LazyItemScope.appAnimateItem(): Modifier {
    val motion = LocalMotion.current
    return Modifier.animateItem(
        fadeInSpec = motion.itemFade,
        placementSpec = motion.itemPlacement,
        fadeOutSpec = motion.itemFade
    )
}

private val CardShape = RoundedCornerShape(20.dp)
private val MenuShape = RoundedCornerShape(16.dp)

/** Standard card: bold accent border in Vibrant Pop, subtle outline in Simple mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val vibrant = LocalVibrantPop.current
    val terminal = LocalTerminalMode.current
    val cyber = LocalCyber.current
    val contentSizeSpec = LocalMotion.current.contentSize
    val border = when {
        terminal -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        cyber -> BorderStroke(1.dp, Color.Transparent) // gradient border via Modifier.border
        vibrant -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }
    val shape = if (terminal) androidx.compose.foundation.shape.RoundedCornerShape(0.dp) else CardShape
    val longPressModifier = if (onLongClick != null) {
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onLongPress = {
                    haptic.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                    )
                    onLongClick()
                }
            )
        }
    } else Modifier
    val animatedModifier = modifier
        .animateContentSize(contentSizeSpec)
        .then(longPressModifier)
        .then(
            if (cyber) Modifier.border(1.dp, CyberBorderBrush, shape) else Modifier
        )
    // Musicolet AMOLED: near-black elevated cards + hairline white border.
    val isDark = MaterialTheme.colorScheme.background == Color.Black ||
        MaterialTheme.colorScheme.surface == Color.Black || cyber
    val cardColors = when {
        cyber -> CardDefaults.outlinedCardColors(containerColor = Color.Transparent)
        isDark -> CardDefaults.outlinedCardColors(containerColor = Color(0xFF0A0A0A))
        else -> CardDefaults.outlinedCardColors()
    }
    val hairline = if (isDark && !cyber)
        BorderStroke(0.5.dp, Color(0x33FFFFFF)) else border
    val glassModifier = if (cyber) {
        animatedModifier.background(
            androidx.compose.ui.graphics.Brush.linearGradient(
                0f to Color(0x1AFFFFFF),
                1f to Color.Transparent
            ),
            shape
        )
    } else animatedModifier
    if (onClick != null) {
        OutlinedCard(
            onClick = onClick,
            shape = shape,
            border = hairline,
            colors = cardColors,
            modifier = glassModifier,
            content = content
        )
    } else {
        OutlinedCard(
            shape = shape,
            border = hairline,
            colors = cardColors,
            modifier = glassModifier,
            content = content
        )
    }
}

/** DropdownMenu themed to match Vibrant Pop / Simple styling. */
@Composable
fun ThemedDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val vibrant = LocalVibrantPop.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = MenuShape,
        containerColor = if (vibrant) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (vibrant) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        } else {
            null
        },
        content = content
    )
}

/**
 * Scaffold with a compact TopAppBar and three-dot overflow menu.
 * Custom headers (e.g. greeting + date) belong in the scrollable content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    overflowActions: List<OverflowAction> = emptyList(),
    floatingActionButton: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    val terminal = LocalTerminalMode.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Screens handle their own top inset via the header's statusBarsPadding —
        // zeroing content insets prevents the double status-bar gap.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (terminal) {
                // CRT-style prompt bar: > command_ with a blinking cursor,
                // plus a terminal multiplexer tab row underneath.
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (overflowActions.isNotEmpty()) {
                                ProfileSheetMenu(overflowActions)
                            }
                            val terminalCmd by TerminalBus.command.collectAsState()
                            TypewriterText(
                                "> $terminalCmd",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            BlinkingCursor()
                            Spacer(Modifier.weight(1f))
                        }
                        LocalTerminalNav.current?.invoke()
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        )
                    }
                }
            } else {
                // Compact custom header: only clears the status bar, no TopAppBar gap.
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(64.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (overflowActions.isNotEmpty()) {
                            ProfileSheetMenu(overflowActions)
                        }
                    }
                }
            }
        },
        floatingActionButton = { floatingActionButton?.invoke() }
    ) { padding -> content(padding) }
}

/** Three-dot menu for individual cards. */
@Composable
private fun menuIconFor(label: String): ImageVector = when {
    label.contains("Setting", true) -> Icons.Default.Settings
    label.contains("Donate", true) -> Icons.Default.Favorite
    label.contains("About", true) -> Icons.Outlined.Info
    label.contains("Help", true) || label.contains("Feedback", true) ->
        Icons.AutoMirrored.Filled.Message
    else -> Icons.Filled.Menu
}

/** Frosted glass dropdown with neon border + icon rows (cyber aesthetic). */
@Composable
fun PremiumOverflowMenu(actions: List<OverflowAction>) {
    val cyber = LocalCyber.current
    Box {
        var expanded by remember { mutableStateOf(false) }
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Filled.Menu,
                contentDescription = "Dashboard",
                tint = if (cyber) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = if (cyber) Color(0xF210141B)
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .border(
                    1.dp,
                    if (cyber) CyberBorderBrush
                    else androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.colorScheme.outlineVariant
                        )
                    ),
                    RoundedCornerShape(16.dp)
                )
                .widthIn(min = 200.dp)
        ) {
            actions.forEach { action ->
                val icon = menuIconFor(action.label)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            expanded = false
                            action.onClick()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (action.label.contains("Donate", true)) Color(0xFFE0115F)
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        action.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** ColorOS-style press physics: scale down on press, spring back on release. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.bouncyClick(
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    var isPressed by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.5f,
            stiffness = 1000f // high stiffness: instant 120fps reaction
        ),
        label = "bouncyClick"
    )
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    isPressed = true
                    tryAwaitRelease()
                    isPressed = false
                },
                onLongPress = {
                    haptic.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                    )
                    onLongClick?.invoke()
                },
                onTap = { onClick() }
            )
        }
}

/** Premium dashboard icon → anchored AMOLED DropdownMenu (Settings/Donate/About/Help). */
@Composable
fun ProfileSheetMenu(actions: List<OverflowAction>) {
    val cyber = LocalCyber.current
    var expanded by remember { mutableStateOf(false) }
    var donateOpen by remember { mutableStateOf(false) }
    val openAbout = LocalOpenAbout.current
    val openHelp = LocalOpenHelp.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // Icon tilts 45° (grid → diamond) while the menu is open; stiff spring snap.
    val iconRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.7f,
            stiffness = 600f
        ),
        label = "MenuIconRotation"
    )

    Box {
        // Sleek geometric dashboard trigger.
        Box(
            Modifier
                .size(36.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(
                    if (cyber) Color(0x26FFFFFF)
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .border(
                    1.dp,
                    if (cyber) CyberBorderBrush
                    else androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.colorScheme.outlineVariant
                        )
                    ),
                    androidx.compose.foundation.shape.CircleShape
                )
                .clickable {
                    haptics.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                    )
                    expanded = true
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Dashboard,
                contentDescription = "Menu",
                tint = if (cyber) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = iconRotation }
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = if (androidx.compose.foundation.isSystemInDarkTheme())
                Color(0xFF050505) else MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .width(200.dp)
                .border(
                    0.5.dp,
                    if (cyber) CyberBorderBrush
                    else androidx.compose.ui.graphics.SolidColor(Color(0x33FFFFFF)),
                    RoundedCornerShape(16.dp)
                )
        ) {
            val items = listOf(
                Triple("Settings", Icons.Default.Settings, false),
                Triple("Donate", Icons.Default.Favorite, true),
                Triple("About", Icons.Outlined.Info, false),
                Triple("Help / Feedback", Icons.AutoMirrored.Filled.Message, false)
            )
            items.forEach { (label, icon, isDonate) ->
                val action = actions.firstOrNull {
                    it.label.contains(label.substringBefore(" /"), true)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .bouncyClick {
                            expanded = false
                            if (label == "Donate" && action == null) {
                                donateOpen = true
                            } else if (label == "About" && action == null) {
                                openAbout?.invoke()
                            } else if (label.startsWith("Help") && action == null) {
                                openHelp?.invoke()
                            } else {
                                action?.onClick?.invoke()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isDonate) Color(0xFFE0115F)
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    if (donateOpen) {
        DonateSheet(onDismiss = { donateOpen = false })
    }
}

/** UPI donate bottom sheet: amount pills + UPI deep link (ID stays hidden). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DonateSheet(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val cyber = LocalCyber.current
    var amount by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf(false) }

    fun pay() {
        val uri = android.net.Uri.Builder()
            .scheme("upi").authority("pay")
            .appendQueryParameter("pa", "6393872851@ybl")
            .appendQueryParameter("pn", "Aman")
            .appendQueryParameter("tn", "App Support")
            .appendQueryParameter("cu", "INR")
            .apply {
                if (amount.isNotBlank()) appendQueryParameter("am", amount)
            }
            .build()
        try {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                    .let { android.content.Intent.createChooser(it, "Pay with UPI") }
            )
        } catch (e: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(
                context, "No UPI app found on this device.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero badge
            Box(
                Modifier
                    .size(64.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(
                        if (cyber) Color(0x26FFFFFF)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    )
                    .border(
                        1.dp,
                        if (cyber) CyberBorderBrush
                        else androidx.compose.ui.graphics.SolidColor(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        ),
                        androidx.compose.foundation.shape.CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = if (cyber) MaterialTheme.colorScheme.primary
                    else Color(0xFFE0115F),
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Support College Tracker",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
            Text(
                "Keep the app ad-free and actively maintained.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))

            // Amount pills
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("29", "49", "99").forEach { v ->
                    val sel = !custom && amount == v
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .border(
                                1.5.dp,
                                if (sel) MaterialTheme.colorScheme.primary
                                else Color.Transparent,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                haptics.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                                )
                                custom = false
                                amount = v
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "₹$v",
                            fontWeight = if (sel) androidx.compose.ui.text.font.FontWeight.Bold
                            else androidx.compose.ui.text.font.FontWeight.Normal,
                            color = if (sel) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                val sel = custom
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .border(
                            1.5.dp,
                            if (sel) MaterialTheme.colorScheme.primary
                            else Color.Transparent,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            haptics.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                            )
                            custom = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Custom",
                        fontWeight = if (sel) androidx.compose.ui.text.font.FontWeight.Bold
                        else androidx.compose.ui.text.font.FontWeight.Normal,
                        color = if (sel) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(visible = custom) {
                Row(
                    Modifier
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("₹", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    androidx.compose.foundation.text.BasicTextField(
                        value = amount,
                        onValueChange = {
                            if (it.length <= 6 && it.all { c -> c.isDigit() }) amount = it
                        },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.padding(start = 6.dp).width(90.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // Primary CTA — disabled until a valid amount (>= ₹29) is chosen.
            val amountValue = amount.toIntOrNull() ?: 0
            val validAmount = if (custom) amountValue >= 29 else amount.isNotBlank()
            val ctaBrush = if (cyber) CyberBorderBrush
            else androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
            )
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (validAmount) ctaBrush
                        else androidx.compose.ui.graphics.SolidColor(
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    .clickable(enabled = validAmount) {
                        haptics.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                        )
                        pay()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (amount.isNotBlank()) "Donate ₹$amount via UPI" else "Donate via UPI",
                    color = if (validAmount) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (custom && amount.isNotBlank() && amountValue < 29) {
                Text(
                    "Minimum donation amount is ₹29",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "100% secure • Redirects to your UPI app",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ItemOverflowMenu(actions: List<OverflowAction>) {
    Box {
        var expanded by remember { mutableStateOf(false) }
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Item options")
        }
        ThemedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = { expanded = false; action.onClick() }
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector = Icons.Outlined.Info,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    if (LocalTerminalMode.current) {
        Column(
            modifier = modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "> NO_DATA_FOUND_",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            BlinkingCursor()
        }
        return
    }
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------- Terminal-mode widgets ----------

/** Blinking block cursor — fades in/out every ~500ms like a CRT terminal. */
@Composable
fun BlinkingCursor(
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "cursor")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(500),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "cursorAlpha"
    )
    Text("█", color = color.copy(alpha = alpha), modifier = modifier)
}

/** Types text out character-by-character, ~18ms per char — instant CRT feel. */
@Composable
fun TypewriterText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: androidx.compose.ui.graphics.Color = Color.Unspecified
) {
    var visible by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        visible = 0
        while (visible < text.length) {
            kotlinx.coroutines.delay(18)
            visible++
        }
    }
    Text(text.take(visible), modifier = modifier, style = style, color = color)
}

/** ASCII progress bar: [██████░░░░] 60% */
@Composable
fun AsciiProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary
) {
    val clamped = progress.coerceIn(0f, 1f)
    val filled = (clamped * 10f).roundToInt()
    val bar = "█".repeat(filled) + "░".repeat(10 - filled)
    Text(
        "[$bar] ${(clamped * 100).toInt()}%",
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
    )
}

/**
 * Drop-in replacement for LinearProgressIndicator:
 * renders an ASCII bar in terminal mode, the standard M3 indicator otherwise.
 */
@Composable
fun ThemedProgress(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    trackColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceVariant
) {
    if (LocalTerminalMode.current) {
        AsciiProgress(progress = progress(), modifier = modifier, color = color)
    } else {
        LinearProgressIndicator(
            progress = progress,
            color = color,
            trackColor = trackColor,
            modifier = modifier
        )
    }
}

/** Long-press customization panel: accent color, underline, font style. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizationSheet(
    title: String,
    initial: com.collegemanager.app.settings.AppSettings.ItemStyle,
    onSave: (com.collegemanager.app.settings.AppSettings.ItemStyle) -> Unit,
    onDismiss: () -> Unit
) {
    var colorArgb by remember { mutableIntStateOf(initial.colorArgb) }
    var underline by remember { mutableStateOf(initial.underline) }
    var fontStyle by remember { mutableIntStateOf(initial.fontStyle) }
    var fontName by remember { mutableStateOf(initial.fontName) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                "Customize — $title",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )

            Text(
                "Text color",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModernColorSlider(selectedArgb = colorArgb) { colorArgb = it }
                Spacer(Modifier.width(10.dp))
                // Reset to theme default.
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            if (colorArgb == 0) 2.dp else 1.dp,
                            if (colorArgb == 0) MaterialTheme.colorScheme.primary
                            else Color(0x33FFFFFF),
                            androidx.compose.foundation.shape.CircleShape
                        )
                        .bouncyClick { colorArgb = 0 },
                    contentAlignment = Alignment.Center
                ) {
                    Text("A", style = MaterialTheme.typography.labelSmall)
                }
            }

            ListItem(
                headlineContent = { Text("Underline") },
                trailingContent = {
                    Switch(checked = underline, onCheckedChange = { underline = it })
                },
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Text(
                "Font style",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Row(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Normal", "Italic", "Bold").forEachIndexed { i, label ->
                    val selected = fontStyle == i
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .bouncyClick { fontStyle = i }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            label,
                            fontStyle = if (i == 1)
                                androidx.compose.ui.text.font.FontStyle.Italic
                            else androidx.compose.ui.text.font.FontStyle.Normal,
                            fontWeight = if (i == 2)
                                androidx.compose.ui.text.font.FontWeight.Bold
                            else androidx.compose.ui.text.font.FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Text(
                "Font",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            LazyRow(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FontChip("Default", selected = fontName.isEmpty(),
                        family = null) { fontName = "" }
                }
                items(GOOGLE_FONT_NAMES.size) { i ->
                    val name = GOOGLE_FONT_NAMES[i]
                    FontChip(name, selected = fontName == name,
                        family = googleFontFamily(name)) { fontName = name }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    onSave(com.collegemanager.app.settings.AppSettings.ItemStyle(
                        colorArgb, underline, fontStyle, fontName))
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) { Text("Save") }
        }
    }
}

// ---------- Downloadable Google Fonts ----------

private val googleFontProvider = androidx.compose.ui.text.googlefonts.GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = com.collegemanager.app.R.array.com_google_android_gms_fonts_certs
)

val GOOGLE_FONT_NAMES = listOf(
    "Inter", "Poppins", "Montserrat", "Lato", "Roboto",
    "Oswald", "Raleway", "Nunito", "Ubuntu", "Playfair Display",
    "Rubik", "Work Sans", "Quicksand", "Karla", "Josefin Sans"
)

/** Downloadable Google Font family (fetched at runtime, ~zero APK cost). */
fun googleFontFamily(name: String): androidx.compose.ui.text.font.FontFamily =
    androidx.compose.ui.text.font.FontFamily(
        androidx.compose.ui.text.googlefonts.Font(
            googleFont = androidx.compose.ui.text.googlefonts.GoogleFont(name),
            fontProvider = googleFontProvider
        )
    )

// ---------- Modern color spectrum slider ----------

/** Horizontal sweeping-spectrum color picker for the customization sheet. */
@Composable
fun ModernColorSlider(
    selectedArgb: Int,
    onColorSelected: (Int) -> Unit
) {
    val spectrum = listOf(
        androidx.compose.ui.graphics.Color.Red,
        androidx.compose.ui.graphics.Color.Magenta,
        androidx.compose.ui.graphics.Color.Blue,
        androidx.compose.ui.graphics.Color.Cyan,
        androidx.compose.ui.graphics.Color.Green,
        androidx.compose.ui.graphics.Color.Yellow,
        androidx.compose.ui.graphics.Color.Red
    )
    var sliderPos by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(selectedArgb) {
        if (selectedArgb != 0) {
            val target = androidx.compose.ui.graphics.Color(selectedArgb)
            // Find spectrum index minimizing RGB distance.
            var best = 0
            var bestDist = Float.MAX_VALUE
            spectrum.forEachIndexed { i, sc ->
                val d = (sc.red - target.red).let { it * it } +
                    (sc.green - target.green).let { it * it } +
                    (sc.blue - target.blue).let { it * it }
                if (d < bestDist) { bestDist = d; best = i }
            }
            sliderPos = best / (spectrum.size - 1f)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(spectrum)
            )
            .pointerInput(Unit) {
        detectHorizontalDragGestures { change, _ ->
                    val w = size.width.coerceAtLeast(1)
                    sliderPos = (change.position.x / w).coerceIn(0f, 1f)
                    // Interpolate between spectrum stops.
                    val scaled = sliderPos * (spectrum.size - 1)
                    val i0 = scaled.toInt().coerceIn(0, spectrum.size - 2)
                    val f = scaled - i0
                    val c = androidx.compose.ui.graphics.lerp(
                        spectrum[i0], spectrum[i0 + 1], f
                    )
                    onColorSelected(
                        (c.alpha * 255).toInt().shl(24) or
                            (c.red * 255).toInt().shl(16) or
                            (c.green * 255).toInt().shl(8) or
                            (c.blue * 255).toInt()
                    )
                }
            }
    ) {
        // White thumb ring at slider position.
        val thumbSize = 28.dp
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    IntOffset(
                        (sliderPos * (constraints.maxWidth - thumbSize.roundToPx()))
                            .toInt().coerceIn(0, constraints.maxWidth - thumbSize.roundToPx()),
                        0
                    )
                }
                .size(thumbSize)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(androidx.compose.ui.graphics.Color.White)
                .border(3.dp, androidx.compose.ui.graphics.Color.Black, androidx.compose.foundation.shape.CircleShape)
        )
    }
}

// ---------- OxygenOS-style settings row ----------

/** Grouped-card settings row with a colorful leading icon + chevron. */
@Composable
fun SettingsRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBgColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    supporting: String? = null
) {
    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClick { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDark) {
            // AMOLED: colorful OxygenOS icon box.
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        iconBgColor.copy(alpha = 0.15f),
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconBgColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            // Light: plain Material icon.
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
            )
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (isDark) Color.DarkGray else Color.LightGray
        )
    }
}

/** Font preview chip inside CustomizationSheet — renders in its own typeface. */
@Composable
private fun FontChip(
    name: String,
    selected: Boolean,
    family: androidx.compose.ui.text.font.FontFamily?,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .bouncyClick { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            name,
            fontFamily = family,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}
