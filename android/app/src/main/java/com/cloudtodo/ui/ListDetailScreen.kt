package com.cloudtodo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.TaskEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListDetailScreen(
    title: String,
    icon: String,
    themeKey: String,
    isCustomList: Boolean,
    tasks: List<TaskEntity>,
    allLists: List<ListEntity>,
    onBack: () -> Unit,
    onChangeTheme: (String) -> Unit,
    onAddTask: (title: String, dueDate: String?, dueTime: String?) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onToggleImportant: (TaskEntity) -> Unit,
    onUpdateTask: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit
) {
    val preset = CloudThemes.byKey(themeKey)
    val today = remember { LocalDate.now() }
    var showCompleted by remember { mutableStateOf(true) }
    var newTitle by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf<String?>(null) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }

    val pending = tasks.filter { !it.isCompleted }
    val done = tasks.filter { it.isCompleted }

    Box(modifier = Modifier.fillMaxSize().background(preset.brush)) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.2f),
                    onClick = onBack
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("目录", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (isCustomList) {
                    Row(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudThemes.presets.forEach { t ->
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(t.brush)
                                    .border(
                                        width = if (t.key == themeKey) 2.dp else 1.dp,
                                        color = Color.White,
                                        shape = CircleShape
                                    )
                                    .clickable { onChangeTheme(t.key) }
                            )
                        }
                    }
                }
            }

            // Title Header
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text("$icon $title", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text("${today} · ${pending.size} 项未完成", fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
            }

            // Task Cards
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(pending, key = { it.id }) { task ->
                    TaskCardItem(
                        task = task,
                        onToggleComplete = { onToggleComplete(task) },
                        onToggleImportant = { onToggleImportant(task) },
                        onClick = { editingTask = task }
                    )
                }

                if (done.isNotEmpty()) {
                    item {
                        Surface(
                            color = Color.Black.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp),
                            onClick = { showCompleted = !showCompleted },
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            Text(
                                text = "${if (showCompleted) "▾" else "▸"} 已完成  ${done.size}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (showCompleted) {
                        items(done, key = { it.id }) { task ->
                            TaskCardItem(
                                task = task,
                                onToggleComplete = { onToggleComplete(task) },
                                onToggleImportant = { onToggleImportant(task) },
                                onClick = { editingTask = task }
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }

            // Floating Quick Add Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.97f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            placeholder = { Text("添加任务...", fontSize = 15.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val t = newTitle.trim()
                                if (t.isNotEmpty()) {
                                    val (d, tm) = when (selectedPreset) {
                                        "今天 14:00" -> today.toString() to "14:00"
                                        "今晚 19:00" -> today.toString() to "19:00"
                                        "明天 09:00" -> today.plusDays(1).toString() to "09:00"
                                        "1 小时后" -> {
                                            val plus = LocalTime.now().plusHours(1)
                                            today.toString() to plus.format(DateTimeFormatter.ofPattern("HH:mm"))
                                        }
                                        else -> null to null
                                    }
                                    onAddTask(t, d, tm)
                                    newTitle = ""
                                    selectedPreset = null
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = preset.primaryColor)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "添加")
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("今天 14:00", "今晚 19:00", "明天 09:00", "1 小时后").forEach { label ->
                            val active = selectedPreset == label
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) preset.primaryColor else Color(0xFFF1F5F9),
                                onClick = { selectedPreset = if (active) null else label }
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else Color(0xFF475569),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Material 3 Bottom Sheet Task Editor
    editingTask?.let { current ->
        var editTitle by remember(current.id) { mutableStateOf(current.title) }
        var editDate by remember(current.id) { mutableStateOf(current.dueDate ?: "") }
        var editTime by remember(current.id) { mutableStateOf(current.dueTime ?: "") }
        var editNote by remember(current.id) { mutableStateOf(current.note) }
        var editRecurrence by remember(current.id) { mutableStateOf(current.recurrenceRule) }
        var editListId by remember(current.id) { mutableStateOf(current.listId) }

        ModalBottomSheet(onDismissRequest = { editingTask = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("编辑任务", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("任务标题") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editDate,
                        onValueChange = { editDate = it },
                        label = { Text("日期 YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = editTime,
                        onValueChange = { editTime = it },
                        label = { Text("时间 HH:mm") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                // Recurrence chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CloudThemes.recurrenceLabels.forEach { (key, label) ->
                        val active = editRecurrence == key
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Color(0xFF3B5BDB) else Color(0xFFF1F5F9),
                            onClick = { editRecurrence = key }
                        ) {
                            Text(
                                label,
                                color = if (active) Color.White else Color(0xFF475569),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // List selector chips
                if (allLists.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allLists.forEach { list ->
                            val active = editListId == list.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) Color(0xFF0F172A) else Color(0xFFF1F5F9),
                                onClick = { editListId = list.id }
                            ) {
                                Text(
                                    "${list.icon} ${list.name}",
                                    color = if (active) Color.White else Color(0xFF334155),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = editNote,
                    onValueChange = { editNote = it },
                    label = { Text("备注") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        onDeleteTask(current)
                        editingTask = null
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626))
                        Spacer(Modifier.size(4.dp))
                        Text("删除任务", color = Color(0xFFDC2626))
                    }
                    Button(
                        onClick = {
                            onUpdateTask(
                                current.copy(
                                    title = editTitle.trim().ifBlank { current.title },
                                    listId = editListId,
                                    dueDate = editDate.trim().ifBlank { null },
                                    dueTime = editTime.trim().ifBlank { null },
                                    recurrenceRule = editRecurrence,
                                    note = editNote
                                )
                            )
                            editingTask = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = preset.primaryColor)
                    ) {
                        Text("保存修改", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun TaskCardItem(
    task: TaskEntity,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (task.isCompleted) Color.White.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.97f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (task.isCompleted) 0.dp else 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (task.isCompleted) Color(0xFF3B5BDB) else Color.Transparent)
                    .border(2.dp, if (task.isCompleted) Color(0xFF3B5BDB) else Color(0xFFCBD5E1), CircleShape)
                    .clickable(onClick = onToggleComplete),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (task.isCompleted) Color(0xFF94A3B8) else Color(0xFF0F172A),
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                val metaParts = buildList {
                    if (!task.dueDate.isNullOrBlank()) add("⏰ ${task.dueDate.takeLast(5)} ${task.dueTime ?: "全天"}")
                    if (task.recurrenceRule != "none") add("🔁 ${CloudThemes.recurrenceLabels[task.recurrenceRule] ?: task.recurrenceRule}")
                    if (task.creatorUsername.isNotBlank()) add("@${task.creatorUsername}")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  ·  "),
                        fontSize = 12.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            IconButton(onClick = onToggleImportant) {
                Icon(
                    imageVector = if (task.isImportant) Icons.Default.Star else Icons.Outlined.StarOutline,
                    contentDescription = "重要",
                    tint = if (task.isImportant) Color(0xFFF59E0B) else Color(0xFFCBD5E1)
                )
            }
        }
    }
}
