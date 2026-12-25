package com.collegemanager.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.color.ColorProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.collegemanager.app.data.AppDatabase
import com.collegemanager.app.data.ScheduleWithSubject
import kotlinx.coroutines.flow.first
import java.time.LocalDate

class ScheduleWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val todayDow = LocalDate.now().dayOfWeek.value
        val db = AppDatabase.getInstance(context)
        val schedules = db.scheduleDao().getAllWithSubject().first()
            .filter { it.dayOfWeek == todayDow }
            .sortedBy { it.startMinutes }
            .take(4)
        val percentages = db.attendanceDao().getAttendancePercentages().first()
            .associate { it.subjectId to it.percentage }

        provideContent {
            WidgetContent(schedules, percentages)
        }
    }
}

@Composable
private fun WidgetContent(
    schedules: List<ScheduleWithSubject>,
    percentages: Map<Long, Double>
) {
    val cardBg = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
        night = androidx.compose.ui.graphics.Color(0xFF1C1B1F))
    val titleColor = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFF1F1F1F),
        night = androidx.compose.ui.graphics.Color(0xFFE6E1E5))
    val subColor = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFF6B7280),
        night = androidx.compose.ui.graphics.Color(0xFF9CA3AF))
    val green = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFF2E7D32),
        night = androidx.compose.ui.graphics.Color(0xFF4CAF50))
    val red = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFFC62828),
        night = androidx.compose.ui.graphics.Color(0xFFEF5350))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Text(
            "Today's Schedule",
            style = TextStyle(color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(GlanceModifier.height(6.dp))
        if (schedules.isEmpty()) {
            Text(
                "No classes today",
                style = TextStyle(color = subColor, fontSize = 12.sp)
            )
        } else {
            schedules.forEach { s ->
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            s.subjectName,
                            style = TextStyle(color = titleColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                        val detail = buildString {
                            append("%d:%02d".format(s.startMinutes / 60, s.startMinutes % 60))
                            if (s.professor.isNotBlank()) append("  •  ${s.professor}")
                        }
                        Text(detail, style = TextStyle(color = subColor, fontSize = 10.sp), maxLines = 1)
                    }
                    val pct = percentages[s.subjectId]
                    if (pct != null) {
                        Text(
                            "%.0f%%".format(pct),
                            style = TextStyle(
                                color = if (pct >= 75) green else red,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                Spacer(GlanceModifier.height(4.dp))
            }
        }
    }
}

class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()
}
