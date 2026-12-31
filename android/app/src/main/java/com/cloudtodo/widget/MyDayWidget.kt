package com.cloudtodo.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import androidx.glance.unit.ColorProvider
import com.cloudtodo.MainActivity
import com.cloudtodo.data.LocalDatabase
import java.time.LocalDate

class MyDayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now().toString()
        val tasks = LocalDatabase.get(context).taskDao().getMyDaySnapshot(today)

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(android.graphics.Color.WHITE)
                    .padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "☀️ 我的一天",
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ColorProvider(android.graphics.Color.parseColor("#3b5bdb"))
                        )
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = "${tasks.size}",
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ColorProvider(android.graphics.Color.parseColor("#475569"))
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
                if (tasks.isEmpty()) {
                    Text(
                        text = "今天暂无未完成待办",
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = ColorProvider(android.graphics.Color.parseColor("#94a3b8"))
                        )
                    )
                } else {
                    tasks.forEach { task ->
                        Text(
                            text = "○ ${task.title}" + (task.dueTime?.let { "  $it" } ?: ""),
                            maxLines = 1,
                            style = TextStyle(
                                fontSize = 13.sp,
                                color = ColorProvider(android.graphics.Color.parseColor("#1e293b"))
                            ),
                            modifier = GlanceModifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

class MyDayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MyDayWidget()
}
