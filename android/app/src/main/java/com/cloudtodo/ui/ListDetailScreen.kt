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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.TaskEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListDetailScreen(
    title: String,
    subtitle: String,
    themeKey: String,
    isCustomList: Boolean,
    isDefaultList: Boolean,
    isShared: Boolean,
    tasks: List<TaskEntity>,
    listNameById: Map<String, String>,
    showListNameOnCards: Boolean,
    onBack: () -> Unit,
    onChangeTheme: (String) -> Unit,
    onOpenShare: () -> Unit,
    onRenameList: () -> Unit,
    onDeleteList: () -> Unit,
    onAddTask: (title: String, dueDate: String?, dueTime: String?) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onToggleImportant: (TaskEntity) -> Unit,
    onOpenTaskDetail: (TaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit
) {
    val preset = CloudThemes.byKey(themeKey)
    val today = remember { LocalDate.now() }
    val haptic = LocalHapticFeedback.current

    var showCompleted by remember { mutableStateOf(true) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showQuickAddSheet by remember { mutableStateOf(false) }

    val pending = tasks.filter { !it.isCompleted }
    val done = tasks.filter { it.isCompleted }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(preset.brush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Minimal edge-to-edge top app bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                if (isCustomList && !isDefaultList) {
                    IconButton(onClick = onOpenShare) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = "共享清单", tint = Color.White)
                    }
                }
                if (isCustomList) {
                    IconButton(onClick = { showThemeSheet = true }) {
                        Icon(Icons.Outlined.Palette, contentDescription = "切换主题", tint = Color.White)
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "更多", tint = Color.White)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (!isDefaultList) {
                                DropdownMenuItem(
                                    text = { Text("共享清单 / 管理成员") },
                                    onClick = { showMenu = false; onOpenShare() }
                                )
                                DropdownMenuItem(
                                    text = { Text("重命名与更换图标") },
                                    onClick = { showMenu = false; onRenameList() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("更改渐变主题") },
                                onClick = { showMenu = false; showThemeSheet = true }
                            )
                            if (!isDefaultList) {
                                DropdownMenuItem(
                                    text = { Text("删除此清单", color = Color(0xFFDC2626)) },
                                    onClick = { showMenu = false; onDeleteList() }
                                )
                            }
                        }
                    }
                }
            }

            // Large clean title header matching Microsoft To Do Android
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                Text(
                    text = title,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = subtitle,
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                    if (isShared) {
                        Surface(
                            color = Color.White.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(999.dp),
                            onClick = onOpenShare
                        ) {
                            Text(
                                text = "共享中",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Compact 10dp rounded white cards with tight 5dp spacing + Swipe gestures
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(pending, key = { it.id }) { task ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            when (value) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleComplete(task)
                                    false
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDeleteTask(task)
                                    true
                                }
                                else -> false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            val isComplete = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                            val bg = if (isComplete) Color(0xFF10B981) else Color(0xFFEF4444)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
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
                        CompactTaskRow(
                            task = task,
                            listLabel = if (showListNameOnCards) listNameById[task.listId] else null,
                            onToggleComplete = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleComplete(task)
                            },
                            onToggleImportant = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleImportant(task)
                            },
                            onClick = { onOpenTaskDetail(task) }
                        )
                    }
                }

                if (done.isNotEmpty()) {
                    item {
                        Surface(
                            color = Color.Black.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(8.dp),
                            onClick = { showCompleted = !showCompleted },
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = "${if (showCompleted) "⌄" else "›"}  已完成   ${done.size}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (showCompleted) {
                        items(done, key = { it.id }) { task ->
                            CompactTaskRow(
                                task = task,
                                listLabel = if (showListNameOnCards) listNameById[task.listId] else null,
                                onToggleComplete = { onToggleComplete(task) },
                                onToggleImportant = { onToggleImportant(task) },
                                onClick = { onOpenTaskDetail(task) }
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(88.dp)) }
            }
        }

        // Single clean Microsoft To Do circular FAB (no bulky permanent bottom bar!)
        FloatingActionButton(
            onClick = { showQuickAddSheet = true },
            shape = CircleShape,
            containerColor = preset.primaryColor,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
                .size(58.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "添加任务", modifier = Modifier.size(28.dp))
        }
    }

    // Lightweight Quick-Add Bottom Sheet (hugs soft keyboard via imePadding)
    if (showQuickAddSheet) {
        var newTitle by remember { mutableStateOf("") }
        var selectedPreset by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(onDismissRequest = { showQuickAddSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        placeholder = { Text("添加任务...", fontSize = 16.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (newTitle.isNotBlank()) preset.primaryColor else Color(0xFFE2E8F0),
                        onClick = {
                            val trimmed = newTitle.trim()
                            if (trimmed.isNotEmpty()) {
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
                                onAddTask(trimmed, d, tm)
                                showQuickAddSheet = false
                            }
                        },
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, contentDescription = "创建", tint = Color.White)
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("今天 14:00", "今晚 19:00", "明天 09:00", "1 小时后").forEach { label ->
                        val active = selectedPreset == label
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) preset.primaryColor.copy(alpha = 0.14f) else Color(0xFFF1F5F9),
                            onClick = { selectedPreset = if (active) null else label }
                        ) {
                            Text(
                                text = label,
                                color = if (active) preset.primaryColor else Color(0xFF475569),
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Theme Picker Bottom Sheet
    if (showThemeSheet) {
        ModalBottomSheet(onDismissRequest = { showThemeSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("选择清单主题", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CloudThemes.presets.forEach { t ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                onChangeTheme(t.key)
                                showThemeSheet = false
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(t.brush)
                                    .border(
                                        width = if (t.key == themeKey) 3.dp else 0.dp,
                                        color = Color(0xFF0F172A),
                                        shape = CircleShape
                                    )
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(t.label, fontSize = 11.sp, color = Color(0xFF475569))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun CompactTaskRow(
    task: TaskEntity,
    listLabel: String?,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onClick: () -> Unit
) {
    val steps = remember(task.stepsJson) { task.parseSteps() }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (task.isCompleted) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.96f),
        shadowElevation = if (task.isCompleted) 0.dp else 1.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (task.isCompleted) Color(0xFF3B5BDB) else Color.Transparent)
                    .border(
                        width = 1.6.dp,
                        color = if (task.isCompleted) Color(0xFF3B5BDB) else Color(0xFF6B7280),
                        shape = CircleShape
                    )
                    .clickable(onClick = onToggleComplete),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.size(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = if (task.isCompleted) Color(0xFF6B7280) else Color(0xFF111827),
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                val metaParts = buildList {
                    if (!listLabel.isNullOrBlank()) add(listLabel)
                    if (!task.dueDate.isNullOrBlank()) add("${task.dueDate.takeLast(5)} ${task.dueTime ?: "全天"}")
                    if (task.recurrenceRule != "none") add(CloudThemes.recurrenceLabels[task.recurrenceRule] ?: task.recurrenceRule)
                    if (steps.isNotEmpty()) add("${steps.count { it.isCompleted }}/${steps.size} 步")
                    if (task.note.isNotBlank()) add("备注")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        fontSize = 12.sp,
                        color = Color(0xFF6B7280),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            IconButton(onClick = onToggleImportant, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (task.isImportant) Icons.Default.Star else Icons.Outlined.StarOutline,
                    contentDescription = "重要",
                    tint = if (task.isImportant) Color(0xFFF59E0B) else Color(0xFF6B7280),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}
