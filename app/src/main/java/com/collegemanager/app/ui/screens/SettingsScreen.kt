package com.collegemanager.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collegemanager.app.R
import com.collegemanager.app.settings.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.collegemanager.app.ui.AppViewModel
import androidx.compose.animation.AnimatedVisibility
import com.collegemanager.app.ui.components.AppCard
import com.collegemanager.app.ui.components.bouncyClick
import kotlin.math.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val themeMode by AppSettings.themeMode.collectAsState()
    val accentArgb by AppSettings.accentArgb.collectAsState()
    val vibrantPop by AppSettings.vibrantPop.collectAsState()
    val notificationsEnabled by AppSettings.notificationsEnabled.collectAsState()
    val targetCgpa by AppSettings.targetCgpa.collectAsState()
    val smooth120 by AppSettings.smooth120.collectAsState()
    val autoMute by AppSettings.autoMute.collectAsState()
    val biometricLock by AppSettings.biometricLock.collectAsState()
    val marksStructure by AppSettings.marksStructure.collectAsState()
    val terminalMode by AppSettings.terminalMode.collectAsState()
    val appFont by AppSettings.appFont.collectAsState()
    val predictorFinalMax by AppSettings.predictorFinalMax.collectAsState()
    val predictorTarget1 by AppSettings.predictorTarget1.collectAsState()
    val predictorTarget2 by AppSettings.predictorTarget2.collectAsState()
    val startupTab by AppSettings.startupTab.collectAsState()
    val timeFormat24h by AppSettings.timeFormat24h.collectAsState()
    val firstDayOfWeek by AppSettings.firstDayOfWeek.collectAsState()
    val festivalGreetings by AppSettings.festivalGreetings.collectAsState()
    val confirmBeforeDelete by AppSettings.confirmBeforeDelete.collectAsState()
    val keepScreenOn by AppSettings.keepScreenOn.collectAsState()
    val hapticsEnabled by AppSettings.hapticsEnabled.collectAsState()
    val hapticsIntensity by AppSettings.hapticsIntensity.collectAsState()
    var showMarksStructureDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var permTick by remember { mutableIntStateOf(0) } // re-reads permission state on return
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permTick++
        // If the OS denied or suppressed the dialog, deep-link to the app's
        // notification settings so the user can enable it manually.
        if (!granted && android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                    ).putExtra(
                        android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) { }
        }
    }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // ---- Backup / storage state ----
    val allSubjects by vm.subjects.collectAsState()
    val allAttendance by vm.attendance.collectAsState()
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showStartupTabDialog by remember { mutableStateOf(false) }
    var storageTick by remember { mutableIntStateOf(0) }

    fun dirSize(f: java.io.File): Long =
        if (f.isDirectory) f.listFiles()?.sumOf { dirSize(it) } ?: 0L else f.length()

    val storageInfo = remember(storageTick) {
        val dbFile = context.getDatabasePath("college_manager.db")
        val dbSize = if (dbFile.exists()) dbFile.length() else 0L
        val cacheSize = dirSize(context.cacheDir)
        "DB: ${fmtBytes(dbSize)} • Cache: ${fmtBytes(cacheSize)}"
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val json = vm.exportBackup()
                    context.contentResolver.openOutputStream(it)?.use { w ->
                        w.write(json.toByteArray())
                    }
                    android.widget.Toast.makeText(
                        context, "Backup exported", android.widget.Toast.LENGTH_SHORT
                    ).show()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        context, "Export failed: ${e.message}", android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val text = context.contentResolver.openInputStream(it)
                        ?.bufferedReader()?.use { r -> r.readText() }
                    if (text != null) pendingImportJson = text
                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        context, "Couldn't read file", android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let {
            scope.launch {
                try {
                    val sb = StringBuilder("Subject,Attended,Total,Percentage\n")
                    allSubjects.forEach { s ->
                        val recs = allAttendance.filter { a -> a.subjectId == s.id }
                        val att = recs.count { r -> r.status == "PRESENT" }
                        val pct = if (recs.isEmpty()) 0.0
                        else att * 100.0 / recs.size
                        sb.append("\"${s.name.replace("\"", "\"\"")}\",$att,${recs.size},${"%.1f".format(pct)}\n")
                    }
                    context.contentResolver.openOutputStream(it)?.use { w ->
                        w.write(sb.toString().toByteArray())
                    }
                    android.widget.Toast.makeText(
                        context, "CSV exported", android.widget.Toast.LENGTH_SHORT
                    ).show()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        context, "Export failed: ${e.message}", android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    var showColorDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
        ) {
            SettingsSection("Appearance") {
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = {
                        Text(
                            when (themeMode) {
                                AppSettings.THEME_LIGHT -> "Light"
                                AppSettings.THEME_DARK -> "Dim"
                                AppSettings.THEME_AMOLED -> "Dark"
                                AppSettings.THEME_CYBER -> "Cyber Glass"
                                else -> "System default"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showThemeDialog = true
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("App Font") },
                    supportingContent = {
                        Text(
                            appFont.ifEmpty { "System default" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showFontDialog = true
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SettingsSwitchRow(
                    title = "Vibrant Pop",
                    subtitle = "Bold accent borders and neon ripples",
                    checked = vibrantPop,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppSettings.setVibrantPop(it)
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                val preview = if (accentArgb == AppSettings.ACCENT_DYNAMIC)
                    MaterialTheme.colorScheme.primary else Color(accentArgb)
                ListItem(
                    modifier = Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showColorDialog = true
                    },
                    leadingContent = {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(preview)
                                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        )
                    },
                    headlineContent = { Text("Theme Color") },
                    supportingContent = {
                        Text(
                            if (accentArgb == AppSettings.ACCENT_DYNAMIC) "Dynamic Material You"
                            else "Custom accent — tap to change",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (accentArgb == AppSettings.ACCENT_DYNAMIC &&
                            android.os.Build.VERSION.SDK_INT < 31
                        ) {
                            Text(
                                "Dynamic color requires Android 12+; a default accent is used.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SettingsSwitchRow(
                    title = "Advanced Terminal Mode",
                    subtitle = "Modern monospace developer interface",
                    checked = terminalMode,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        AppSettings.setTerminalMode(it)
                    }
                )
            }


            SettingsSection("Notifications") {
                SettingsSwitchRow(
                    title = "Daily reminders",
                    subtitle = "Morning class summary and evening attendance prompt",
                    checked = notificationsEnabled,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppSettings.setNotificationsEnabled(it)
                        vm.refreshReminders()
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SettingsSwitchRow(
                    title = "Auto-mute during classes",
                    subtitle = "Silences the ringer while a class is in session",
                    checked = autoMute,
                    onCheckedChange = { enabled ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppSettings.setAutoMute(enabled)
                        if (enabled) {
                            val nm = context.getSystemService(
                                android.app.NotificationManager::class.java
                            )
                            if (!nm.isNotificationPolicyAccessGranted()) {
                                try {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (e: Exception) { }
                            }
                        }
                        vm.refreshReminders()
                    }
                )
            }

            SettingsSection("Security") {
                SettingsSwitchRow(
                    title = "Require biometrics",
                    subtitle = "Fingerprint or device PIN required to open the app",
                    checked = biometricLock,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppSettings.setBiometricLock(it)
                    }
                )
            }

            SettingsSection("Academics") {
                ListItem(
                    modifier = Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showMarksStructureDialog = true
                    },
                    headlineContent = { Text("Marks Structure") },
                    supportingContent = {
                        Text(
                            if (marksStructure == AppSettings.MARKS_COMBINED)
                                "Combined — Internals (40) + Final"
                            else "Detailed — CT1 (15) + CT2 (15) + IA (10) + Final",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("Target CGPA") },
                    supportingContent = {
                        Text(
                            "%.1f — used as the default goal in the Predictor tab."
                                .format(targetCgpa),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = targetCgpa,
                            onValueChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AppSettings.setTargetCgpa(it)
                            },
                            valueRange = 6.0f..10.0f,
                            steps = 7
                        )
                    }
                )
            }

            SettingsSection("Predictor") {
                ListItem(
                    headlineContent = { Text("Final Exam Max") },
                    supportingContent = {
                        Text(
                            "$predictorFinalMax marks — total = 40 + $predictorFinalMax",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = predictorFinalMax.toFloat(),
                            onValueChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AppSettings.setPredictorFinalMax(it.toInt())
                            },
                            valueRange = 40f..100f,
                            steps = 11
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("Target 1") },
                    supportingContent = {
                        Text(
                            "${predictorTarget1.toInt()}% overall",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = predictorTarget1,
                            onValueChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AppSettings.setPredictorTarget1(it)
                            },
                            valueRange = 50f..100f
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("Target 2") },
                    supportingContent = {
                        Text(
                            "${predictorTarget2.toInt()}% overall",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = predictorTarget2,
                            onValueChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AppSettings.setPredictorTarget2(it)
                            },
                            valueRange = 50f..100f
                        )
                    }
                )
            }

            SettingsSection("Permissions") {
                val notifGranted = permTick.let {
                    android.os.Build.VERSION.SDK_INT < 33 ||
                        ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.POST_NOTIFICATIONS
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                }
                PermissionRow(
                    title = "Notifications",
                    subtitle = if (notifGranted) "Granted" else "Required for class reminders",
                    granted = notifGranted
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (!notifGranted) {
                        // Bypass the system permission dialog entirely — deep-link
                        // straight to this app's notification settings page.
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                ).putExtra(
                                    android.provider.Settings.EXTRA_APP_PACKAGE,
                                    context.packageName
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: android.content.ActivityNotFoundException) {
                            try {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:${context.packageName}")
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (e2: Exception) { }
                        } catch (e: Exception) { }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                val exactGranted = permTick.let {
                    try {
                        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
                            true // exact-alarm permission doesn't exist below API 31
                        } else {
                            val am = context.getSystemService(android.app.AlarmManager::class.java)
                            am == null || am.canScheduleExactAlarms()
                        }
                    } catch (e: Throwable) { true }
                }
                PermissionRow(
                    title = "Exact alarms",
                    subtitle = if (exactGranted) "Granted" else "Needed for on-time reminders",
                    granted = exactGranted
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (!exactGranted) {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    android.net.Uri.parse("package:${context.packageName}")
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) { }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                val dndGranted = permTick.let {
                    try {
                        val nm = context.getSystemService(android.app.NotificationManager::class.java)
                        nm?.isNotificationPolicyAccessGranted() == true
                    } catch (e: Exception) { false }
                }
                PermissionRow(
                    title = "Do Not Disturb access",
                    subtitle = if (dndGranted) "Granted" else "Needed for auto-mute during class",
                    granted = dndGranted
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (!dndGranted) {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) { }
                    }
                }
            }

            SettingsSection("Haptics & Feedback") {
                SettingsSwitchRow(
                    title = "Haptic feedback",
                    subtitle = "Vibration on taps, navigation and actions",
                    checked = hapticsEnabled,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppSettings.setHapticsEnabled(it)
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("Intensity") },
                    supportingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Light", "Medium", "Heavy").forEachIndexed { index, label ->
                                FilterChip(
                                    selected = hapticsIntensity == index,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        AppSettings.setHapticsIntensity(index)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                )
            }

            SettingsSection("Performance") {
                SettingsSwitchRow(
                    title = "120fps Smooth Animations",
                    subtitle = "Requests the highest display refresh rate and uses bouncy spring animations",
                    checked = smooth120,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppSettings.setSmooth120(it)
                    }
                )
            }

            // Developer / Debug: instant notification test triggers.
            SettingsSection("Developer / Debug") {
                ListItem(
                    headlineContent = { Text("Test Morning Notification") },
                    supportingContent = {
                        Text(
                            "Posts the expandable schedule summary instantly",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val app = context.applicationContext
                            as com.collegemanager.app.CollegeManagerApp
                        kotlinx.coroutines.MainScope().launch {
                            val today = java.time.LocalDate.now()
                            val classes = app.repository.schedules
                                .first()
                                .filter { it.dayOfWeek == today.dayOfWeek.value }
                                .sortedBy { it.startMinutes }
                            if (classes.isEmpty()) {
                                android.widget.Toast.makeText(
                                    context, "No classes scheduled today",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                return@launch
                            }
                            val lines = classes.joinToString("\n") {
                                "${it.startMinutes / 60}:${"%02d".format(it.startMinutes % 60)} - ${it.subjectName}"
                            }
                            val summary = classes.joinToString(", ") { it.subjectName }
                            context.sendBroadcast(
                                android.content.Intent(
                                    context,
                                    com.collegemanager.app.notifications.DailyReminderReceiver::class.java
                                ).setAction(com.collegemanager.app.notifications.DailyReminderScheduler.ACTION_MORNING)
                                    .putExtra(
                                        com.collegemanager.app.notifications.DailyReminderScheduler.EXTRA_SUMMARY,
                                        summary
                                    )
                                    .putExtra(
                                        com.collegemanager.app.notifications.DailyReminderScheduler.EXTRA_LINES,
                                        lines
                                    )
                            )
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("Test Evening Notification") },
                    supportingContent = {
                        Text(
                            "Posts the attendance action notification instantly",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        com.collegemanager.app.notifications.DailyReminderReceiver
                            .debugEvening(context)
                    }
                )
            }

            // Collapsible "Other" section.
            var isOtherExpanded by remember { mutableStateOf(false) }
            SettingsSection("Other") {
                AppCard {
                    ListItem(
                        modifier = Modifier.clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isOtherExpanded = !isOtherExpanded
                        },
                        headlineContent = { Text("Other") },
                        trailingContent = {
                            Icon(
                                if (isOtherExpanded) Icons.Default.ExpandLess
                                else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    androidx.compose.animation.AnimatedVisibility(visible = isOtherExpanded) {
                        Column {
                            @Composable
                            fun subHeader(t: String) {
                                Text(
                                    t,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                                )
                            }

                            // ---------- Behavior & Preferences ----------
                            subHeader("BEHAVIOR & PREFERENCES")
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showStartupTabDialog = true
                                },
                                headlineContent = { Text("Default Startup Tab") },
                                supportingContent = {
                                    Text(
                                        startupTab.replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            SettingsSwitchRow(
                                title = "24-hour time",
                                subtitle = "Off = 12-hour (9:00 AM), On = 24-hour (09:00)",
                                checked = timeFormat24h,
                                onCheckedChange = { AppSettings.setTimeFormat24h(it) }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            SettingsSwitchRow(
                                title = "Week starts on Sunday",
                                subtitle = "Off = Monday-first week strip",
                                checked = firstDayOfWeek == 7,
                                onCheckedChange = { AppSettings.setFirstDayOfWeek(if (it) 7 else 1) }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            SettingsSwitchRow(
                                title = "Festival greetings",
                                subtitle = "Holiday greetings on the Schedule header",
                                checked = festivalGreetings,
                                onCheckedChange = { AppSettings.setFestivalGreetings(it) }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            SettingsSwitchRow(
                                title = "Confirm before deleting",
                                subtitle = "Ask before removing subjects, classes & attendance",
                                checked = confirmBeforeDelete,
                                onCheckedChange = { AppSettings.setConfirmBeforeDelete(it) }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            SettingsSwitchRow(
                                title = "Keep screen on",
                                subtitle = "Prevent sleep while the app is open",
                                checked = keepScreenOn,
                                onCheckedChange = { AppSettings.setKeepScreenOn(it) }
                            )

                            // ---------- Data, Backup & Storage ----------
                            subHeader("DATA, BACKUP & STORAGE")
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val ts = java.text.SimpleDateFormat(
                                        "yyyyMMdd", java.util.Locale.US
                                    ).format(java.util.Date())
                                    exportJsonLauncher.launch("college_tracker_backup_$ts.json")
                                },
                                headlineContent = { Text("Export Full Backup (JSON)") },
                                supportingContent = {
                                    Text(
                                        "Subjects, timetable, attendance, marks & semesters",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                                },
                                headlineContent = { Text("Import / Restore Backup") },
                                supportingContent = {
                                    Text(
                                        "Restore from a previously exported JSON file",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val ts = java.text.SimpleDateFormat(
                                        "yyyyMMdd", java.util.Locale.US
                                    ).format(java.util.Date())
                                    exportCsvLauncher.launch("college_tracker_attendance_$ts.csv")
                                },
                                headlineContent = { Text("Export Attendance (CSV)") },
                                supportingContent = {
                                    Text(
                                        "Per-subject attended/total and percentage",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                headlineContent = { Text("Storage Usage") },
                                supportingContent = {
                                    Text(
                                        storageInfo,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingContent = {
                                    TextButton(onClick = {
                                        val before = dirSize(context.cacheDir)
                                        context.cacheDir.deleteRecursively()
                                        context.cacheDir.mkdirs()
                                        val freed = before - dirSize(context.cacheDir)
                                        storageTick++
                                        android.widget.Toast.makeText(
                                            context,
                                            "Cache cleared (${fmtBytes(freed.coerceAtLeast(0))})",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }) { Text("Clear Cache") }
                                }
                            )

                            // ---------- Quick Shortcuts & Sharing ----------
                            subHeader("QUICK SHORTCUTS & SHARING")
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            android.content.Intent.EXTRA_TEXT,
                                            "Check out College Tracker — smart timetable, " +
                                                "attendance & CGPA tracker for students.\n" +
                                                "https://github.com/aman-dev103/College-Tracker/releases/latest"
                                        )
                                    }
                                    context.startActivity(
                                        android.content.Intent.createChooser(send, "Share app")
                                    )
                                },
                                headlineContent = { Text("Share App") },
                                supportingContent = {
                                    Text(
                                        "Invite friends via the share sheet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            android.net.Uri.parse("package:${context.packageName}")
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                },
                                headlineContent = { Text("System App Info") },
                                supportingContent = {
                                    Text(
                                        "Storage, permissions & notifications",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showLicensesDialog = true
                                },
                                headlineContent = { Text("Open-Source Licenses") },
                                supportingContent = {
                                    Text(
                                        "Libraries & credits",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )

                            // ---------- Danger Zone ----------
                            subHeader("DANGER ZONE")
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showResetDialog = true
                                },
                                headlineContent = {
                                    Text(
                                        "Reset Settings to Default",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        "Preferences only — keeps all your data",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showWipeDialog = true
                                },
                                headlineContent = {
                                    Text(
                                        "Wipe All Data",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        "Deletes every subject, class, attendance & mark",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )

                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            ListItem(
                                headlineContent = { Text("About") },
                                supportingContent = {
                                    Text(
                                        "College Tracker — schedule, attendance, marks & CGPA predictor",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ListItem(
                                headlineContent = { Text("Version") },
                                supportingContent = {
                                    Text(
                                        try {
                                            context.packageManager
                                                .getPackageInfo(context.packageName, 0)
                                                .versionName ?: "1.0"
                                        } catch (e: Exception) { "1.0" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Startup-tab picker dialog
    if (showStartupTabDialog) {
        val routes = listOf(
            "schedule" to "Schedule", "cgpa" to "CGPA", "stats" to "Stats",
            "marks" to "Marks", "predictor" to "Predictor"
        )
        AlertDialog(
            onDismissRequest = { showStartupTabDialog = false },
            title = { Text("Default Startup Tab") },
            text = {
                Column {
                    routes.forEach { (route, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    AppSettings.setStartupTab(route)
                                    showStartupTabDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = startupTab == route, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStartupTabDialog = false }) { Text("Done") }
            }
        )
    }

    // Import confirmation dialog
    pendingImportJson?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            title = { Text("Restore backup?") },
            text = {
                Text(
                    "This will replace ALL current data (subjects, timetable, " +
                        "attendance, marks & semesters) with the backup contents."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            vm.importBackup(json)
                            android.widget.Toast.makeText(
                                context, "Backup restored", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(
                                context, "Restore failed: ${e.message}",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    pendingImportJson = null
                }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportJson = null }) { Text("Cancel") }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset settings?") },
            text = { Text("All preferences return to defaults. Your subjects, timetable and attendance are NOT deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    AppSettings.resetToDefaults()
                    showResetDialog = false
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("Wipe all data?") },
            text = { Text("This permanently deletes every subject, class, attendance record, mark and semester. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        vm.wipeAllData()
                        android.widget.Toast.makeText(
                            context, "All data wiped", android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                    showWipeDialog = false
                }) { Text("Wipe", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showWipeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses") },
            text = {
                Column {
                    listOf(
                        "Kotlin" to "JetBrains — https://kotlinlang.org",
                        "Jetpack Compose" to "Google — https://developer.android.com/compose",
                        "Room" to "Google — https://developer.android.com/training/data-storage/room",
                        "Material 3" to "Google — https://m3.material.io",
                        "Apache Commons Compress" to "Apache Software Foundation"
                    ).forEach { (lib, credit) ->
                        Text(
                            "• $lib\n  $credit",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showMarksStructureDialog) {
        AlertDialog(
            onDismissRequest = { showMarksStructureDialog = false },
            title = { Text("Marks Structure") },
            text = {
                Column {
                    listOf(
                        Triple(AppSettings.MARKS_DETAILED, "Detailed", "CT1 (15) + CT2 (15) + Internal (10) + Final"),
                        Triple(AppSettings.MARKS_COMBINED, "Combined", "Internals (40) + Final"),
                        Triple(AppSettings.MARKS_DIRECT, "Direct (Out of 100)", "Single total marks entry out of 100")
                    ).forEach { (mode, label, sub) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    AppSettings.setMarksStructure(mode)
                                    showMarksStructureDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = marksStructure == mode,
                                onClick = null
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                                Text(sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMarksStructureDialog = false }) { Text("Done") }
            }
        )
    }

    if (showFontDialog) {
        val fontChoices = listOf(
            "", "Inter", "Poppins", "Roboto", "Lato", "Montserrat",
            "Oswald", "Ubuntu", "Nunito", "Playfair Display", "Rubik"
        )
        AlertDialog(
            onDismissRequest = { showFontDialog = false },
            title = { Text("App Font") },
            text = {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(fontChoices.size) { i ->
                        val name = fontChoices[i]
                        val selected = appFont == name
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
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    AppSettings.setAppFont(name)
                                    showFontDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                name.ifEmpty { "Default" },
                                fontFamily = if (name.isEmpty()) null
                                else com.collegemanager.app.ui.components.googleFontFamily(name),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFontDialog = false }) { Text("Done") }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Theme") },
            text = {
                Column {
                    listOf(
                        AppSettings.THEME_SYSTEM to "System default",
                        AppSettings.THEME_LIGHT to "Light",
                        AppSettings.THEME_DARK to "Dim",
                        AppSettings.THEME_AMOLED to "Dark",
                        AppSettings.THEME_CYBER to "Cyber"
                    ).forEach { (mode, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    AppSettings.setThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = null
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Done") }
            }
        )
    }

    if (showColorDialog) {
        ThemeColorDialog(
            currentArgb = accentArgb,
            onSelectPreset = { argb ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                AppSettings.setAccentArgb(argb)
            },
            onDismiss = { showColorDialog = false }
        )
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeColorDialog(
    currentArgb: Int,
    onSelectPreset: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val currentColor = if (currentArgb == AppSettings.ACCENT_DYNAMIC)
        MaterialTheme.colorScheme.primary else Color(currentArgb)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme Color") },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
        text = {
            Column {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Swatches") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Color Wheel") })
                }
                Spacer(Modifier.height(12.dp))
                when (tab) {
                    0 -> PresetGrid(currentArgb, currentColor, onSelectPreset)
                    else -> ColorWheelPicker(currentColor, onSelectPreset)
                }
            }
        }
    )
}

@Composable
private fun PresetGrid(
    currentArgb: Int,
    currentColor: Color,
    onSelect: (Int) -> Unit
) {
    val isDynamic = currentArgb == AppSettings.ACCENT_DYNAMIC
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.height(320.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = true
    ) {
        item {
            Swatch(
                color = MaterialTheme.colorScheme.primary,
                selected = isDynamic,
                label = "Auto",
                onClick = { onSelect(AppSettings.ACCENT_DYNAMIC) }
            )
        }
        items(AppSettings.ACCENT_PRESETS) { preset ->
            Swatch(
                color = Color(preset.argb),
                selected = !isDynamic && preset.argb == currentArgb,
                label = preset.label,
                onClick = { onSelect(preset.argb) }
            )
        }
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = if (color.luminanceForCheck() > 0.5f) Color.Black else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 10.sp, maxLines = 1)
    }
}

private fun Color.luminanceForCheck(): Float {
    val arr = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(), arr
    )
    return arr[2]
}

/** HSV color wheel: drag anywhere to pick hue + saturation, keeping brightness. */
@Composable
private fun ColorWheelPicker(currentColor: Color, onSelect: (Int) -> Unit) {
    val density = LocalDensity.current
    val strokeWidth = with(density) { 3.dp.toPx() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var wheelHsv by remember { mutableStateOf(FloatArray(3)) }

    LaunchedEffect(currentColor) {
        android.graphics.Color.RGBToHSV(
            (currentColor.red * 255).toInt(),
            (currentColor.green * 255).toInt(),
            (currentColor.blue * 255).toInt(),
            wheelHsv
        )
        wheelHsv = wheelHsv.copyOf()
    }

    fun applyOffset(offset: Offset) {
        if (canvasSize.width <= 0) return
        val centerX = canvasSize.width / 2f
        val centerY = canvasSize.height / 2f
        val radius = min(canvasSize.width, canvasSize.height) / 2f * 0.92f
        val dx = offset.x - centerX
        val dy = offset.y - centerY
        val dist = sqrt(dx * dx + dy * dy)
        if (dist > radius * 1.15f) return
        val hue = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 450.0) % 360.0).toFloat()
        val sat = (dist / radius).coerceIn(0f, 1f)
        wheelHsv = floatArrayOf(hue, sat, wheelHsv[2])
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(300.dp)
            .padding(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = IntSize(it.width, it.height) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        applyOffset(offset)
                        onSelect(android.graphics.Color.HSVToColor(wheelHsv))
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset -> applyOffset(offset) },
                        onDrag = { change, _ ->
                            change.consume()
                            applyOffset(change.position)
                        },
                        onDragEnd = {
                            onSelect(android.graphics.Color.HSVToColor(wheelHsv))
                        }
                    )
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = min(size.width, size.height) / 2f * 0.92f
            if (radius <= 0f) return@Canvas

            // Hue ring — Compose sweepGradient starts at 3 o'clock, so shift +90°
            // to align with the atan2-based touch math (hue 0 = top, 90 = right).
            val hueColors = (0..12).map { i -> Color.hsv(((i * 30 + 90) % 360).toFloat(), 1f, 1f) }
            drawCircle(
                brush = Brush.sweepGradient(colors = hueColors, center = center),
                radius = radius,
                center = center
            )
            // Saturation: white center fading to the hue at the rim
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            // Thumb
            val angle = Math.toRadians((wheelHsv[0] - 90).toDouble())
            val r = wheelHsv[1].coerceIn(0f, 1f) * radius
            val thumbPos = Offset(
                center.x + (r * cos(angle)).toFloat(),
                center.y + (r * sin(angle)).toFloat()
            )
            val thumbColor = Color(android.graphics.Color.HSVToColor(wheelHsv))
            drawCircle(color = thumbColor, radius = radius * 0.09f, center = thumbPos)
            drawCircle(
                color = Color.White,
                radius = radius * 0.09f,
                center = thumbPos,
                style = Stroke(width = strokeWidth)
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // OxygenOS-style colorful leading icon per category.
    val (icon, iconColor) = when (title) {
        "Appearance" -> Icons.Rounded.Palette to Color(0xFFE0115F)
        "Notifications" -> Icons.Rounded.Notifications to Color(0xFFFF7E5F)
        "Security" -> Icons.Rounded.Lock to Color(0xFF00C9FF)
        "Academics" -> Icons.Rounded.School to Color(0xFF92FE9D)
        "Predictor" -> Icons.Rounded.Insights to Color(0xFFF2C94C)
        "Permissions" -> Icons.Rounded.VerifiedUser to Color(0xFFFF6D00)
        "Haptics & Feedback" -> Icons.Rounded.Vibration to Color(0xFFFF2EC4)
        "Performance" -> Icons.Rounded.Bolt to Color(0xFF00E5FF)
        else -> Icons.Rounded.Info to Color(0xFF8A2387)
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        // Clickable accordion header with colored icon box.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .bouncyClick { expanded = !expanded }
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val settingsIsDark = androidx.compose.foundation.isSystemInDarkTheme()
                if (settingsIsDark) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .background(iconColor.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon, contentDescription = null, tint = iconColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Icon(
                        icon, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    content()
                }
            }
        }
    }
}

/** Clickable permission status row: shows Granted/Required + arrow. */
@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) SafeGreen
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}

private val SafeGreen = androidx.compose.ui.graphics.Color(0xFF2E7D32)

private fun fmtBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024f)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024f * 1024f))
    else -> "%.2f GB".format(bytes / (1024f * 1024f * 1024f))
}

/** M3 settings row: headline + supporting text + a Switch with a check thumb icon. */
@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                thumbContent = {
                    if (checked) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            )
        }
    )
}
