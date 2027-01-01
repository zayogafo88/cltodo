package com.cloudtodo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.TaskEntity
import com.cloudtodo.data.TaskStepDto
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

@Composable
fun TaskDetailScreen(
    task: TaskEntity,
    parentTitle: String,
    allLists: List<ListEntity>,
    confirmBeforeDelete: Boolean = true,
    startOfWeek: String = "system",
    onBack: () -> Unit,
    onUpdate: (TaskEntity) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit,
    onAddStep: (task: TaskEntity, title: String) -> Unit,
    onToggleStep: (task: TaskEntity, step: TaskStepDto) -> Unit,
    onDeleteStep: (task: TaskEntity, step: TaskStepDto) -> Unit
) {
    val context = LocalContext.current
    val todayDate = remember { LocalDate.now() }
    val today = remember { todayDate.toString() }
    val tomorrow = remember { todayDate.plusDays(1).toString() }
    val isMyDay = task.myDayDate == today
    val steps = remember(task.stepsJson) { task.parseSteps() }

    var titleText by remember(task.id, task.title) { mutableStateOf(task.title) }
    var noteText by remember(task.id, task.note) { mutableStateOf(task.note) }
    var newStepText by remember { mutableStateOf("") }
    var isStepFocused by remember { mutableStateOf(false) }
    var showRecurrenceDialog by remember { mutableStateOf(false) }
    var showCustomRecurrenceDialog by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }
    var showRemindDialog by remember { mutableStateOf(false) }
    var dtPickerTab by remember { mutableStateOf<Int?>(null) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    val currentListName = allLists.find { it.id == task.listId }?.let { "${it.name}" } ?: "任务"

    fun commitFields() {
        val nextTitle = titleText.trim().ifBlank { task.title }
        if (nextTitle != task.title || noteText != task.note) {
            onUpdate(task.copy(title = nextTitle, note = noteText))
        }
    }

    fun submitStep() {
        val trimmed = newStepText.trim()
        if (trimmed.isEmpty()) return
        onAddStep(task, trimmed)
        newStepText = ""
    }

    BackHandler {
        commitFields()
        onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.ListCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { commitFields(); onBack() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = AppColors.TextPrimary)
            }
            Text(parentTitle, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Main Title + Subtask steps section
            Surface(
                color = AppColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (task.isCompleted) AppColors.AccentBlue else Color.Transparent)
                                .border(1.8.dp, if (task.isCompleted) AppColors.AccentBlue else AppColors.TextSecondary, CircleShape)
                                .clickable { onToggleComplete(task) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (task.isCompleted) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.size(16.dp))
                        BasicTextField(
                            value = titleText,
                            onValueChange = { titleText = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitFields() }),
                            cursorBrush = SolidColor(AppColors.AccentBlue),
                            textStyle = TextStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (task.isCompleted) AppColors.TextMuted else AppColors.TextPrimary,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onUpdate(task.copy(isImportant = !task.isImportant)) }) {
                            Icon(
                                if (task.isImportant) Icons.Default.Star else Icons.Outlined.StarOutline,
                                contentDescription = "重要",
                                tint = if (task.isImportant) AppColors.AccentBlue else AppColors.TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    steps.forEach { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(if (step.isCompleted) AppColors.AccentBlue else Color.Transparent)
                                    .border(1.5.dp, if (step.isCompleted) AppColors.AccentBlue else AppColors.TextSecondary, CircleShape)
                                    .clickable { onToggleStep(task, step) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (step.isCompleted) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(12.dp))
                                }
                            }
                            Spacer(Modifier.size(14.dp))
                            Text(
                                text = step.title,
                                fontSize = 15.sp,
                                color = if (step.isCompleted) AppColors.TextMuted else AppColors.TextPrimary,
                                textDecoration = if (step.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteStep(task, step) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "删除步骤", tint = AppColors.TextMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = AppColors.AccentBlue, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.size(14.dp))
                        BasicTextField(
                            value = newStepText,
                            onValueChange = { newStepText = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitStep() }),
                            cursorBrush = SolidColor(AppColors.AccentBlue),
                            textStyle = TextStyle(fontSize = 15.sp, color = AppColors.TextPrimary),
                            decorationBox = { inner ->
                                if (newStepText.isEmpty() && !isStepFocused) {
                                    Text("添加步骤", color = AppColors.TextMuted, fontSize = 15.sp)
                                }
                                inner()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isStepFocused = it.isFocused }
                        )
                        if (newStepText.isNotBlank()) {
                            TextButton(onClick = { submitStep() }) {
                                Text("添加", color = AppColors.AccentBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Block 1: 我的一天
            Surface(
                color = AppColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                DarkSettingRow(
                    icon = Icons.Outlined.WbSunny,
                    iconTint = if (isMyDay) AppColors.AccentBlue else AppColors.TextSecondary,
                    label = if (isMyDay) "已添加到「我的一天」" else "添加到「我的一天」",
                    labelColor = if (isMyDay) AppColors.AccentBlue else AppColors.TextSecondary,
                    trailingClear = isMyDay,
                    onClear = { onUpdate(task.copy(myDayDate = null)) },
                    onClick = { onUpdate(task.copy(myDayDate = if (isMyDay) null else today)) }
                )
            }

            // Block 2: 提醒我 / 截止日期 / 重复
            Surface(
                color = AppColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                Column {
                    DarkSettingRow(
                        icon = Icons.Outlined.Notifications,
                        iconTint = if (!task.dueTime.isNullOrBlank()) AppColors.AccentBlue else AppColors.TextSecondary,
                        label = if (!task.dueTime.isNullOrBlank()) "提醒我 · ${task.dueDate ?: today} ${task.dueTime}" else "提醒我",
                        labelColor = if (!task.dueTime.isNullOrBlank()) AppColors.AccentBlue else AppColors.TextSecondary,
                        trailingClear = !task.dueTime.isNullOrBlank(),
                        onClear = { onUpdate(task.copy(dueTime = null)) },
                        onClick = { showRemindDialog = true }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(start = 54.dp))

                    DarkSettingRow(
                        icon = Icons.Outlined.CalendarMonth,
                        iconTint = if (!task.dueDate.isNullOrBlank()) AppColors.AccentBlue else AppColors.TextSecondary,
                        label = if (!task.dueDate.isNullOrBlank()) "截止日期 · ${task.dueDate}" else "添加截止日期",
                        labelColor = if (!task.dueDate.isNullOrBlank()) AppColors.AccentBlue else AppColors.TextSecondary,
                        trailingClear = !task.dueDate.isNullOrBlank(),
                        onClear = { onUpdate(task.copy(dueDate = null, dueTime = null)) },
                        onClick = { dtPickerTab = 0 }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(start = 54.dp))

                    val recSubtitle = remember(task.recurrenceRule, startOfWeek) {
                        com.cloudtodo.util.RecurrenceHelper.formatSubtitle(task.recurrenceRule, startOfWeek)
                    }
                    DarkSettingRow(
                        icon = Icons.Outlined.Repeat,
                        iconTint = if (task.recurrenceRule != "none") AppColors.AccentTeal else AppColors.TextSecondary,
                        label = if (task.recurrenceRule != "none") com.cloudtodo.util.RecurrenceHelper.formatTitle(task.recurrenceRule) else "重复",
                        subtitle = recSubtitle,
                        labelColor = if (task.recurrenceRule != "none") AppColors.AccentTeal else AppColors.TextSecondary,
                        trailingClear = task.recurrenceRule != "none",
                        onClear = { onUpdate(task.copy(recurrenceRule = "none")) },
                        onClick = { showRecurrenceDialog = true }
                    )
                }
            }

            // Block 3: 归属清单
            Surface(
                color = AppColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                DarkSettingRow(
                    icon = Icons.AutoMirrored.Outlined.List,
                    iconTint = AppColors.TextSecondary,
                    label = "归属清单 · $currentListName",
                    labelColor = AppColors.TextSecondary,
                    trailingClear = false,
                    onClear = {},
                    onClick = { showListDialog = true }
                )
            }

            // Block 4: 备注
            Surface(
                color = AppColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        cursorBrush = SolidColor(AppColors.AccentBlue),
                        textStyle = TextStyle(fontSize = 15.sp, color = AppColors.TextPrimary, lineHeight = 22.sp),
                        decorationBox = { inner ->
                            if (noteText.isEmpty()) Text("添加备注...", color = AppColors.TextMuted, fontSize = 15.sp)
                            inner()
                        },
                        modifier = Modifier.fillMaxWidth().height(110.dp)
                    )
                    if (noteText != task.note || titleText.trim() != task.title) {
                        TextButton(onClick = { commitFields() }, modifier = Modifier.align(Alignment.End)) {
                            Text("保存", color = AppColors.AccentBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Minimal bottom bar matching Screenshot 15
        HorizontalDivider(color = AppColors.Divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.Background)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (task.creatorUsername.isNotBlank()) "创建者：@${task.creatorUsername}" else "已同步云端",
                fontSize = 13.sp,
                color = AppColors.TextMuted
            )
            IconButton(onClick = {
                if (confirmBeforeDelete) {
                    showConfirmDelete = true
                } else {
                    onDelete(task)
                    onBack()
                }
            }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = AppColors.TextSecondary)
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = AppColors.Dialog,
            title = { Text("删除任务？", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = { Text("确定删除「${task.title}」吗？此操作无法撤销。", color = AppColors.TextSecondary, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmDelete = false
                    onDelete(task)
                    onBack()
                }) { Text("删除", color = AppColors.Danger, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (showRecurrenceDialog) {
        AlertDialog(
            onDismissRequest = { showRecurrenceDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("重复", color = AppColors.TextPrimary) },
            text = {
                Column {
                    CloudThemes.recurrenceLabels.forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdate(task.copy(recurrenceRule = key)); showRecurrenceDialog = false }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                label,
                                fontSize = 15.sp,
                                color = if (task.recurrenceRule == key) AppColors.AccentBlue else AppColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (task.recurrenceRule == key) Icon(Icons.Default.Check, null, tint = AppColors.AccentBlue)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showRecurrenceDialog = false
                                showCustomRecurrenceDialog = true
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isCustom = task.recurrenceRule.startsWith("custom:")
                        Text(
                            if (isCustom) "自定义 (${com.cloudtodo.util.RecurrenceHelper.formatCompact(task.recurrenceRule, startOfWeek)})" else "自定义",
                            fontSize = 15.sp,
                            color = if (isCustom) AppColors.AccentBlue else AppColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCustom) Icon(Icons.Default.Check, null, tint = AppColors.AccentBlue)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRecurrenceDialog = false }) { Text("关闭", color = AppColors.AccentBlue) } }
        )
    }

    if (showListDialog) {
        AlertDialog(
            onDismissRequest = { showListDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("移动到清单", color = AppColors.TextPrimary) },
            text = {
                Column {
                    allLists.forEach { list ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdate(task.copy(listId = list.id)); showListDialog = false }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(list.name, fontSize = 15.sp, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                            if (task.listId == list.id) Icon(Icons.Default.Check, null, tint = AppColors.AccentBlue)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showListDialog = false }) { Text("关闭", color = AppColors.AccentBlue) } }
        )
    }

    if (showRemindDialog) {
        val now = LocalTime.now()
        val inOneHour = now.plusHours(1)
        val inOneHourDate = if (inOneHour.isBefore(now)) tomorrow else today
        val inOneHourStr = String.format(Locale.US, "%02d:%02d", inOneHour.hour, inOneHour.minute)
        AlertDialog(
            onDismissRequest = { showRemindDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("设置提醒时间", color = AppColors.TextPrimary) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showRemindDialog = false
                                onUpdate(task.copy(dueDate = inOneHourDate, dueTime = inOneHourStr))
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1 小时后", fontSize = 15.sp, color = AppColors.TextPrimary)
                        Text(inOneHourStr, fontSize = 14.sp, color = AppColors.TextSecondary)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showRemindDialog = false
                                val d = if (now.hour >= 20) tomorrow else today
                                onUpdate(task.copy(dueDate = d, dueTime = "20:00"))
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (now.hour >= 20) "明晚" else "今晚", fontSize = 15.sp, color = AppColors.TextPrimary)
                        Text("20:00", fontSize = 14.sp, color = AppColors.TextSecondary)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showRemindDialog = false
                                onUpdate(task.copy(dueDate = tomorrow, dueTime = "09:00"))
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("明天早上", fontSize = 15.sp, color = AppColors.TextPrimary)
                        Text("09:00", fontSize = 14.sp, color = AppColors.TextSecondary)
                    }
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showRemindDialog = false
                                dtPickerTab = 0
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("选择日期和时间...", fontSize = 15.sp, color = AppColors.AccentBlue, fontWeight = FontWeight.Medium)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRemindDialog = false }) { Text("取消", color = AppColors.TextSecondary) } }
        )
    }

    dtPickerTab?.let { tab ->
        val baseDate = runCatching { LocalDate.parse(task.dueDate) }.getOrNull() ?: todayDate
        val baseTime = runCatching {
            if (!task.dueTime.isNullOrBlank()) LocalTime.parse(task.dueTime) else null
        }.getOrNull()
        DateTimePickerDialog(
            initialDate = baseDate,
            initialTime = baseTime,
            initialTab = tab,
            startOfWeek = startOfWeek,
            accent = AppColors.AccentBlue,
            onDismiss = { dtPickerTab = null },
            onConfirm = { pickedDate, pickedTime ->
                val timeStr = pickedTime?.let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
                onUpdate(task.copy(dueDate = pickedDate.toString(), dueTime = timeStr))
                dtPickerTab = null
            }
        )
    }

    if (showCustomRecurrenceDialog) {
        val baseDate = runCatching { LocalDate.parse(task.dueDate) }.getOrNull() ?: todayDate
        CustomRecurrenceDialog(
            initialRule = task.recurrenceRule,
            baseDate = baseDate,
            startOfWeek = startOfWeek,
            accent = AppColors.AccentTeal,
            onDismiss = { showCustomRecurrenceDialog = false },
            onConfirm = { rule ->
                onUpdate(task.copy(recurrenceRule = rule))
                showCustomRecurrenceDialog = false
            }
        )
    }
}

@Composable
private fun DarkSettingRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    subtitle: String? = null,
    labelColor: Color,
    trailingClear: Boolean,
    onClear: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = labelColor)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 12.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (trailingClear) {
            IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "清除", tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}
