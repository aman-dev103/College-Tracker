package com.collegemanager.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.collegemanager.app.BuildConfig
import com.collegemanager.app.settings.AppSettings
import com.collegemanager.app.ui.components.AppCard
import com.collegemanager.app.ui.theme.LocalCyber
import com.collegemanager.app.updater.AppUpdater
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoftwareUpdateScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateState by AppUpdater.state.collectAsState()
    val history by AppUpdater.releaseHistory.collectAsState()
    val autoCheck by AppSettings.updateAutoCheck.collectAsState()
    val wifiOnly by AppSettings.updateWifiOnly.collectAsState()
    val lastCheck by AppSettings.updateLastCheck.collectAsState()

    var wifiWarning by remember { mutableStateOf<AppUpdater.UpdateState.Available?>(null) }
    var expandedTag by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { AppUpdater.loadReleaseHistory() }

    // Notes for the "What's New" card: prefer the release matching the installed
    // version, else the newest release.
    val whatsNew = history.firstOrNull {
        it.version == BuildConfig.VERSION_NAME.trimStart('v', 'V')
    } ?: history.firstOrNull()
        ?: (updateState as? AppUpdater.UpdateState.Available)?.let {
            AppUpdater.ReleaseInfo("v${it.version}", it.version, it.notes, 0L, it.apkUrl, it.sizeBytes)
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Software Update", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // ---- Hero header ----
            AppCard {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UpdateHeroIcon(updateState)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "College Tracker",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val releaseDate = whatsNew?.publishedAt?.takeIf { it > 0 }
                                ?.let { formatDate(it) } ?: "—"
                            Text(
                                "Released $releaseDate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Last checked: ${timeAgo(lastCheck)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // ---- Update action area ----
            AppCard {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    when (val s = updateState) {
                        is AppUpdater.UpdateState.Available -> {
                            Text(
                                "Update available",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "v${BuildConfig.VERSION_NAME} → v${s.version} • ${formatBytes(s.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            UpdatePillButton(
                                text = "Download Update • ${formatBytes(s.sizeBytes)}",
                                onClick = {
                                    if (wifiOnly && !AppUpdater.isUnmetered(context)) {
                                        wifiWarning = s
                                    } else {
                                        AppUpdater.startDownload(context, s)
                                    }
                                }
                            )
                        }
                        is AppUpdater.UpdateState.Downloading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Downloading update…",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${(s.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { s.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = if (LocalCyber.current)
                                    Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    .copy(alpha = 0.5f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${formatBytes(s.downloadedBytes)} / ${formatBytes(s.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    formatSpeed(s.speedBytesPerSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = { AppUpdater.cancelDownload() },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(24.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close, contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        AppUpdater.UpdateState.Verifying -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.collegemanager.app.ui.components.ShimmerBox(
                                    modifier = Modifier.size(18.dp),
                                    cornerRadius = 9.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Verifying package…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        AppUpdater.UpdateState.ReadyToInstall -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.InstallMobile,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Update downloaded — ready to install",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF34D399)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            UpdatePillButton(
                                text = "Install Update",
                                onClick = {
                                    scope.launch {
                                        if (!AppUpdater.install(context)) {
                                            // install() already surfaced an Error state;
                                            // fall back to a toast for the no-installer case.
                                        }
                                    }
                                }
                            )
                        }
                        AppUpdater.UpdateState.Checking -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                com.collegemanager.app.ui.components.ShimmerBox(
                                    modifier = Modifier.size(18.dp),
                                    cornerRadius = 9.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Checking for updates…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            UpdatePillButton(text = "Checking…", onClick = {}, enabled = false)
                        }
                        is AppUpdater.UpdateState.Error -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    s.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { scope.launch { AppUpdater.checkForUpdates() } },
                                    modifier = Modifier.weight(1f).height(46.dp),
                                    shape = RoundedCornerShape(24.dp)
                                ) { Text("Retry", fontWeight = FontWeight.SemiBold) }
                                UpdatePillButton(
                                    text = "Check for Updates",
                                    onClick = { scope.launch { AppUpdater.checkForUpdates() } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        AppUpdater.UpdateState.UpToDate,
                        AppUpdater.UpdateState.Idle -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (updateState == AppUpdater.UpdateState.UpToDate)
                                        "You're on the latest version"
                                    else "No update information yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (updateState == AppUpdater.UpdateState.UpToDate)
                                        Color(0xFF34D399)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            UpdatePillButton(
                                text = "Check for Updates",
                                onClick = { scope.launch { AppUpdater.checkForUpdates() } }
                            )
                        }
                    }
                }
            }

            // ---- What's New ----
            if (whatsNew != null && whatsNew.notes.isNotBlank()) {
                AppCard {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "What's New",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    "v${whatsNew.version}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        ChangelogList(whatsNew.notes)
                    }
                }
            }

            // ---- Previous releases timeline ----
            AppCard {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Previous Releases",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { AppUpdater.loadReleaseHistory() }) {
                            Text("Refresh", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val timeline = history.drop(1)
                    if (history.isEmpty()) {
                        Text(
                            "Release history unavailable — check your connection and tap Refresh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (timeline.isEmpty()) {
                        Text(
                            "No older releases yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        timeline.forEachIndexed { index, rel ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .padding(start = 9.dp)
                                        .width(2.dp)
                                        .height(14.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                            ReleaseTimelineRow(
                                release = rel,
                                expanded = expandedTag == rel.tag,
                                onToggle = {
                                    expandedTag = if (expandedTag == rel.tag) null else rel.tag
                                }
                            )
                        }
                    }
                }
            }

            // ---- Update preferences ----
            AppCard {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(
                        "Update Preferences",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    PreferenceRow(
                        icon = Icons.Rounded.Schedule,
                        title = "Auto-check on app launch",
                        subtitle = "Checks GitHub at most once every 6 hours",
                        checked = autoCheck,
                        onCheckedChange = { AppSettings.setUpdateAutoCheck(it) }
                    )
                    PreferenceRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Download on Wi-Fi only",
                        subtitle = "Warns before downloading over mobile data",
                        checked = wifiOnly,
                        onCheckedChange = { AppSettings.setUpdateWifiOnly(it) }
                    )
                }
            }
        }
    }

    // Mobile-data warning before downloading.
    wifiWarning?.let { s ->
        AlertDialog(
            onDismissRequest = { wifiWarning = null },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Download over mobile data?") },
            text = {
                Text(
                    "Wi-Fi only is enabled and you're on a metered connection. " +
                        "The update is ${formatBytes(s.sizeBytes)}."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    wifiWarning = null
                    AppUpdater.startDownload(context, s)
                }) { Text("Download anyway") }
            },
            dismissButton = {
                TextButton(onClick = { wifiWarning = null }) { Text("Cancel") }
            }
        )
    }
}

// ---------- Private composables ----------

/** Animated hero status icon: pulse while checking / up-to-date, badge otherwise. */
@Composable
private fun UpdateHeroIcon(state: AppUpdater.UpdateState) {
    val (icon, tint, pulse) = when (state) {
        AppUpdater.UpdateState.Checking ->
            Triple(Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.primary, true)
        is AppUpdater.UpdateState.Available ->
            Triple(Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.primary, false)
        is AppUpdater.UpdateState.Downloading ->
            Triple(Icons.Rounded.FileDownload, MaterialTheme.colorScheme.primary, false)
        AppUpdater.UpdateState.Verifying ->
            Triple(Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.primary, true)
        AppUpdater.UpdateState.ReadyToInstall ->
            Triple(Icons.Rounded.InstallMobile, Color(0xFF34D399), false)
        AppUpdater.UpdateState.UpToDate ->
            Triple(Icons.Rounded.VerifiedUser, Color(0xFF34D399), true)
        is AppUpdater.UpdateState.Error ->
            Triple(Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error, false)
        AppUpdater.UpdateState.Idle ->
            Triple(Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.onSurfaceVariant, false)
    }
    val transition = rememberInfiniteTransition(label = "heroPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse
        ),
        label = "heroPulseAlpha"
    )
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.12f))
            .graphicsLayer { this.alpha = if (pulse) alpha else 1f },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun UpdatePillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(24.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PreferenceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Bullet-aware changelog renderer shared by What's New and release rows. */
@Composable
private fun ChangelogList(notes: String) {
    val lines = notes.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .take(14)
        .toList()
    if (lines.isEmpty()) {
        Text(
            "No release notes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { raw ->
            val isBullet = raw.startsWith("-") || raw.startsWith("*") || raw.startsWith("•")
            val text = raw.trimStart('-', '*', '•').trim()
            if (text.isEmpty()) return@forEach
            if (isBullet) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 1.dp, end = 8.dp)
                    )
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReleaseTimelineRow(
    release: AppUpdater.ReleaseInfo,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .padding(end = 12.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (release.version == BuildConfig.VERSION_NAME.trimStart('v', 'V'))
                            Color(0xFF34D399)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "v${release.version}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (release.publishedAt > 0) formatDate(release.publishedAt) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (release.sizeBytes > 0) {
                Text(
                    formatBytes(release.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = if (expanded) 180f else 0f }
            )
        }
        if (expanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                Column(Modifier.padding(12.dp)) {
                    ChangelogList(release.notes)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

// ---------- Formatting helpers ----------

private fun formatDate(epochMillis: Long): String = try {
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMillis))
} catch (e: Exception) { "—" }

private fun timeAgo(epochMillis: Long): String {
    if (epochMillis <= 0) return "never"
    val diff = System.currentTimeMillis() - epochMillis
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        diff < 86_400_000 -> "${diff / 3_600_000}h ago"
        else -> "${diff / 86_400_000}d ago"
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 KB"
    bytes < 1024 * 1024 -> "${(bytes / 1024).coerceAtLeast(1)} KB"
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

private fun formatSpeed(bytesPerSec: Long): String = when {
    bytesPerSec <= 0 -> "—"
    bytesPerSec < 1024 * 1024 -> "${(bytesPerSec / 1024f).toInt().coerceAtLeast(1)} KB/s"
    else -> "%.1f MB/s".format(bytesPerSec / (1024f * 1024f))
}
