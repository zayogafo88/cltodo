package com.cloudtodo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle as ComposeTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.TaskEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val HOUR_HEIGHT_DP = 64

private sealed interface TimelineDragMode {
    data object CreateBlank : TimelineDragMode
    data class MoveTask(val task: TaskEntity) : TimelineDragMode
}

private data class OverlapSlot(val col: Int, val total: Int)

private fun parseStartMinutes(dueTime: String?): Int {
    val h = dueTime?.substringBefore(":")?.toIntOrNull() ?: 9
    val m = dueTime?.substringAfter(":")?.toIntOrNull() ?: 0
    return h * 60 + m
}

private fun computeOverlapColumns(tasks: List<TaskEntity>): Map<String, OverlapSlot> {
    val sorted = tasks.sortedBy { parseStartMinutes(it.dueTime) }
    val result = mutableMapOf<String, OverlapSlot>()
    data class Entry(val task: TaskEntity, val start: Int, val end: Int, val col: Int)

    val cluster = mutableListOf<Entry>()
    var clusterEnd = -1

    fun flush() {
        if (cluster.isEmpty()) return
        val maxCol = (cluster.maxOfOrNull { it.col } ?: 0) + 1
        for (e in cluster) result[e.task.id] = OverlapSlot(e.col, maxCol)
        cluster.clear()
        clusterEnd = -1
    }

    for (t in sorted) {
        val start = parseStartMinutes(t.dueTime)
        val end = start + t.durationMinutes.coerceAtLeast(35)
        if (cluster.isNotEmpty() && start >= clusterEnd) flush()
        val used = cluster.filter { it.end > start }.map { it.col }.toSet()
        var col = 0
        while (col in used) col++
        cluster.add(Entry(t, start, end, col))
        clusterEnd = maxOf(clusterEnd, end)
    }
    flush()
    return result
}

private fun formatMinutesHHmm(totalMins: Int): String {
    val clamped = totalMins.coerceIn(0, 23 * 60 + 55)
    return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
}

