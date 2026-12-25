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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.collegemanager.app.MainActivity
import com.collegemanager.app.data.AppDatabase
import com.collegemanager.app.data.ScheduleWithSubject
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

class NextClassWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = AppDatabase.getInstance(context)
        val all = db.scheduleDao().getAllWithSubject().first()
            .sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutes }))

        val now = LocalDate.now()
        val nowMin = LocalTime.now().let { it.hour * 60 + it.minute }
        val todayDow = now.dayOfWeek.value

        // Next class = first slot today that hasn't ended, else first upcoming day.
        var next: ScheduleWithSubject? = all.firstOrNull {
            it.dayOfWeek == todayDow && it.endMinutes >= nowMin
        }
        var daysAhead = 0
        if (next == null) {
            for (offset in 1..7) {
                val dow = (todayDow - 1 + offset) % 7 + 1
                val candidate = all.firstOrNull { it.dayOfWeek == dow }
                if (candidate != null) {
                    next = candidate
                    daysAhead = offset
                    break
                }
            }
        }
        val slot = next
        val openApp = actionStartActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        provideContent {
            NextClassContent(slot, daysAhead, nowMin, openApp)
        }
    }
}

@Composable
private fun NextClassContent(
    slot: ScheduleWithSubject?,
    daysAhead: Int,
    nowMin: Int,
    openApp: androidx.glance.action.Action
) {
    val titleColor = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFF1F1F1F),
        night = androidx.compose.ui.graphics.Color(0xFFE6E1E5))
    val subColor = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFF6B7280),
        night = androidx.compose.ui.graphics.Color(0xFF9CA3AF))
    val accent = ColorProvider(day = androidx.compose.ui.graphics.Color(0xFF2563EB),
        night = androidx.compose.ui.graphics.Color(0xFF60A5FA))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(openApp)
            .padding(12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Text(
            if (daysAhead == 0) "Next Class" else "Next Class • in $daysAhead day${if (daysAhead == 1) "" else "s"}",
            style = TextStyle(color = subColor, fontSize = 11.sp)
        )
        Spacer(GlanceModifier.height(4.dp))
        if (slot == null) {
            Text(
                "No upcoming classes",
                style = TextStyle(color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
        } else {
            Text(
                slot.subjectName,
                style = TextStyle(color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            val timeStr = "%d:%02d – %d:%02d".format(
                slot.startMinutes / 60, slot.startMinutes % 60,
                slot.endMinutes / 60, slot.endMinutes % 60
            )
            val roomStr = if (slot.room.isNotBlank()) "  •  ${slot.room}" else ""
            Text(
                "$timeStr$roomStr",
                style = TextStyle(color = subColor, fontSize = 11.sp),
                maxLines = 1
            )
            val minsUntil = if (daysAhead == 0) slot.startMinutes - nowMin else -1
            if (minsUntil >= 0) {
                val h = minsUntil / 60
                val m = minsUntil % 60
                Text(
                    if (h > 0) "Starts in ${h}h ${m}m" else "Starts in ${m}m",
                    style = TextStyle(color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

class NextClassWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassWidget()
}
