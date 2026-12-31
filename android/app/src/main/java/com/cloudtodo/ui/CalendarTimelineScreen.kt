package com.cloudtodo.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.TaskEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

private const val HOUR_HEIGHT_DP = 64

@Composable
fun CalendarTimelineScreen(
    tasks: List<TaskEntity>,
    listNameById: Map<String, String>,
    onBack: () -> Unit,
    onOpenTask: (TaskEntity) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onAddTimedTask: (date: String, time: String) -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }
    var snapMinutes by remember { mutableIntStateOf(15) }
    val scrollState = rememberScrollState()

    val selectedKey = selectedDate.toString()
    val dayTasks = remember(tasks, selectedKey) { tasks.filter { it.dueDate == selectedKey } }
    val allDayTasks = remember(dayTasks) { dayTasks.filter { it.dueTime.isNullOrBlank() } }
    val timedTasks = remember(dayTasks) { dayTasks.filter { !it.dueTime.isNullOrBlank() } }

    val weekStart = selectedDate.minusDays((selectedDate.dayOfWeek.value - 1).toLong())
    val weekDays = (0L..6L).map { weekStart.plusDays(it) }

    val now = LocalTime.now()
    val nowMinutes = now.hour * 60 + now.minute

    LaunchedEffect(Unit) {
        val targetDp = ((now.hour - 1).coerceAtLeast(0)) * HOUR_HEIGHT_DP
        scrollState.scrollTo(targetDp * 2)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.ListCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = AppColors.AccentBlue)
                }
                Text(
                    text = "${selectedDate.year}年${selectedDate.monthValue}月",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Surface(shape = RoundedCornerShape(999.dp), color = AppColors.Surface, onClick = { selectedDate = today }) {
                    Text(
                        "今天",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.AccentBlue,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.size(8.dp))
                Row(
                    modifier = Modifier
                        .background(AppColors.Surface, RoundedCornerShape(999.dp))
                        .padding(3.dp)
                ) {
                    listOf(10, 15, 30).forEach { m ->
                        val active = snapMinutes == m
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) AppColors.AccentBlue.copy(alpha = 0.16f) else Color.Transparent,
                            onClick = { snapMinutes = m }
                        ) {
                            Text(
                                "${m}分",
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) AppColors.AccentBlue else AppColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 7-day strip
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                weekDays.forEach { d ->
                    val isSelected = d == selectedDate
                    val isToday = d == today
                    val count = tasks.count { !it.isCompleted && it.dueDate == d.toString() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { selectedDate = d }.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.SIMPLIFIED_CHINESE), fontSize = 11.sp, color = AppColors.TextMuted)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isSelected -> AppColors.AccentBlue
                                        isToday -> AppColors.Surface
                                        else -> Color.Transparent
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${d.dayOfMonth}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isSelected -> AppColors.OnAccent
                                    isToday -> AppColors.AccentBlue
                                    else -> AppColors.TextPrimary
                                }
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (count > 0) "$count" else "",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) AppColors.AccentBlue else AppColors.AccentRose
                        )
                    }
                }
            }

            // All-day strip
            Surface(color = AppColors.Surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("全天", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextSecondary)
                    if (allDayTasks.isEmpty()) {
                        Text("无全天任务", fontSize = 12.sp, color = AppColors.TextMuted)
                    } else {
                        allDayTasks.forEach { t ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AppColors.ListCanvas,
                                onClick = { onOpenTask(t) }
                            ) {
                                Text(
                                    t.title,
                                    fontSize = 12.sp,
                                    color = if (t.isCompleted) AppColors.TextMuted else AppColors.TextPrimary,
                                    textDecoration = if (t.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = AppColors.Divider)

            Box(modifier = Modifier.weight(1f).verticalScroll(scrollState)) {
                Box(modifier = Modifier.fillMaxWidth().height((24 * HOUR_HEIGHT_DP).dp)) {
                    for (h in 0..23) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HOUR_HEIGHT_DP.dp)
                                .offset(y = (h * HOUR_HEIGHT_DP).dp)
                                .clickable { onAddTimedTask(selectedKey, String.format(Locale.US, "%02d:00", h)) }
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:00", h),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AppColors.TextMuted,
                                modifier = Modifier.width(54.dp).padding(start = 10.dp, top = 2.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                HorizontalDivider(color = AppColors.RuleLine, thickness = 1.dp)
                            }
                        }
                    }

                    if (selectedDate == today) {
                        val redY = ((nowMinutes / 60f) * HOUR_HEIGHT_DP).dp
                        Row(modifier = Modifier.fillMaxWidth().offset(y = redY), verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = AppColors.Danger, shape = RoundedCornerShape(999.dp), modifier = Modifier.padding(start = 6.dp)) {
                                Text(
                                    text = String.format(Locale.US, "%02d:%02d", now.hour, now.minute),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(AppColors.Danger))
                            Box(modifier = Modifier.weight(1f).height(2.dp).background(AppColors.Danger))
                        }
                    }

                    timedTasks.forEach { task ->
                        val h = task.dueTime?.substringBefore(":")?.toIntOrNull() ?: 9
                        val m = task.dueTime?.substringAfter(":")?.toIntOrNull() ?: 0
                        val startMins = h * 60 + m
                        val topDp = ((startMins / 60f) * HOUR_HEIGHT_DP).dp
                        val heightDp = ((task.durationMinutes.coerceAtLeast(35) / 60f) * HOUR_HEIGHT_DP).dp
                        val accent = if (task.isCompleted) AppColors.TextMuted else if (task.isImportant) AppColors.AccentRose else AppColors.AccentBlue

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AppColors.Surface,
                            shadowElevation = if (AppColors.IsDark) 0.dp else 1.dp,
                            modifier = Modifier
                                .padding(start = 60.dp, end = 12.dp)
                                .fillMaxWidth()
                                .height(heightDp)
                                .offset(y = topDp)
                                .clickable { onOpenTask(task) }
                        ) {
                            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accent))
                                Spacer(Modifier.size(10.dp))
                                Box(
                                    modifier = Modifier
                                        .size(19.dp)
                                        .clip(CircleShape)
                                        .background(if (task.isCompleted) accent else Color.Transparent)
                                        .border(1.5.dp, accent, CircleShape)
                                        .clickable { onToggleComplete(task) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (task.isCompleted) Icon(Icons.Default.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(12.dp))
                                }
                                Spacer(Modifier.size(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (task.isCompleted) AppColors.TextMuted else AppColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    listNameById[task.listId]?.let { Text(it, fontSize = 11.sp, color = AppColors.TextSecondary, maxLines = 1) }
                                }
                                Text(
                                    text = task.dueTime ?: "",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = accent,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                TimePickerDialog(context, { _, h, m ->
                    val snappedM = (m / snapMinutes) * snapMinutes
                    onAddTimedTask(selectedKey, String.format(Locale.US, "%02d:%02d", h, snappedM))
                }, now.hour, now.minute, true).show()
            },
            shape = CircleShape,
            containerColor = AppColors.AccentBlue,
            contentColor = AppColors.OnAccent,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).size(56.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "新建日程", modifier = Modifier.size(26.dp))
        }
    }
}
