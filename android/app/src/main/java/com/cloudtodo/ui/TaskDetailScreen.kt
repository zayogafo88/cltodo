package com.cloudtodo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
    onBack: () -> Unit,
    onUpdate: (TaskEntity) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit,
    onAddStep: (task: TaskEntity, title: String) -> Unit,
    onToggleStep: (task: TaskEntity, step: TaskStepDto) -> Unit,
    onDeleteStep: (task: TaskEntity, step: TaskStepDto) -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now().toString() }
    val isMyDay = task.myDayDate == today
    val steps = remember(task.stepsJson) { task.parseSteps() }

    var titleText by remember(task.id, task.title) { mutableStateOf(task.title) }
    var noteText by remember(task.id, task.note) { mutableStateOf(task.note) }
    var newStepText by remember { mutableStateOf("") }
    var showRecurrenceDialog by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }

    val currentListName = allLists.find { it.id == task.listId }?.let { "${it.icon} ${it.name}" } ?: "任务"

    fun commitFields() {
        val nextTitle = titleText.trim().ifBlank { task.title }
        if (nextTitle != task.title || noteText != task.note) {
            onUpdate(task.copy(title = nextTitle, note = noteText))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F6F8))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Pure white top bar
        Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { commitFields(); onBack() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = Color(0xFF1F2937))
                }
                Text(parentTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF111827))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top White Section: Title + Subtask steps
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (task.isCompleted) Color(0xFF3B5BDB) else Color.Transparent)
                                .border(1.8.dp, if (task.isCompleted) Color(0xFF3B5BDB) else Color(0xFF6B7280), CircleShape)
                                .clickable { onToggleComplete(task) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (task.isCompleted) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.size(14.dp))
                        BasicTextField(
                            value = titleText,
                            onValueChange = { titleText = it },
                            textStyle = TextStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (task.isCompleted) Color(0xFF9CA3AF) else Color(0xFF111827),
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onUpdate(task.copy(isImportant = !task.isImportant)) }) {
                            Icon(
                                if (task.isImportant) Icons.Default.Star else Icons.Outlined.StarOutline,
                                contentDescription = "重要",
                                tint = if (task.isImportant) Color(0xFFF59E0B) else Color(0xFF6B7280)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Subtask steps
                    steps.forEach { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (step.isCompleted) Color(0xFF3B5BDB) else Color.Transparent)
                                    .border(1.5.dp, if (step.isCompleted) Color(0xFF3B5BDB) else Color(0xFF94A3B8), CircleShape)
                                    .clickable { onToggleStep(task, step) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (step.isCompleted) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = step.title,
                                fontSize = 15.sp,
                                color = if (step.isCompleted) Color(0xFF9CA3AF) else Color(0xFF374151),
                                textDecoration = if (step.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteStep(task, step) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "删除步骤", tint = Color(0xFF9CA3AF), modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Inline add step row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(21.dp))
                        Spacer(Modifier.size(12.dp))
                        BasicTextField(
                            value = newStepText,
                            onValueChange = { newStepText = it },
                            textStyle = TextStyle(fontSize = 15.sp, color = Color(0xFF1F2937)),
                            decorationBox = { inner ->
                                if (newStepText.isEmpty()) Text("下一步", color = Color(0xFF2563EB), fontSize = 15.sp)
                                inner()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (newStepText.isNotBlank()) {
                            TextButton(onClick = {
                                onAddStep(task, newStepText.trim())
                                newStepText = ""
                            }) {
                                Text("添加", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Grouped Native Setting Rows (DatePicker / TimePicker / Recurrence / List)
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    SettingRow(
                        icon = Icons.Outlined.WbSunny,
                        iconTint = if (isMyDay) Color(0xFF2563EB) else Color(0xFF6B7280),
                        label = if (isMyDay) "已添加到「我的一天」" else "添加到「我的一天」",
                        labelColor = if (isMyDay) Color(0xFF2563EB) else Color(0xFF374151),
                        trailingClear = isMyDay,
                        onClear = { onUpdate(task.copy(myDayDate = null)) },
                        onClick = { onUpdate(task.copy(myDayDate = if (isMyDay) null else today)) }
                    )
                    HorizontalDivider(color = Color(0xFFF3F4F6), modifier = Modifier.padding(start = 52.dp))

                    SettingRow(
                        icon = Icons.Outlined.Notifications,
                        iconTint = if (!task.dueTime.isNullOrBlank()) Color(0xFF2563EB) else Color(0xFF6B7280),
                        label = if (!task.dueTime.isNullOrBlank()) "提醒时间：${task.dueTime}" else "设置提醒时间",
                        labelColor = if (!task.dueTime.isNullOrBlank()) Color(0xFF2563EB) else Color(0xFF374151),
                        trailingClear = !task.dueTime.isNullOrBlank(),
                        onClear = { onUpdate(task.copy(dueTime = null)) },
                        onClick = {
                            val now = LocalTime.now()
                            val initH = task.dueTime?.substringBefore(":")?.toIntOrNull() ?: now.hour
                            val initM = task.dueTime?.substringAfter(":")?.toIntOrNull() ?: now.minute
                            TimePickerDialog(context, { _, h, m ->
                                val timeStr = String.format(Locale.US, "%02d:%02d", h, m)
                                val dateStr = task.dueDate ?: today
                                onUpdate(task.copy(dueDate = dateStr, dueTime = timeStr))
                            }, initH, initM, true).show()
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF3F4F6), modifier = Modifier.padding(start = 52.dp))

                    SettingRow(
                        icon = Icons.Outlined.CalendarMonth,
                        iconTint = if (!task.dueDate.isNullOrBlank()) Color(0xFF2563EB) else Color(0xFF6B7280),
                        label = if (!task.dueDate.isNullOrBlank()) "到期日期：${task.dueDate}" else "添加截止日期",
                        labelColor = if (!task.dueDate.isNullOrBlank()) Color(0xFF2563EB) else Color(0xFF374151),
                        trailingClear = !task.dueDate.isNullOrBlank(),
                        onClear = { onUpdate(task.copy(dueDate = null, dueTime = null)) },
                        onClick = {
                            val parsed = runCatching { LocalDate.parse(task.dueDate) }.getOrNull() ?: LocalDate.now()
                            DatePickerDialog(context, { _, y, mZero, d ->
                                val dateStr = String.format(Locale.US, "%04d-%02d-%02d", y, mZero + 1, d)
                                onUpdate(task.copy(dueDate = dateStr))
                            }, parsed.year, parsed.monthValue - 1, parsed.dayOfMonth).show()
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF3F4F6), modifier = Modifier.padding(start = 52.dp))

                    SettingRow(
                        icon = Icons.Outlined.Repeat,
                        iconTint = if (task.recurrenceRule != "none") Color(0xFF0D9488) else Color(0xFF6B7280),
                        label = "重复：${CloudThemes.recurrenceLabels[task.recurrenceRule] ?: "不重复"}",
                        labelColor = if (task.recurrenceRule != "none") Color(0xFF0D9488) else Color(0xFF374151),
                        trailingClear = task.recurrenceRule != "none",
                        onClear = { onUpdate(task.copy(recurrenceRule = "none")) },
                        onClick = { showRecurrenceDialog = true }
                    )
                    HorizontalDivider(color = Color(0xFFF3F4F6), modifier = Modifier.padding(start = 52.dp))

                    SettingRow(
                        icon = Icons.AutoMirrored.Outlined.List,
                        iconTint = Color(0xFF6B7280),
                        label = "归属清单：$currentListName",
                        labelColor = Color(0xFF374151),
                        trailingClear = false,
                        onClear = {},
                        onClick = { showListDialog = true }
                    )
                }
            }

            // Borderless White Note Section
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("备注", fontSize = 13.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.Medium)
                    BasicTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        textStyle = TextStyle(fontSize = 15.sp, color = Color(0xFF1F2937), lineHeight = 22.sp),
                        decorationBox = { inner ->
                            if (noteText.isEmpty()) Text("添加备注...", color = Color(0xFF9CA3AF), fontSize = 15.sp)
                            inner()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                    )
                    if (noteText != task.note || titleText.trim() != task.title) {
                        TextButton(onClick = { commitFields() }, modifier = Modifier.align(Alignment.End)) {
                            Text("保存更改", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Minimalist bottom bar
        Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column {
                HorizontalDivider(color = Color(0xFFEEEEEE))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (task.creatorUsername.isNotBlank()) "创建者：@${task.creatorUsername}" else "已同步云端",
                        fontSize = 12.sp,
                        color = Color(0xFF6B7280)
                    )
                    IconButton(onClick = { onDelete(task); onBack() }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = Color(0xFF6B7280))
                    }
                }
            }
        }
    }

    if (showRecurrenceDialog) {
        AlertDialog(
            onDismissRequest = { showRecurrenceDialog = false },
            title = { Text("选择重复规则") },
            text = {
                Column {
                    CloudThemes.recurrenceLabels.forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdate(task.copy(recurrenceRule = key))
                                    showRecurrenceDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                label,
                                fontSize = 15.sp,
                                fontWeight = if (task.recurrenceRule == key) FontWeight.Bold else FontWeight.Normal,
                                color = if (task.recurrenceRule == key) Color(0xFF2563EB) else Color(0xFF1F2937),
                                modifier = Modifier.weight(1f)
                            )
                            if (task.recurrenceRule == key) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF2563EB))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRecurrenceDialog = false }) { Text("关闭") } }
        )
    }

    if (showListDialog) {
        AlertDialog(
            onDismissRequest = { showListDialog = false },
            title = { Text("移动到清单") },
            text = {
                Column {
                    allLists.forEach { list ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdate(task.copy(listId = list.id))
                                    showListDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${list.icon}  ${list.name}", fontSize = 15.sp, modifier = Modifier.weight(1f))
                            if (task.listId == list.id) Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF2563EB))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showListDialog = false }) { Text("关闭") } }
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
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
        Text(label, fontSize = 15.sp, color = labelColor, modifier = Modifier.weight(1f))
        if (trailingClear) {
            IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "清除", tint = Color(0xFF9CA3AF), modifier = Modifier.size(18.dp))
            }
        }
    }
}
