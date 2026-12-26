package com.collegemanager.app

import android.app.Activity
import android.Manifest
import android.app.AlarmManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.collegemanager.app.notifications.DailyReminderScheduler
import com.collegemanager.app.settings.AppSettings
import com.collegemanager.app.ui.AppViewModel
import com.collegemanager.app.ui.screens.AboutScreen
import com.collegemanager.app.ui.screens.CGPAScreen
import com.collegemanager.app.ui.screens.HelpFeedbackScreen
import com.collegemanager.app.ui.screens.MarksScreen
import com.collegemanager.app.ui.screens.PredictorScreen
import com.collegemanager.app.ui.screens.ScheduleScreen
import com.collegemanager.app.ui.screens.SettingsScreen
import com.collegemanager.app.ui.screens.SoftwareUpdateScreen
import com.collegemanager.app.ui.screens.StatsScreen
import com.collegemanager.app.ui.components.LocalOpenAbout
import com.collegemanager.app.ui.components.LocalOpenHelp
import com.collegemanager.app.ui.components.LocalOpenUpdate
import com.collegemanager.app.ui.components.LocalTopBarScrollOffset
import com.collegemanager.app.ui.theme.CollegeManagerTheme
import com.collegemanager.app.ui.theme.LocalMotion
import com.collegemanager.app.ui.theme.CyberBackdrop
import com.collegemanager.app.ui.theme.CyberBorderBrush
import com.collegemanager.app.ui.theme.LocalCyber
import com.collegemanager.app.updater.AppUpdater

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        // True edge-to-edge: never let the window resize for system bars.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Draw into the punch-hole / tall-screen cutout area.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        // Status-bar icon contrast is handled per-theme in CollegeManagerTheme.
        setContent {
            val themeMode by AppSettings.themeMode.collectAsState()
            val accentArgb by AppSettings.accentArgb.collectAsState()
            val vibrantPop by AppSettings.vibrantPop.collectAsState()
            val smooth120 by AppSettings.smooth120.collectAsState()
            val biometricLock by AppSettings.biometricLock.collectAsState()
            val appFont by AppSettings.appFont.collectAsState()
            val darkTheme = when (themeMode) {
                AppSettings.THEME_LIGHT -> false
                AppSettings.THEME_DARK, AppSettings.THEME_AMOLED,
                AppSettings.THEME_CYBER -> true
                else -> isSystemInDarkTheme()
            }
            CollegeManagerTheme(
                darkTheme = darkTheme,
                // "Dark" is now the pitch-black AMOLED scheme; system-dark also
                // resolves to it. THEME_DARK (Dim) keeps the grey Material dark.
                amoledBlack = themeMode == AppSettings.THEME_AMOLED ||
                    (themeMode == AppSettings.THEME_SYSTEM && darkTheme),
                cyberMode = themeMode == AppSettings.THEME_CYBER,
                accentArgb = accentArgb,
                appFontName = appFont,
                vibrantPop = vibrantPop,
                smoothAnimations = smooth120
            ) {
                val biometricEnabled = biometricLock
                var unlocked by remember { mutableStateOf(false) }
                var authRetry by remember { mutableIntStateOf(0) }
                val activity = LocalContext.current as? FragmentActivity

                LaunchedEffect(biometricEnabled, authRetry) {
                    if (!biometricEnabled) {
                        unlocked = true
                        return@LaunchedEffect
                    }
                    unlocked = false
                    val act = activity
                    if (act == null) {
                        unlocked = true
                        return@LaunchedEffect
                    }
                    val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    val canAuth = BiometricManager.from(act).canAuthenticate(authenticators)
                    if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
                        // No usable biometric/device credential — don't lock the user out.
                        unlocked = true
                        return@LaunchedEffect
                    }
                    BiometricPrompt(
                        act,
                        ContextCompat.getMainExecutor(act),
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(
                                result: BiometricPrompt.AuthenticationResult
                            ) {
                                unlocked = true
                            }
                        }
                    ).authenticate(
                        BiometricPrompt.PromptInfo.Builder()
                            .setTitle("Unlock College Manager")
                            .setSubtitle("Verify it's you to continue")
                            .setAllowedAuthenticators(authenticators)
                            .build()
                    )
                }

                if (!biometricEnabled || unlocked) {
                    Surface(modifier = Modifier, color = MaterialTheme.colorScheme.background) {
                        val app = LocalContext.current.applicationContext as CollegeManagerApp
                        val vm: AppViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { AppViewModel(app.repository) }
                            }
                        )
                        AppNav(vm)
                    }
                } else {
                    BiometricLockScreen(onRetry = { authRetry++ })
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
private fun BiometricLockScreen(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.Lock,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "App is locked",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Authenticate to continue",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRetry) {
            Text("Retry Authentication")
        }
    }
}

