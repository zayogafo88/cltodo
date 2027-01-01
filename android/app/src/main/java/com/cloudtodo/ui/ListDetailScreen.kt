package com.cloudtodo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.TaskEntity
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val SORT_OPTIONS = listOf(
    Triple("importance", "重要性", false),
    Triple("due_date", "到期日期", true),
    Triple("my_day", "已添加到“我的一天”", false),
    Triple("alphabetical", "字母顺序", true),
    Triple("created_date", "创建日期", false)
)

private fun sortLabelOf(sortBy: String): String = when (sortBy) {
    "importance" -> "重要性"
    "due_date" -> "到期日期"
    "my_day" -> "我的一天"
    "alphabetical" -> "字母顺序"
    "created_date" -> "创建日期"
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ListDetailScreen(
    title: String,
    subtitle: String,
    themeKey: String,
    isCustomList: Boolean,
    isDefaultList: Boolean,
    isShared: Boolean,
    isSyncing: Boolean,
    initialAddBarOpen: Boolean = false,
    tasks: List<TaskEntity>,
    listNameById: Map<String, String>,
    showListNameOnCards: Boolean,
    sortBy: String = "none",
    sortAsc: Boolean = false,
    addTaskAtTop: Boolean = true,
    moveStarredToTop: Boolean = true,
    confirmBeforeDelete: Boolean = true,
    startOfWeek: String = "system",
    onChangeSort: (sortBy: String, ascending: Boolean) -> Unit = { _, _ -> },
    onPinShortcut: () -> Unit = {},
    onSendCopy: () -> Unit = {},
    onDuplicateList: () -> Unit = {},
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCalendar: () -> Unit,
    onClearCompleted: (List<TaskEntity>) -> Unit,
    onChangeTheme: (String) -> Unit,
    onOpenShare: () -> Unit,
    onRenameList: () -> Unit,
    onDeleteList: () -> Unit,
    onAddTask: (title: String, dueDate: String?, dueTime: String?, recurrence: String) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onToggleImportant: (TaskEntity) -> Unit,
    onOpenTaskDetail: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit
) {
    val context = LocalContext.current
    val preset = CloudThemes.byKey(themeKey)
    val accent = preset.primaryColor
    val today = remember { LocalDate.now() }
    val todayStr = remember { today.toString() }
    val tomorrow = remember { today.plusDays(1) }
    val nextMonday = remember { today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) }
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var showCompleted by remember { mutableStateOf(true) }
    var confirmClearCompleted by remember { mutableStateOf(false) }
    var pendingDeleteTask by remember { mutableStateOf<TaskEntity?>(null) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    // Inline Microsoft To Do keyboard-hugging Quick Add bar
    var addBarOpen by remember(initialAddBarOpen) { mutableStateOf(initialAddBarOpen) }
    var newTitle by remember { mutableStateOf("") }
    var newDueDate by remember { mutableStateOf<String?>(null) }
    var newDueTime by remember { mutableStateOf<String?>(null) }
    var newRecurrence by remember { mutableStateOf("none") }
    var showDueMenu by remember { mutableStateOf(false) }
    var showRemindMenu by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var dtPickerTab by remember { mutableStateOf<Int?>(null) }
    var showCustomRepeat by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var keepPinnedToTop by remember { mutableStateOf(false) }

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

    val pending = remember(tasks, sortBy, sortAsc, addTaskAtTop, moveStarredToTop, todayStr) {
        val raw = tasks.filter { !it.isCompleted }
        val baseComparator = Comparator<TaskEntity> { a, b ->
            val primary = when (sortBy) {
                "importance" -> {
                    val cmp = a.isImportant.compareTo(b.isImportant)
                    if (sortAsc) cmp else -cmp
                }
                "due_date" -> {
                    val da = a.dueDate?.takeIf { it.isNotBlank() }
                    val db = b.dueDate?.takeIf { it.isNotBlank() }
                    when {
                        da == null && db == null -> 0
                        da == null -> 1
                        db == null -> -1
                        else -> {
                            val keyA = "$da ${a.dueTime ?: "99:99"}"
                            val keyB = "$db ${b.dueTime ?: "99:99"}"
                            val cmp = keyA.compareTo(keyB)
                            if (sortAsc) cmp else -cmp
                        }
                    }
                }
                "my_day" -> {
                    val ma = a.myDayDate == todayStr
                    val mb = b.myDayDate == todayStr
                    val cmp = ma.compareTo(mb)
                    if (sortAsc) cmp else -cmp
                }
                "alphabetical" -> {
                    val cmp = a.title.lowercase(Locale.getDefault()).compareTo(b.title.lowercase(Locale.getDefault()))
                    if (sortAsc) cmp else -cmp
                }
                "created_date" -> {
                    val cmp = a.updatedAt.compareTo(b.updatedAt)
                    if (sortAsc) cmp else -cmp
                }
                else -> 0
            }
            if (primary != 0) return@Comparator primary
            if (moveStarredToTop) {
                val starCmp = b.isImportant.compareTo(a.isImportant)
                if (starCmp != 0) return@Comparator starCmp
            }
            if (addTaskAtTop) b.updatedAt.compareTo(a.updatedAt) else a.updatedAt.compareTo(b.updatedAt)
        }
        raw.sortedWith(baseComparator)
    }
    val done = remember(tasks) { tasks.filter { it.isCompleted }.sortedByDescending { it.updatedAt } }

    fun submitNewTask() {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        if (addTaskAtTop) keepPinnedToTop = true
        onAddTask(trimmed, newDueDate, newDueTime, newRecurrence)
        newTitle = ""
        newDueDate = null
        newDueTime = null
        newRecurrence = "none"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.ListCanvas)
    ) {
        // Subtle notebook horizontal ruled lines behind empty list area
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(140.dp))
            repeat(18) {
                Spacer(Modifier.height(54.dp))
                HorizontalDivider(color = AppColors.RuleLine, thickness = 1.dp, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = accent)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenCalendar) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = "日历时间轴", tint = accent)
                }
                if (isCustomList && !isDefaultList) {
                    IconButton(onClick = onOpenShare) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = "共享列表", tint = accent)
                    }
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "更多", tint = accent)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(AppColors.Dialog)
                    ) {
                        if (isCustomList && !isDefaultList) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = AppColors.TextSecondary) },
                                text = { Text("重命名列表", color = AppColors.TextPrimary) },
                                onClick = { showMenu = false; onRenameList() }
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Sort, null, tint = AppColors.TextSecondary) },
                            text = { Text("排序依据", color = AppColors.TextPrimary) },
                            onClick = { showMenu = false; showSortSheet = true }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.AddToHomeScreen, null, tint = AppColors.TextSecondary) },
                            text = { Text("将快捷方式添加到主屏幕", color = AppColors.TextPrimary) },
                            onClick = { showMenu = false; onPinShortcut() }
                        )
                        if (isCustomList) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Palette, null, tint = AppColors.TextSecondary) },
                                text = { Text("更改主题", color = AppColors.TextPrimary) },
                                onClick = { showMenu = false; showThemeSheet = true }
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Share, null, tint = AppColors.TextSecondary) },
                            text = { Text("发送副本", color = AppColors.TextPrimary) },
                            onClick = { showMenu = false; onSendCopy() }
                        )
                        if (isCustomList && !isDefaultList) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, tint = AppColors.TextSecondary) },
                                text = { Text("复制列表", color = AppColors.TextPrimary) },
                                onClick = { showMenu = false; onDuplicateList() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.PersonAdd, null, tint = AppColors.TextSecondary) },
                                text = { Text("共享列表", color = AppColors.TextPrimary) },
                                onClick = { showMenu = false; onOpenShare() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = AppColors.Danger) },
                                text = { Text("删除列表", color = AppColors.Danger) },
                                onClick = { showMenu = false; onDeleteList() }
                            )
                        }
                    }
                }
            }

            // Large colored title
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                Text(
                    text = title,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent
                )
                if (isShared || subtitle.isNotBlank() || sortBy != "none") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(subtitle, fontSize = 12.sp, color = AppColors.TextMuted)
                        if (isShared) {
                            Text(
                                text = "· 共享中",
                                fontSize = 12.sp,
                                color = accent,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { onOpenShare() }
                            )
                        }
                        if (sortBy != "none") {
                            Surface(
                                color = accent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier
                                        .clickable { onChangeSort(sortBy, !sortAsc) }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "按${sortLabelOf(sortBy)}",
                                        fontSize = 11.sp,
                                        color = accent,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(
                                        imageVector = if (sortAsc) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "清除排序",
                                        tint = accent,
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clickable { onChangeSort("none", false) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            val topPendingId = pending.firstOrNull()?.id
            LaunchedEffect(topPendingId, pending.size, done.size) {
                if (keepPinnedToTop) {
                    keepPinnedToTop = false
                    listState.scrollToItem(0)
                }
            }

            // Compact task rows (swipe-to-delete on both pending & completed; no stuck pull-to-refresh spinner)
            // Distinct p_/d_ keys prevent LazyColumn from chasing a completed task's key down into the Completed section!
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(pending, key = { "p_${it.id}" }) { task ->
                    SwipeableTaskItem(
                        task = task,
                        accent = accent,
                        listLabel = if (showListNameOnCards) listNameById[task.listId] else null,
                        confirmBeforeDelete = confirmBeforeDelete,
                        onToggleComplete = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (listState.firstVisibleItemIndex <= 1) keepPinnedToTop = true
                            onToggleComplete(task)
                        },
                        onToggleImportant = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (listState.firstVisibleItemIndex <= 1) keepPinnedToTop = true
                            onToggleImportant(task)
                        },
                        onClick = { onOpenTaskDetail(task) },
                        onSwipeComplete = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (listState.firstVisibleItemIndex <= 1) keepPinnedToTop = true
                            onToggleComplete(task)
                        },
                        onSwipeDelete = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (confirmBeforeDelete) {
                                pendingDeleteTask = task
                            } else {
                                onDeleteTask(task)
                            }
                        }
                    )
                }

                if (done.isNotEmpty()) {
                    item(key = "done_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp)
                        ) {
                            Surface(
                                color = AppColors.Surface,
                                shape = RoundedCornerShape(8.dp),
                                shadowElevation = if (AppColors.IsDark) 0.dp else 1.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = { showCompleted = !showCompleted },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            confirmClearCompleted = true
                                        }
                                    )
                            ) {
                                Text(
                                    text = "${if (showCompleted) "⌄" else "›"}  已完成  ${done.size}",
                                    color = AppColors.TextSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Text("长按清空", fontSize = 11.sp, color = AppColors.TextMuted)
                        }
                    }
                    if (showCompleted) {
                        items(done, key = { "d_${it.id}" }) { task ->
                            SwipeableTaskItem(
                                task = task,
                                accent = accent,
                                listLabel = if (showListNameOnCards) listNameById[task.listId] else null,
                                confirmBeforeDelete = confirmBeforeDelete,
                                onToggleComplete = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleComplete(task)
                                },
                                onToggleImportant = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleImportant(task)
                                },
                                onClick = { onOpenTaskDetail(task) },
                                onSwipeComplete = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleComplete(task)
                                },
                                onSwipeDelete = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (confirmBeforeDelete) {
                                        pendingDeleteTask = task
                                    } else {
                                        onDeleteTask(task)
                                    }
                                }
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(76.dp)) }
            }
        }

        // Dismiss scrim + keyboard-hugging inline Quick Add bar (matching Microsoft To Do)
        if (addBarOpen) {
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
                    .navigationBarsPadding()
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
                            textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                            cursorBrush = SolidColor(accent),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitNewTask() }),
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
                            color = if (newTitle.isNotBlank()) accent else AppColors.Divider,
                            onClick = { submitNewTask() },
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
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 截止日期 Dropdown
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showDueMenu = true }.padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.CalendarMonth, null, tint = if (newDueDate != null) accent else AppColors.TextSecondary, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = newDueDate ?: "设置截止日期",
                                    fontSize = 13.sp,
                                    color = if (newDueDate != null) accent else AppColors.TextSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = showDueMenu,
                                onDismissRequest = { showDueMenu = false },
                                modifier = Modifier.background(AppColors.Dialog)
                            ) {
                                val todayDow = today.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
                                val tmrDow = tomorrow.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
                                DropdownMenuItem(text = { Text("今天 ($todayDow)", color = AppColors.TextPrimary) }, onClick = { newDueDate = today.toString(); showDueMenu = false })
                                DropdownMenuItem(text = { Text("明天 ($tmrDow)", color = AppColors.TextPrimary) }, onClick = { newDueDate = tomorrow.toString(); showDueMenu = false })
                                DropdownMenuItem(text = { Text("下周 (星期一)", color = AppColors.TextPrimary) }, onClick = { newDueDate = nextMonday.toString(); showDueMenu = false })
                                DropdownMenuItem(text = { Text("选择日期与时间", color = AppColors.TextPrimary) }, onClick = {
                                    showDueMenu = false
                                    dtPickerTab = 0
                                })
                                if (newDueDate != null) {
                                    DropdownMenuItem(
                                        text = { Text("清除截止日期", color = AppColors.Danger) },
                                        onClick = { newDueDate = null; newDueTime = null; showDueMenu = false }
                                    )
                                }
                            }
                        }

                        // 提醒我 Dropdown
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showRemindMenu = true }.padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Notifications, null, tint = if (newDueTime != null) accent else AppColors.TextSecondary, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = newDueTime ?: "提醒我",
                                    fontSize = 13.sp,
                                    color = if (newDueTime != null) accent else AppColors.TextSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = showRemindMenu,
                                onDismissRequest = { showRemindMenu = false },
                                modifier = Modifier.background(AppColors.Dialog)
                            ) {
                                val nowTime = java.time.LocalTime.now()
                                val oneHourLater = nowTime.plusHours(1)
                                val oneHourDate = if (oneHourLater.isBefore(nowTime)) tomorrow.toString() else today.toString()
                                val oneHourStr = String.format(Locale.US, "%02d:%02d", oneHourLater.hour, oneHourLater.minute)
                                DropdownMenuItem(
                                    text = { Text("1 小时后 ($oneHourStr)", color = AppColors.TextPrimary) },
                                    onClick = { newDueDate = oneHourDate; newDueTime = oneHourStr; showRemindMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("今日晚些时候 (22:00)", color = AppColors.TextPrimary) },
                                    onClick = {
                                        newDueDate = if (nowTime.hour >= 22) tomorrow.toString() else today.toString()
                                        newDueTime = "22:00"
                                        showRemindMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("明天 (09:00)", color = AppColors.TextPrimary) },
                                    onClick = { newDueDate = tomorrow.toString(); newDueTime = "09:00"; showRemindMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("下周 (周一 09:00)", color = AppColors.TextPrimary) },
                                    onClick = { newDueDate = nextMonday.toString(); newDueTime = "09:00"; showRemindMenu = false }
                                )
                                DropdownMenuItem(text = { Text("选择日期和时间", color = AppColors.AccentBlue) }, onClick = {
                                    showRemindMenu = false
                                    dtPickerTab = 0
                                })
                                if (newDueTime != null) {
                                    DropdownMenuItem(
                                        text = { Text("清除提醒时间", color = AppColors.Danger) },
                                        onClick = { newDueTime = null; showRemindMenu = false }
                                    )
                                }
                            }
                        }

                        // 重复 Dropdown
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { showRepeatMenu = true }.padding(vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Repeat, null, tint = if (newRecurrence != "none") accent else AppColors.TextSecondary, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = com.cloudtodo.util.RecurrenceHelper.formatCompact(newRecurrence, startOfWeek),
                                    fontSize = 13.sp,
                                    color = if (newRecurrence != "none") accent else AppColors.TextSecondary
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
                                    text = { Text("自定义...", color = accent, fontWeight = FontWeight.Medium) },
                                    onClick = { showRepeatMenu = false; showCustomRepeat = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        dtPickerTab?.let { tab ->
            val baseDate = runCatching { LocalDate.parse(newDueDate) }.getOrNull() ?: today
            val baseTime = runCatching {
                if (!newDueTime.isNullOrBlank()) java.time.LocalTime.parse(newDueTime) else null
            }.getOrNull()
            DateTimePickerDialog(
                initialDate = baseDate,
                initialTime = baseTime,
                initialTab = tab,
                startOfWeek = startOfWeek,
                accent = accent,
                onDismiss = { dtPickerTab = null },
                onConfirm = { pickedDate, pickedTime ->
                    newDueDate = pickedDate.toString()
                    newDueTime = pickedTime?.let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
                    dtPickerTab = null
                }
            )
        }

        if (showCustomRepeat) {
            val baseDate = runCatching { LocalDate.parse(newDueDate) }.getOrNull() ?: today
            CustomRecurrenceDialog(
                initialRule = newRecurrence,
                baseDate = baseDate,
                startOfWeek = startOfWeek,
                accent = accent,
                onDismiss = { showCustomRepeat = false },
                onConfirm = { rule ->
                    newRecurrence = rule
                    showCustomRepeat = false
                }
            )
        }

        // Single clean circular accent FAB (hidden when add bar is open)
        if (!addBarOpen) {
            FloatingActionButton(
                onClick = { addBarOpen = true },
                shape = CircleShape,
                containerColor = accent,
                contentColor = AppColors.OnAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(18.dp)
                    .size(56.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "添加任务", modifier = Modifier.size(26.dp))
            }
        }
    }

    if (showSortSheet) {
        ModalBottomSheet(onDismissRequest = { showSortSheet = false }, containerColor = AppColors.Dialog) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                Text(
                    text = "排序依据",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                Spacer(Modifier.height(4.dp))
                SORT_OPTIONS.forEach { (key, label, defaultAsc) ->
                    val selected = sortBy == key
                    val icon: ImageVector = when (key) {
                        "importance" -> Icons.Outlined.StarOutline
                        "due_date" -> Icons.Outlined.CalendarMonth
                        "my_day" -> Icons.Outlined.WbSunny
                        "alphabetical" -> Icons.Outlined.SwapVert
                        else -> Icons.Outlined.EventNote
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (selected) {
                                    onChangeSort(key, !sortAsc)
                                } else {
                                    onChangeSort(key, defaultAsc)
                                }
                                showSortSheet = false
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) accent else AppColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.size(18.dp))
                        Text(
                            text = label,
                            fontSize = 16.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = if (selected) accent else AppColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = if (sortAsc) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                contentDescription = if (sortAsc) "升序" else "降序",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (sortBy != "none") {
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                    TextButton(
                        onClick = { onChangeSort("none", false); showSortSheet = false },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text("恢复默认顺序", color = AppColors.TextSecondary, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(onDismissRequest = { showThemeSheet = false }, containerColor = AppColors.Dialog) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("选择主题", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent
                ) {
                    Text(
                        text = "颜色",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.OnAccent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CloudThemes.presets.forEach { t ->
                        val selected = t.key == themeKey
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable { onChangeTheme(t.key); showThemeSheet = false }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(t.primaryColor)
                                    .then(
                                        if (selected) Modifier.border(2.dp, AppColors.TextPrimary.copy(alpha = 0.7f), CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Box(modifier = Modifier.size(11.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                            Text(
                                text = t.label,
                                fontSize = 11.sp,
                                color = if (selected) AppColors.TextPrimary else AppColors.TextMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    pendingDeleteTask?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            containerColor = AppColors.Dialog,
            title = { Text("删除任务？", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = { Text("确定删除「${target.title}」吗？此操作无法撤销。", color = AppColors.TextSecondary, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteTask = null
                    onDeleteTask(target)
                }) { Text("删除", color = AppColors.Danger, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (confirmClearCompleted) {
        AlertDialog(
            onDismissRequest = { confirmClearCompleted = false },
            containerColor = AppColors.Dialog,
            title = { Text("清空所有已完成任务？", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = { Text("确定永久删除当前列表中的 ${done.size} 条已完成任务吗？此操作不可撤销。", color = AppColors.TextSecondary, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearCompleted = false
                    onClearCompleted(done)
                }) { Text("确认清空", color = AppColors.Danger, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCompleted = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTaskItem(
    task: TaskEntity,
    accent: Color,
    listLabel: String?,
    confirmBeforeDelete: Boolean = true,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onClick: () -> Unit,
    onSwipeComplete: () -> Unit,
    onSwipeDelete: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onSwipeComplete()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeDelete()
                    !confirmBeforeDelete
                }
                else -> false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val isComplete = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val bgColor = if (isComplete) {
                if (task.isCompleted) AppColors.AccentBlue else AppColors.AccentGreen
            } else {
                AppColors.Danger
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .padding(horizontal = 18.dp),
                contentAlignment = if (isComplete) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = if (isComplete) Icons.Default.Check else Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = Color.White
                )
            }
        }
    ) {
        DarkTaskRow(
            task = task,
            accent = accent,
            listLabel = listLabel,
            onToggleComplete = onToggleComplete,
            onToggleImportant = onToggleImportant,
            onClick = onClick
        )
    }
}

@Composable
private fun DarkTaskRow(
    task: TaskEntity,
    accent: Color,
    listLabel: String?,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onClick: () -> Unit
) {
    val steps = remember(task.stepsJson) { task.parseSteps() }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = AppColors.Surface,
        shadowElevation = if (AppColors.IsDark) 0.dp else 0.8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (task.isCompleted) accent else Color.Transparent)
                    .border(1.5.dp, if (task.isCompleted) accent else AppColors.TextSecondary, CircleShape)
                    .clickable(onClick = onToggleComplete),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontSize = 15.sp,
                    color = if (task.isCompleted) AppColors.TextMuted else AppColors.TextPrimary,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                val hasMeta = !listLabel.isNullOrBlank() || !task.dueDate.isNullOrBlank() || task.recurrenceRule != "none" || steps.isNotEmpty() || task.note.isNotBlank()
                if (hasMeta) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        listLabel?.let { Text(it, fontSize = 12.sp, color = AppColors.TextSecondary) }
                        if (!task.dueDate.isNullOrBlank()) {
                            Text("${task.dueDate.takeLast(5)} ${task.dueTime ?: "全天"}", fontSize = 12.sp, color = accent)
                        }
                        if (steps.isNotEmpty()) {
                            Text("第 ${steps.count { it.isCompleted }} 步，共 ${steps.size} 步", fontSize = 12.sp, color = AppColors.TextSecondary)
                        }
                        if (task.note.isNotBlank()) {
                            Icon(Icons.Outlined.StickyNote2, contentDescription = "备注", tint = AppColors.TextMuted, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
            IconButton(onClick = onToggleImportant, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (task.isImportant) Icons.Default.Star else Icons.Outlined.StarOutline,
                    contentDescription = "重要",
                    tint = if (task.isImportant) accent else AppColors.TextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}