@Composable
fun CalendarTimelineScreen(
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    defaultListId: String?,
    listNameById: Map<String, String>,
    startOfWeek: String = "system",
    undoLabel: String? = null,
    onUndoReschedule: () -> Unit = {},
    onBack: () -> Unit,
    onOpenTask: (TaskEntity) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onCreateTimedTask: (title: String, listId: String, date: String, time: String?, recurrence: String) -> Unit,
    onRescheduleTask: (task: TaskEntity, newTime: String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }
    var snapMinutes by remember { mutableIntStateOf(15) }
    val scrollState = rememberScrollState()

    val resolvedDefaultListId = remember(defaultListId, lists) {
        defaultListId?.takeIf { id -> lists.any { it.id == id } }
            ?: lists.find { it.isDefault }?.id
            ?: lists.firstOrNull()?.id
            ?: ""
    }

    // Inline Microsoft To Do style keyboard-hugging Quick Add bar (replaces AlertDialog!)
    var addBarOpen by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newDate by remember { mutableStateOf(today.toString()) }
    var newTime by remember { mutableStateOf<String?>("09:00") }
    var newListId by remember(resolvedDefaultListId) { mutableStateOf(resolvedDefaultListId) }
    var newRecurrence by remember { mutableStateOf("none") }
    var showListMenu by remember { mutableStateOf(false) }
    var showTimeMenu by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var dtPickerTab by remember { mutableStateOf<Int?>(null) }
    var showCustomRepeat by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    BackHandler(enabled = addBarOpen) {
        keyboardController?.hide()
        addBarOpen = false
    }

    LaunchedEffect(addBarOpen) {
        if (addBarOpen) {
            delay(60)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    fun openQuickAdd(dateStr: String, timeStr: String?) {
        newTitle = ""
        newDate = dateStr
        newTime = timeStr
        if (newListId.isBlank() || lists.none { it.id == newListId }) {
            newListId = resolvedDefaultListId
        }
        newRecurrence = "none"
        addBarOpen = true
    }

    fun submitQuickAdd() {
        val trimmed = newTitle.trim()
        val targetList = newListId.ifBlank { resolvedDefaultListId }
        if (trimmed.isEmpty() || targetList.isBlank()) return
        onCreateTimedTask(trimmed, targetList, newDate, newTime, newRecurrence)
        newTitle = ""
        keyboardController?.hide()
        addBarOpen = false
    }

    val selectedKey = selectedDate.toString()
    val dayTasks = remember(tasks, selectedKey) { tasks.filter { it.dueDate == selectedKey } }
    val allDayTasks = remember(dayTasks) { dayTasks.filter { it.dueTime.isNullOrBlank() } }
    val timedTasks = remember(dayTasks) { dayTasks.filter { !it.dueTime.isNullOrBlank() } }
    val overlapCols = remember(timedTasks) { computeOverlapColumns(timedTasks) }

    val firstDow = remember(startOfWeek) { com.cloudtodo.util.RecurrenceHelper.resolveStartOfWeek(startOfWeek) }
    val weekStart = remember(selectedDate, firstDow) {
        val diff = (selectedDate.dayOfWeek.value - firstDow.value + 7) % 7
        selectedDate.minusDays(diff.toLong())
    }
    val weekDays = (0L..6L).map { weekStart.plusDays(it) }

    val now = LocalTime.now()
    val nowMinutes = now.hour * 60 + now.minute

    // Long-press drag + edge auto-scroll state
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var dragMode by remember { mutableStateOf<TimelineDragMode?>(null) }
    var pointerViewportY by remember { mutableFloatStateOf(0f) }
    var snappedTargetMinutes by remember { mutableIntStateOf(9 * 60) }
    var edgeScrollDir by remember { mutableIntStateOf(0) } // -1 up, 0 none, +1 down

    val latestTimedTasks by rememberUpdatedState(timedTasks)
    val latestSnapMinutes by rememberUpdatedState(snapMinutes)
    val latestSelectedKey by rememberUpdatedState(selectedKey)

    val hourHeightPx = with(density) { HOUR_HEIGHT_DP.dp.toPx() }
    val timeColumnPx = with(density) { 56.dp.toPx() }
    val edgeZonePx = with(density) { 72.dp.toPx() }
    val maxScrollStepPx = with(density) { 12.dp.toPx() }

    fun computeSnappedMinutes(viewportY: Float): Int {
        val contentY = (viewportY + scrollState.value).coerceIn(0f, 24f * hourHeightPx - 1f)
        val rawMin = (contentY / hourHeightPx) * 60f
        val snap = latestSnapMinutes
        return ((rawMin / snap).roundToInt() * snap).coerceIn(0, 23 * 60 + (60 - snap).coerceAtMost(50))
    }

    LaunchedEffect(Unit) {
        val initialY = (((now.hour - 1).coerceAtLeast(0)) * hourHeightPx).roundToInt()
        scrollState.scrollTo(initialY)
    }

    // Smooth 60fps edge auto-scroll while long-press dragging near top/bottom of timeline viewport
    LaunchedEffect(dragMode) {
        if (dragMode == null) {
            edgeScrollDir = 0
            return@LaunchedEffect
        }
        while (isActive) {
            withFrameNanos { }
            val h = viewportHeightPx.toFloat()
            val y = pointerViewportY
            if (h > 0f) {
                val delta = when {
                    y < edgeZonePx -> {
                        edgeScrollDir = -1
                        val ratio = ((edgeZonePx - y) / edgeZonePx).coerceIn(0f, 1f)
                        -(maxScrollStepPx * (0.3f + 0.7f * ratio))
                    }
                    y > h - edgeZonePx -> {
                        edgeScrollDir = 1
                        val ratio = ((y - (h - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                        maxScrollStepPx * (0.3f + 0.7f * ratio)
                    }
                    else -> {
                        edgeScrollDir = 0
                        0f
                    }
                }
                if (delta != 0f) {
                    val nextScroll = (scrollState.value + delta).roundToInt().coerceIn(0, scrollState.maxValue)
                    if (nextScroll != scrollState.value) {
                        scrollState.scrollTo(nextScroll)
                        val nextMins = computeSnappedMinutes(y)
                        if (nextMins != snappedTargetMinutes) {
                            snappedTargetMinutes = nextMins
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.ListCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar (tap month to jump to any date via DatePickerDialog)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = AppColors.AccentBlue)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            DatePickerDialog(context, { _, y, mZero, d ->
                                selectedDate = LocalDate.of(y, mZero + 1, d)
                            }, selectedDate.year, selectedDate.monthValue - 1, selectedDate.dayOfMonth).show()
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${selectedDate.year}年${selectedDate.monthValue}月 ▾",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.TextPrimary
                    )
                }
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

            // 7-day strip with prev/next week navigation
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { selectedDate = selectedDate.minusWeeks(1) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "上一周", tint = AppColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    weekDays.forEach { d ->
                        val isSelected = d == selectedDate
                        val isToday = d == today
                        val count = tasks.count { !it.isCompleted && it.dueDate == d.toString() }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { selectedDate = d }.padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.SIMPLIFIED_CHINESE), fontSize = 11.sp, color = AppColors.TextMuted)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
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
                IconButton(
                    onClick = { selectedDate = selectedDate.plusWeeks(1) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "下一周", tint = AppColors.TextSecondary, modifier = Modifier.size(20.dp))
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
                        Text("长按空白处拖动可精确定位新建，长按任务可改时间", fontSize = 11.sp, color = AppColors.TextMuted)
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

            // Outer viewport Box handles long-press + drag + edge auto-scroll in viewport coordinates
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { viewportHeightPx = it.height }
                    .pointerInput(hourHeightPx) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startOffset ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                pointerViewportY = startOffset.y
                                val contentY = startOffset.y + scrollState.value

                                // Check if user long-pressed on an existing timed task card
                                val hitTask = if (startOffset.x >= timeColumnPx) {
                                    latestTimedTasks.lastOrNull { task ->
                                        val h = task.dueTime?.substringBefore(":")?.toIntOrNull() ?: 9
                                        val m = task.dueTime?.substringAfter(":")?.toIntOrNull() ?: 0
                                        val topPx = ((h * 60 + m) / 60f) * hourHeightPx
                                        val heightPx = (task.durationMinutes.coerceAtLeast(35) / 60f) * hourHeightPx
                                        contentY in topPx..(topPx + heightPx)
                                    }
                                } else null

                                if (hitTask != null) {
                                    val h = hitTask.dueTime?.substringBefore(":")?.toIntOrNull() ?: 9
                                    val m = hitTask.dueTime?.substringAfter(":")?.toIntOrNull() ?: 0
                                    snappedTargetMinutes = h * 60 + m
                                    dragMode = TimelineDragMode.MoveTask(hitTask)
                                } else {
                                    snappedTargetMinutes = computeSnappedMinutes(startOffset.y)
                                    dragMode = TimelineDragMode.CreateBlank
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                pointerViewportY = change.position.y.coerceIn(0f, viewportHeightPx.toFloat().coerceAtLeast(1f))
                                val nextMins = computeSnappedMinutes(pointerViewportY)
                                if (nextMins != snappedTargetMinutes) {
                                    snappedTargetMinutes = nextMins
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val finishedMode = dragMode
                                val finalTime = formatMinutesHHmm(snappedTargetMinutes)
                                dragMode = null
                                edgeScrollDir = 0
                                when (finishedMode) {
                                    TimelineDragMode.CreateBlank -> {
                                        openQuickAdd(latestSelectedKey, finalTime)
                                    }
                                    is TimelineDragMode.MoveTask -> {
                                        if (finishedMode.task.dueTime != finalTime) {
                                            onRescheduleTask(finishedMode.task, finalTime)
                                        }
                                    }
                                    null -> Unit
                                }
                            },
                            onDragCancel = {
                                dragMode = null
                                edgeScrollDir = 0
                            }
                        )
                    }
            ) {
                // Scrollable 24-hour inner canvas (scrolling disabled while dragMode is active)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, enabled = dragMode == null)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height((24 * HOUR_HEIGHT_DP).dp)) {
                        for (h in 0..23) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(HOUR_HEIGHT_DP.dp)
                                    .offset(y = (h * HOUR_HEIGHT_DP).dp)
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
                                    // Subtle half-hour guide line
                                    HorizontalDivider(
                                        color = AppColors.RuleLine.copy(alpha = 0.45f),
                                        thickness = 0.6.dp,
                                        modifier = Modifier.offset(y = (HOUR_HEIGHT_DP / 2).dp)
                                    )
                                }
                            }
                        }

                        // Current time red line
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

                        // Timed task blocks (with Google Calendar style side-by-side overlap columns!)
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 60.dp, end = 12.dp)
                        ) {
                            val totalWidthDp = maxWidth
                            timedTasks.forEach { task ->
                                val isMovingThis = (dragMode as? TimelineDragMode.MoveTask)?.task?.id == task.id
                                val startMins = if (isMovingThis) snappedTargetMinutes else parseStartMinutes(task.dueTime)
                                val displayTime = if (isMovingThis) formatMinutesHHmm(snappedTargetMinutes) else (task.dueTime ?: "")
                                val topDp = ((startMins / 60f) * HOUR_HEIGHT_DP).dp
                                val heightDp = ((task.durationMinutes.coerceAtLeast(35) / 60f) * HOUR_HEIGHT_DP).dp
                                val accent = if (task.isCompleted) AppColors.TextMuted else if (task.isImportant) AppColors.AccentRose else AppColors.AccentBlue
                                val slot = overlapCols[task.id] ?: OverlapSlot(0, 1)
                                val colWidth = if (isMovingThis) totalWidthDp else (totalWidthDp / slot.total) - 3.dp
                                val xOffset = if (isMovingThis) 0.dp else (totalWidthDp / slot.total) * slot.col

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isMovingThis) accent.copy(alpha = 0.22f) else AppColors.Surface,
                                    shadowElevation = if (isMovingThis) 10.dp else if (AppColors.IsDark) 0.dp else 1.dp,
                                    modifier = Modifier
                                        .width(colWidth.coerceAtLeast(72.dp))
                                        .height(heightDp)
                                        .offset(x = xOffset, y = topDp)
                                        .then(
                                            if (isMovingThis) Modifier.border(1.5.dp, accent, RoundedCornerShape(8.dp))
                                            else Modifier
                                        )
                                        .alpha(if (dragMode != null && !isMovingThis) 0.55f else 1f)
                                        .clickable(enabled = dragMode == null) { onOpenTask(task) }
                                ) {
                                    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accent))
                                        Spacer(Modifier.size(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(if (task.isCompleted) accent else Color.Transparent)
                                                .border(1.5.dp, accent, CircleShape)
                                                .clickable(enabled = dragMode == null) { onToggleComplete(task) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (task.isCompleted) Icon(Icons.Default.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(11.dp))
                                        }
                                        Spacer(Modifier.size(7.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.title,
                                                fontSize = if (slot.total > 1) 12.sp else 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (task.isCompleted) AppColors.TextMuted else AppColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                            if (slot.total == 1) {
                                                listNameById[task.listId]?.let { Text(it, fontSize = 11.sp, color = AppColors.TextSecondary, maxLines = 1) }
                                            }
                                        }
                                        Text(
                                            text = displayTime,
                                            fontSize = if (slot.total > 1) 10.sp else 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = accent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Live snapped horizontal guide line + floating time bubble during long-press drag
                        if (dragMode != null) {
                            val guideY = ((snappedTargetMinutes / 60f) * HOUR_HEIGHT_DP).dp
                            val timeText = formatMinutesHHmm(snappedTargetMinutes)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = (guideY - 12.dp).coerceAtLeast(0.dp)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = AppColors.AccentBlue,
                                    shape = RoundedCornerShape(999.dp),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier.padding(start = 4.dp)
                                ) {
                                    Text(
                                        text = timeText,
                                        color = AppColors.OnAccent,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(AppColors.AccentBlue)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(2.dp)
                                        .background(AppColors.AccentBlue)
                                )
                            }
                        }
                    }
                }

                // Subtle edge auto-scroll glow indicator at top/bottom when finger enters edge zone
                if (edgeScrollDir == -1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .align(Alignment.TopCenter)
                            .background(Brush.verticalGradient(listOf(AppColors.AccentBlue.copy(alpha = 0.28f), Color.Transparent)))
                    )
                } else if (edgeScrollDir == 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .align(Alignment.BottomCenter)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, AppColors.AccentBlue.copy(alpha = 0.28f))))
                    )
                }

                // Floating action hint pill at top while dragging
                dragMode?.let { mode ->
                    val label = when (mode) {
                        TimelineDragMode.CreateBlank -> "松开在 ${formatMinutesHHmm(snappedTargetMinutes)} 新建任务"
                        is TimelineDragMode.MoveTask -> "松开调整至 ${formatMinutesHHmm(snappedTargetMinutes)}"
                    }
                    Surface(
                        color = AppColors.AccentBlue,
                        shape = RoundedCornerShape(999.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = label,
                            color = AppColors.OnAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                // Floating Undo pill after drag-rescheduling a task
                if (dragMode == null && !undoLabel.isNullOrBlank()) {
                    Surface(
                        color = AppColors.Dialog,
                        shape = RoundedCornerShape(999.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 16.dp, bottom = 24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            Text(undoLabel, color = AppColors.TextPrimary, fontSize = 13.sp)
                            TextButton(onClick = onUndoReschedule) {
                                Text("撤回", color = AppColors.AccentBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // Dismiss scrim + keyboard-hugging Quick Add bar (matching ListDetailScreen + button)
        if (addBarOpen) {
            val activeList = lists.find { it.id == newListId } ?: lists.find { it.isDefault } ?: lists.firstOrNull()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (AppColors.IsDark) 0.35f else 0.18f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        keyboardController?.hide()
                        addBarOpen = false
                    }
            )
            Surface(
                color = AppColors.SurfaceElevated,
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                shadowElevation = if (AppColors.IsDark) 0.dp else 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .border(1.5.dp, AppColors.TextMuted, CircleShape)
                        )
                        Spacer(Modifier.size(12.dp))
                        BasicTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            textStyle = ComposeTextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                            cursorBrush = SolidColor(AppColors.AccentBlue),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitQuickAdd() }),
                            decorationBox = { inner ->
                                if (newTitle.isEmpty()) Text("添加任务", color = AppColors.TextMuted, fontSize = 16.sp)
                                inner()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (newTitle.isNotBlank()) AppColors.AccentBlue else AppColors.Divider,
                            onClick = { submitQuickAdd() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "添加",
                                    tint = if (newTitle.isNotBlank()) AppColors.OnAccent else AppColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 归属清单 Dropdown
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showListMenu = true }.padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.List, null, tint = AppColors.AccentBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(5.dp))
                                Text(
                                    text = activeList?.let { "${it.icon} ${it.name}" } ?: "任务",
                                    fontSize = 13.sp,
                                    color = AppColors.AccentBlue,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            DropdownMenu(
                                expanded = showListMenu,
                                onDismissRequest = { showListMenu = false },
                                modifier = Modifier.background(AppColors.Dialog)
                            ) {
                                lists.forEach { l ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${l.icon} ${l.name}",
                                                color = if (l.id == newListId) AppColors.AccentBlue else AppColors.TextPrimary,
                                                fontWeight = if (l.id == newListId) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        onClick = { newListId = l.id; showListMenu = false }
                                    )
                                }
                            }
                        }

                        // 时间 / 全天 Dropdown
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showTimeMenu = true }.padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Notifications, null, tint = if (newTime != null) AppColors.AccentBlue else AppColors.TextSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(5.dp))
                                Text(
                                    text = newTime ?: "全天",
                                    fontSize = 13.sp,
                                    color = if (newTime != null) AppColors.AccentBlue else AppColors.TextSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = showTimeMenu,
                                onDismissRequest = { showTimeMenu = false },
                                modifier = Modifier.background(AppColors.Dialog)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("选择日期与时间", color = AppColors.AccentBlue) },
                                    onClick = {
                                        showTimeMenu = false
                                        dtPickerTab = 1
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("设为全天任务", color = AppColors.TextPrimary) },
                                    onClick = { newTime = null; showTimeMenu = false }
                                )
                            }
                        }

                        // 日期选择器（含时间直达切换）
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                dtPickerTab = 0
                            }.padding(vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.CalendarMonth, null, tint = AppColors.AccentBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(5.dp))
                            Text(
                                text = newDate.removePrefix("${today.year}-"),
                                fontSize = 13.sp,
                                color = AppColors.AccentBlue
                            )
                        }

                        // 重复 Dropdown
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showRepeatMenu = true }.padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Repeat, null, tint = if (newRecurrence != "none") AppColors.AccentBlue else AppColors.TextSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(5.dp))
                                Text(
                                    text = com.cloudtodo.util.RecurrenceHelper.formatCompact(newRecurrence, startOfWeek),
                                    fontSize = 13.sp,
                                    color = if (newRecurrence != "none") AppColors.AccentBlue else AppColors.TextSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = showRepeatMenu,
                                onDismissRequest = { showRepeatMenu = false },
                                modifier = Modifier.background(AppColors.Dialog)
                            ) {
                                CloudThemes.recurrenceLabels.forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label, color = AppColors.TextPrimary) },
                                        onClick = { newRecurrence = key; showRepeatMenu = false }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("自定义...", color = AppColors.AccentBlue, fontWeight = FontWeight.Medium) },
                                    onClick = { showRepeatMenu = false; showCustomRepeat = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        dtPickerTab?.let { tab ->
            val baseDate = runCatching { LocalDate.parse(newDate) }.getOrNull() ?: selectedDate
            val baseTime = runCatching {
                if (!newTime.isNullOrBlank()) LocalTime.parse(newTime) else null
            }.getOrNull()
            DateTimePickerDialog(
                initialDate = baseDate,
                initialTime = baseTime,
                initialTab = tab,
                startOfWeek = startOfWeek,
                accent = AppColors.AccentBlue,
                onDismiss = { dtPickerTab = null },
                onConfirm = { pickedDate, pickedTime ->
                    newDate = pickedDate.toString()
                    selectedDate = pickedDate
                    newTime = pickedTime?.let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
                    dtPickerTab = null
                }
            )
        }

        if (showCustomRepeat) {
            val baseDate = runCatching { LocalDate.parse(newDate) }.getOrNull() ?: selectedDate
            CustomRecurrenceDialog(
                initialRule = newRecurrence,
                baseDate = baseDate,
                startOfWeek = startOfWeek,
                accent = AppColors.AccentBlue,
                onDismiss = { showCustomRepeat = false },
                onConfirm = { rule ->
                    newRecurrence = rule
                    showCustomRepeat = false
                }
            )
        }

        if (dragMode == null && !addBarOpen) {
            FloatingActionButton(
                onClick = {
                    val nextMins = (((now.hour * 60 + now.minute) + snapMinutes - 1) / snapMinutes) * snapMinutes
                    openQuickAdd(selectedKey, formatMinutesHHmm(nextMins))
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
}