private sealed class Tab(val route: String, val label: String) {
    object Schedule : Tab("schedule", "Schedule")
    object CGPA : Tab("cgpa", "CGPA")
    object Stats : Tab("stats", "Stats")
    object Marks : Tab("marks", "Marks")
    object Predictor : Tab("predictor", "Predictor")
}

private fun iconFor(tab: Tab, selected: Boolean) = when (tab) {
    Tab.Schedule -> if (selected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
    Tab.CGPA -> if (selected) Icons.Filled.School else Icons.Outlined.School
    Tab.Stats -> Icons.Filled.Analytics
    Tab.Marks -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
    Tab.Predictor -> if (selected) Icons.Filled.Insights else Icons.Outlined.Insights
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppNav(vm: AppViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    // First-launch permission setup: a one-time bottom sheet requesting the
    // essential runtime permissions (notifications + camera), followed by the
    // exact-alarm / battery-optimization setup dialog. Never shown again once
    // promptedPermissions is set.
    val context = LocalContext.current
    val promptedPerms by AppSettings.promptedPermissions.collectAsState()
    var showPermSetup by remember { mutableStateOf(false) }
    var showPermSheet by remember { mutableStateOf(false) }

    fun missingBackgroundPerms(): Boolean {
        val am = context.getSystemService(Activity.ALARM_SERVICE) as? AlarmManager
        val pm = context.getSystemService(Activity.POWER_SERVICE) as? PowerManager
        val exactMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            am?.canScheduleExactAlarms() == false
        val batteryMissing = pm?.isIgnoringBatteryOptimizations(context.packageName) == false
        return exactMissing || batteryMissing
    }

    fun notifGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    fun cameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    fun finalizeFirstLaunch() {
        if (missingBackgroundPerms()) showPermSetup = true
        else AppSettings.setPromptedPermissions(true)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { finalizeFirstLaunch() }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        if (cameraGranted()) finalizeFirstLaunch()
        else cameraPermLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(promptedPerms) {
        if (!promptedPerms) {
            vm.refreshReminders()
            showPermSheet = true
        }
    }

    fun onPermContinue() {
        showPermSheet = false
        when {
            !notifGranted() -> notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            !cameraGranted() -> cameraPermLauncher.launch(Manifest.permission.CAMERA)
            else -> finalizeFirstLaunch()
        }
    }

    if (showPermSheet) {
        InitialPermissionsSheet(
            notifGranted = notifGranted(),
            cameraGranted = cameraGranted(),
            onContinue = { onPermContinue() },
            onSkip = {
                showPermSheet = false
                AppSettings.setPromptedPermissions(true)
            }
        )
    }

    if (showPermSetup) {
        AlertDialog(
            onDismissRequest = {
                showPermSetup = false
                AppSettings.setPromptedPermissions(true)
            },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Enable background reminders") },
            text = {
                Text(
                    "Allow exact alarms and battery optimization so your morning " +
                        "and evening attendance alerts fire on time."
                )
            },
            confirmButton = {
                Column {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val am = context.getSystemService(Activity.ALARM_SERVICE) as? AlarmManager
                        if (am?.canScheduleExactAlarms() == false) {
                            TextButton(onClick = {
                                context.startActivity(
                                    android.content.Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }) { Text("Allow exact alarms") }
                        }
                    }
                    val pm = context.getSystemService(Activity.POWER_SERVICE) as? PowerManager
                    if (pm?.isIgnoringBatteryOptimizations(context.packageName) == false) {
                        TextButton(onClick = {
                            context.startActivity(
                                android.content.Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }) { Text("Disable battery optimization") }
                    }
                    TextButton(onClick = {
                        showPermSetup = false
                        AppSettings.setPromptedPermissions(true)
                    }) { Text("Maybe Later") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPermSetup = false
                    AppSettings.setPromptedPermissions(true)
                }) { Text("Not now") }
            }
        )
    }

    // Software update: throttled auto-check on launch + one-time prompt sheet.
    val updatePrompt by AppUpdater.promptRequest.collectAsState()
    LaunchedEffect(Unit) {
        try { AppUpdater.maybeAutoCheck(context) } catch (e: Exception) { }
    }
    updatePrompt?.let { tag ->
        UpdatePromptSheet(
            versionTag = tag,
            onUpdateNow = {
                AppUpdater.dismissPrompt()
                navController.navigate("software_update") { launchSingleTop = true }
            },
            onLater = { AppUpdater.dismissPrompt() },
            onSkip = {
                AppSettings.setUpdateSkippedVersion(tag.trimStart('v', 'V'))
                AppUpdater.clearPendingUpdate()
                AppUpdater.dismissPrompt()
            }
        )
    }

    // 120fps Smooth Mode: request the display's highest refresh rate while enabled.
    val smooth120 by AppSettings.smooth120.collectAsState()
    val activity = LocalContext.current as? Activity
    LaunchedEffect(smooth120) {
        val act = activity ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        val display = act.windowManager.defaultDisplay
        val attrs = act.window.attributes
        attrs.preferredDisplayModeId = if (smooth120) {
            try {
                @Suppress("DEPRECATION")
                val modes = act.windowManager.defaultDisplay.supportedModes
                modes.maxByOrNull { it.refreshRate }
                    ?.takeIf { it.refreshRate > 60f }?.modeId ?: 0
            } catch (e: Exception) {
                // Some devices/OEMs throw on display mode queries — ignore safely.
                0
            }
        } else {
            0 // 0 = let the system choose the default mode
        }
        act.window.attributes = attrs
    }

    // Evening attendance notification deep-links straight to the Stats tab
    // (attendance marking now lives there).
    val openAttendance = remember {
        activity?.intent?.getBooleanExtra(DailyReminderScheduler.EXTRA_OPEN_ATTENDANCE, false) == true
    }
    LaunchedEffect(openAttendance) {
        if (openAttendance) {
            navController.navigate(Tab.Stats.route) { launchSingleTop = true }
        }
    }

    val tabs = listOf(Tab.Schedule, Tab.CGPA, Tab.Stats, Tab.Marks, Tab.Predictor)

    // Configurable startup tab (Settings → Other → Default Startup Tab).
    val startupRoute by AppSettings.startupTab.collectAsState()
    val validRoutes = tabs.map { it.route }.toSet()
    val startRoute = startupRoute.takeIf { it in validRoutes } ?: Tab.Schedule.route

    // Keep Screen On toggle (Settings → Other).
    val keepScreenOn by AppSettings.keepScreenOn.collectAsState()
    DisposableEffect(keepScreenOn) {
        val act = activity as? Activity ?: return@DisposableEffect onDispose { }
        if (keepScreenOn) {
            act.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            act.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            act.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    val haptics = LocalHapticFeedback.current
    val openSettings = {
        navController.navigate("settings") {
            launchSingleTop = true
        }
    }

    // YouTube-style chrome auto-hide: one nested-scroll connection drives the
    // top bar, bottom bar, AND the system status bar — all via GPU translation /
    // window insets so there is zero layout jump. Compose reports NEGATIVE
    // delta when scrolling down the list (finger swiping up) and POSITIVE when
    // scrolling back up. onPostFling snaps bars to fully open/closed; everything
    // resets on every route change.
    val view = LocalView.current
    val insetsController = remember(view) {
        WindowInsetsControllerCompat((view.context as Activity).window, view).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
    val density = LocalDensity.current
    val statusBarThresholdPx = with(density) { 16.dp.toPx() }
    val statusBarHidden = remember { mutableStateOf(false) }
    val statusBarDragAccum = remember { mutableFloatStateOf(0f) }
    val bottomBarHeightPx = remember { mutableFloatStateOf(0f) }
    val bottomBarOffsetPx = remember { mutableFloatStateOf(0f) }
    val topBarOffsetPx = remember { mutableFloatStateOf(0f) }
    // statusBarsIgnoringVisibility: stable height even while the system bar is
    // hidden — hiding/showing it must never resize our layout.
    val topBarHeightPx = with(density) {
        WindowInsets.statusBarsIgnoringVisibility
            .asPaddingValues().calculateTopPadding().toPx() + 64.dp.toPx()
    }

    val chromeScrollConnection = remember(topBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val delta = available.y
                val bh = bottomBarHeightPx.floatValue
                if (bh > 0f) {
                    bottomBarOffsetPx.floatValue =
                        (bottomBarOffsetPx.floatValue - delta).coerceIn(0f, bh)
                }
                topBarOffsetPx.floatValue =
                    (topBarOffsetPx.floatValue - delta).coerceIn(0f, topBarHeightPx)

                // System status bar: ~16dp of accumulated drag before toggling
                // so tiny jitters never flicker it.
                statusBarDragAccum.floatValue += delta
                if (!statusBarHidden.value &&
                    statusBarDragAccum.floatValue < -statusBarThresholdPx
                ) {
                    statusBarHidden.value = true
                    statusBarDragAccum.floatValue = 0f
                    insetsController.hide(WindowInsetsCompat.Type.statusBars())
                } else if (statusBarHidden.value &&
                    statusBarDragAccum.floatValue > statusBarThresholdPx
                ) {
                    statusBarHidden.value = false
                    statusBarDragAccum.floatValue = 0f
                    insetsController.show(WindowInsetsCompat.Type.statusBars())
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity {
                val bh = bottomBarHeightPx.floatValue
                if (bh > 0f) {
                    val target =
                        if (bottomBarOffsetPx.floatValue > bh * 0.5f) bh else 0f
                    animate(bottomBarOffsetPx.floatValue, target) { v, _ ->
                        bottomBarOffsetPx.floatValue = v
                    }
                }
                if (topBarHeightPx > 0f) {
                    val target =
                        if (topBarOffsetPx.floatValue > topBarHeightPx * 0.5f) {
                            topBarHeightPx
                        } else 0f
                    animate(topBarOffsetPx.floatValue, target) { v, _ ->
                        topBarOffsetPx.floatValue = v
                    }
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(currentRoute) {
        animate(bottomBarOffsetPx.floatValue, 0f) { v, _ -> bottomBarOffsetPx.floatValue = v }
        animate(topBarOffsetPx.floatValue, 0f) { v, _ -> topBarOffsetPx.floatValue = v }
        if (statusBarHidden.value) {
            statusBarHidden.value = false
            insetsController.show(WindowInsetsCompat.Type.statusBars())
        }
        statusBarDragAccum.floatValue = 0f
    }

    val cyberBackdrop = LocalCyber.current
    Box(Modifier.fillMaxSize()) {
    if (cyberBackdrop) CyberBackdrop()
    CompositionLocalProvider(LocalTopBarScrollOffset provides topBarOffsetPx) {
    Scaffold(
        modifier = Modifier.nestedScroll(chromeScrollConnection),
        containerColor = if (cyberBackdrop) Color.Transparent
        else MaterialTheme.colorScheme.background,
        // Child screens own their top inset; only the bottom bar needs padding.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Bottom bar only on the 5 top-level tabs — hidden (animated) on
            // Settings/About/Help and any other sub-screen.
            val topLevelRoutes = tabs.map { it.route }
            AnimatedVisibility(
                visible = currentRoute in topLevelRoutes,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                val cyber = LocalCyber.current
                // Floating glass dock in Cyber mode; standard bar otherwise.
                val barShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationY = bottomBarOffsetPx.floatValue }
                        .onSizeChanged {
                            bottomBarHeightPx.floatValue = it.height.toFloat()
                        }
                        .then(
                            if (cyber) {
                        Modifier
                            .fillMaxWidth()
                            .clip(barShape)
                            .background(Color(0x4D000000))
                            // Top-edge-only gradient stroke: avoids corner clipping
                            // on rounded displays — no left/right/bottom border.
                            .drawBehind {
                                val r = 24.dp.toPx()
                                val w = size.width
                                val h = size.height
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(0f, r)
                                    arcTo(
                                        androidx.compose.ui.geometry.Rect(0f, 0f, 2 * r, 2 * r),
                                        180f, 90f, false
                                    )
                                    lineTo(w - r, 0f)
                                    arcTo(
                                        androidx.compose.ui.geometry.Rect(w - 2 * r, 0f, w, 2 * r),
                                        270f, 90f, false
                                    )
                                }
                                drawPath(
                                    path = path,
                                    brush = CyberBorderBrush,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                                        width = 2.5.dp.toPx()
                                    )
                                )
                            }
                    } else Modifier
                        )
                ) {
                NavigationBar(
                    containerColor = if (cyber) Color.Transparent else MaterialTheme.colorScheme.surface,
                    modifier = if (cyber) Modifier.clip(barShape) else Modifier
                ) {
                    tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                iconFor(tab, selected = currentRoute == tab.route),
                                contentDescription = tab.label
                            )
                        },
                        label = {
                            Text(
                                tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        alwaysShowLabel = false,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary
                                .copy(alpha = 0.18f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    }
                }
                }
            }
        }
    ) { padding ->
        val motion = LocalMotion.current
        CompositionLocalProvider(
            LocalOpenAbout provides {
                navController.navigate("about") { launchSingleTop = true }
            },
            LocalOpenHelp provides {
                navController.navigate("help") { launchSingleTop = true }
            },
            LocalOpenUpdate provides {
                navController.navigate("software_update") { launchSingleTop = true }
            }
        ) {
            key(startRoute) {
            NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(animationSpec = motion.navFade) },
            exitTransition = { fadeOut(animationSpec = motion.navFade) },
            popEnterTransition = { fadeIn(animationSpec = motion.navFade) },
            popExitTransition = { fadeOut(animationSpec = motion.navFade) }
        ) {
            composable(Tab.Schedule.route) { ScheduleScreen(vm, openSettings) }
            composable(Tab.CGPA.route) { CGPAScreen(vm, openSettings) }
            composable(Tab.Stats.route) { StatsScreen(vm, openSettings) }
            composable(Tab.Marks.route) { MarksScreen(vm, openSettings) }
            composable(Tab.Predictor.route) { PredictorScreen(vm, openSettings) }
            composable("settings") {
                SettingsScreen(
                    vm,
                    onBack = { navController.popBackStack() }
                )
            }
            composable("about") {
                AboutScreen(onBack = { navController.popBackStack() })
            }
            composable("software_update") {
                SoftwareUpdateScreen(onBack = { navController.popBackStack() })
            }
            composable("help") {
                HelpFeedbackScreen(onBack = { navController.popBackStack() })
            }
            }
            }
        }
    }
    }
    }
}

/** One-time "update available" sheet raised by the throttled auto-check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdatePromptSheet(
    versionTag: String,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onLater,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Update available",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "College Tracker $versionTag is ready to install",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onUpdateNow,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) { Text("Update Now", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onLater,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(24.dp)
            ) { Text("Later", fontWeight = FontWeight.SemiBold) }
            TextButton(
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Skip this version",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** First-launch permission sheet: notifications + camera, one line each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InitialPermissionsSheet(
    notifGranted: Boolean,
    cameraGranted: Boolean,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val rows = listOf(
        Triple(
            Icons.Rounded.Notifications,
            "Notifications",
            "Class reminders & attendance alerts"
        ) to notifGranted,
        Triple(
            Icons.Rounded.QrCodeScanner,
            "Camera",
            "Scan timetable QR codes"
        ) to cameraGranted
    )
    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Enable key permissions",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Recommended for reminders and QR timetable sharing. You can change these anytime in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            rows.forEach { (row, granted) ->
                val (icon, title, reason) = row
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        icon, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold)
                        Text(reason, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        if (granted) "On" else "Off",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (granted) Color(0xFF2E7D32)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Skip for now") }
                Button(
                    onClick = onContinue,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Continue") }
            }
        }
    }
}
