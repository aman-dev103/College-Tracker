package com.collegemanager.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.collegemanager.app.BuildConfig

@androidx.compose.runtime.Immutable
private data class FAQ(val question: String, val answer: String)

private val FAQS = listOf(
    FAQ(
        "How does attendance & bunk tracking work?",
        "Mark each class Present or Absent from the Stats tab (or the evening " +
            "notification). Your attendance percentage updates instantly, and the " +
            "app calculates how many classes you can safely skip — or must attend — " +
            "to stay above your target percentage."
    ),
    FAQ(
        "How do I change the marks input format?",
        "Go to Settings → Marks Structure to switch between Detailed (CT1 + CT2 + " +
            "Internal + Final), Combined (Internals + Final), and Direct (Out of 100) " +
            "— a single total-marks entry. Your CGPA and predictor update automatically."
    ),
    FAQ(
        "How do I move to a new semester?",
        "Open the CGPA tab and tap Finish Semester. Enter your final SGPA and " +
            "credits — the app archives them into your permanent CGPA record, wipes " +
            "the current timetable, and moves you to the next semester."
    ),
    FAQ(
        "Notifications or reminders not firing?",
        "Check Settings → Permissions: enable Notifications, Exact Alarms, and " +
            "turn off Battery Optimization for this app. On first launch the app " +
            "prompts for these automatically."
    ),
    FAQ(
        "Where is my data stored?",
        "Everything — timetable, attendance, marks, and semester records — is " +
            "stored 100% locally on your device in a Room database. Zero cloud, " +
            "zero tracking."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpFeedbackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var expandedFaq by remember { mutableStateOf<Int?>(null) }

    fun openUrl(url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun deviceInfo(): String =
        "App v${BuildConfig.VERSION_NAME} • Android ${Build.VERSION.RELEASE} " +
            "(API ${Build.VERSION.SDK_INT}) • ${Build.MANUFACTURER} ${Build.MODEL}"

    fun issueUrl(labels: String, title: String, withBody: Boolean): String {
        val builder = Uri.Builder()
            .scheme("https")
            .authority("github.com")
            .appendPath("aman-dev103")
            .appendPath("College-Tracker")
            .appendPath("issues")
            .appendPath("new")
            .appendQueryParameter("labels", labels)
            .appendQueryParameter("title", title)
        if (withBody) {
            builder.appendQueryParameter(
                "body",
                "**Describe the bug:**\n\n\n" +
                    "---\nDevice info:\n${deviceInfo()}"
            )
        }
        return builder.build().toString()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Help & Feedback", style = MaterialTheme.typography.titleLarge) },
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
                .padding(16.dp)
        ) {
            // ---- FAQ accordion ----
            Text(
                "Quick Guide & FAQ",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            FAQS.forEachIndexed { i, faq ->
                val expanded = expandedFaq == i
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Column {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedFaq = if (expanded) null else i
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                faq.question,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                if (expanded) Icons.Rounded.ExpandLess
                                else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(
                            visible = expanded,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Text(
                                faq.answer,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = 16.dp, end = 16.dp, bottom = 14.dp
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---- Feedback & Support ----
            Text(
                "Feedback & Support",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                )
            ) {
                Column {
                    FeedbackRow(
                        icon = Icons.Rounded.BugReport,
                        title = "Report a Bug",
                        subtitle = "Opens a pre-filled GitHub issue",
                        onClick = {
                            openUrl(issueUrl("bug", "[Bug] ", withBody = true))
                        }
                    )
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    FeedbackRow(
                        icon = Icons.Rounded.Lightbulb,
                        title = "Request a Feature",
                        subtitle = "General feedback & ideas",
                        onClick = {
                            openUrl(issueUrl("enhancement", "[Feature] ", withBody = false))
                        }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---- Device info ----
            val info = "App v${BuildConfig.VERSION_NAME} • Android " +
                "${Build.VERSION.RELEASE} • ${Build.MODEL}"
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    info,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("device_info", info))
                    Toast.makeText(context, "Device info copied", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy device info",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FeedbackRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
