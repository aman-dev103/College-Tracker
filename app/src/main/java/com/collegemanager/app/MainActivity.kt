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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.collegemanager.app.ui.screens.StatsScreen
import com.collegemanager.app.ui.components.LocalOpenAbout
import com.collegemanager.app.ui.components.LocalOpenHelp
import com.collegemanager.app.ui.components.LocalTerminalNav
import com.collegemanager.app.ui.components.TerminalBus
import com.collegemanager.app.ui.theme.CollegeManagerTheme
import com.collegemanager.app.ui.theme.LocalMotion
import com.collegemanager.app.ui.theme.CyberBackdrop
import com.collegemanager.app.ui.theme.CyberBorderBrush
import com.collegemanager.app.ui.theme.LocalCyber
import com.collegemanager.app.ui.theme.LocalTerminalMode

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
            val terminalMode by AppSettings.terminalMode.collectAsState()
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
                smoothAnimations = smooth120,
                terminalMode = terminalMode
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(vm: AppViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    // First-launch permission setup: runtime notification permission, then a
    // one-time setup dialog for exact alarms + battery optimization.
    val context = LocalContext.current
    val promptedPerms by AppSettings.promptedPermissions.collectAsState()
    var showPermSetup by remember { mutableStateOf(false) }

    fun missingBackgroundPerms(): Boolean {
        val am = context.getSystemService(Activity.ALARM_SERVICE) as? AlarmManager
        val pm = context.getSystemService(Activity.POWER_SERVICE) as? PowerManager
        val exactMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            am?.canScheduleExactAlarms() == false
        val batteryMissing = pm?.isIgnoringBatteryOptimizations(context.packageName) == false
        return exactMissing || batteryMissing
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        if (missingBackgroundPerms()) showPermSetup = true
        else AppSettings.setPromptedPermissions(true)
    }

    LaunchedEffect(promptedPerms) {
        if (promptedPerms) return@LaunchedEffect
        vm.refreshReminders()
        val notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (!notifGranted) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (missingBackgroundPerms()) {
            showPermSetup = true
        } else {
            AppSettings.setPromptedPermissions(true)
        }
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

    val cyberBackdrop = LocalCyber.current
    Box(Modifier.fillMaxSize()) {
    if (cyberBackdrop) CyberBackdrop()
    Scaffold(
        containerColor = if (cyberBackdrop) Color.Transparent
        else MaterialTheme.colorScheme.background,
        // Child screens own their top inset; only the bottom bar needs padding.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Bottom bar only on the 5 top-level tabs — hidden (animated) on
            // Settings/About/Help and any other sub-screen. Terminal mode has
            // no bottom bar at all (top tab row instead).
            val topLevelRoutes = tabs.map { it.route }
            AnimatedVisibility(
                visible = !LocalTerminalMode.current &&
                    currentRoute in topLevelRoutes,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                val cyber = LocalCyber.current
                // Floating glass dock in Cyber mode; standard bar otherwise.
                val barShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                Box(
                    modifier = if (cyber) {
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
        val terminal = LocalTerminalMode.current
        CompositionLocalProvider(
            LocalTerminalNav provides {
                if (terminal) {
                    TerminalTabBar(tabs, currentRoute, navController)
                }
            },
            LocalOpenAbout provides {
                navController.navigate("about") { launchSingleTop = true }
            },
            LocalOpenHelp provides {
                navController.navigate("help") { launchSingleTop = true }
            }
        ) {
            key(startRoute) {
            NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier
                .padding(padding)
                .then(
                    if (terminal) {
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    } else Modifier
                ),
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
                SettingsScreen(vm, onBack = { navController.popBackStack() })
            }
            composable("about") {
                AboutScreen(onBack = { navController.popBackStack() })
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

/** Terminal-mode tab bar: a horizontally scrollable multiplexer-style tab row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TerminalTabBar(
    tabs: List<Tab>,
    currentRoute: String?,
    navController: androidx.navigation.NavHostController
) {
    val haptics = LocalHapticFeedback.current
    ScrollableTabRow(
        selectedTabIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary,
        edgePadding = 8.dp,
        indicator = {},
        divider = {}
    ) {
        tabs.forEachIndexed { index, tab ->
            Tab(
                selected = currentRoute == tab.route,
                onClick = {
                    TerminalBus.command.value = "cd ~/${tab.route}"
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                text = {
                    Text(
                        "[${index + 1}:${tab.label.take(5).uppercase()}]",
                        maxLines = 1,
                        softWrap = false,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (currentRoute == tab.route) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    }
}
