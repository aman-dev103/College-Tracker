package com.collegemanager.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.background
import androidx.compose.ui.graphics.Color
import androidx.glance.layout.Box
import androidx.glance.appwidget.cornerRadius
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.collegemanager.app.MainActivity
import com.collegemanager.app.data.AppDatabase
import kotlinx.coroutines.flow.first

class AttendanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val pcts = db.attendanceDao().getAttendancePercentages().first()
            .sortedBy { it.percentage }
        val holidayDates = db.holidayDao().getAllDates().first().toSet()
        val subjects = db.subjectDao().getAll().first()
            .associate { it.id to it.name }
        val overall = db.attendanceDao().getAll().first()
            .filter { it.status != "CANCELLED" && it.date !in holidayDates }
        val overallPct = if (overall.isEmpty()) null
            else overall.count { it.status == "PRESENT" } * 100.0 / overall.size
        val openApp = actionStartActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        provideContent {
            AttendanceContent(overallPct, pcts, subjects, openApp)
        }
    }
}

@Composable
private fun AttendanceContent(
    overallPct: Double?,
    pcts: List<com.collegemanager.app.data.SubjectAttendancePct>,
    subjects: Map<Long, String>,
    openApp: androidx.glance.action.Action
) {
    val titleColor = ColorProvider(day = Color(0xFF1F1F1F), night = Color(0xFFE6E1E5))
    val subColor = ColorProvider(day = Color(0xFF6B7280), night = Color(0xFF9CA3AF))
    val green = ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF4CAF50))
    val red = ColorProvider(day = Color(0xFFC62828), night = Color(0xFFEF5350))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(openApp)
            .padding(12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                "Attendance",
                style = TextStyle(color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                overallPct?.let { "%.0f%%".format(it) } ?: "—",
                style = TextStyle(
                    color = when {
                        overallPct == null -> subColor
                        overallPct >= 75 -> green
                        else -> red
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        if (pcts.isEmpty()) {
            Text("No attendance yet", style = TextStyle(color = subColor, fontSize = 11.sp))
        } else {
            pcts.take(4).forEach { p ->
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 1.dp),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(8.dp)
                            .background(if (p.percentage >= 75) green else red)
                            .cornerRadius(50),
                        content = {}
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        subjects[p.subjectId] ?: "Subject",
                        style = TextStyle(color = titleColor, fontSize = 11.sp),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Text(
                        "%.0f%%".format(p.percentage),
                        style = TextStyle(
                            color = if (p.percentage >= 75) green else red,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

class AttendanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AttendanceWidget()
}
