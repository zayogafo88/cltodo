package com.cloudtodo.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.ListGroupEntity
import com.cloudtodo.data.TaskEntity
import kotlinx.coroutines.delay

sealed class SelectedDestination {
    data class Smart(val key: String, val title: String, val theme: String) : SelectedDestination()
    data class CustomList(val list: ListEntity) : SelectedDestination()
    data object Timeline : SelectedDestination()
}

@Composable
fun HomeScreen(
    today: String,
    username: String,
    serverUrl: String,
    lists: List<ListEntity>,
    groups: List<ListGroupEntity>,
    tasks: List<TaskEntity>,
    showDueTodayInMyDay: Boolean = true,
    isSyncing: Boolean,
    isOnline: Boolean = true,
    pendingCount: Int = 0,
    authExpired: Boolean = false,
    isGuest: Boolean = false,
    lastSyncAtMs: Long = 0L,
    onReLoginClick: () -> Unit = {},
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDestination: (SelectedDestination) -> Unit,
    onOpenTask: (TaskEntity) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onToggleImportant: (TaskEntity) -> Unit,
    onCreateList: () -> Unit,
    onCreateGroup: () -> Unit,
    onToggleGroupCollapse: (ListGroupEntity) -> Unit,
    onManageGroupLists: (ListGroupEntity) -> Unit,
    onRenameGroup: (ListGroupEntity) -> Unit,
    onUngroupAndDelete: (ListGroupEntity) -> Unit,
    onJoinSharedList: () -> Unit,
    onScanToJoin: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val myDayCount = tasks.count { !it.isCompleted && (it.myDayDate == today || (showDueTodayInMyDay && it.dueDate == today)) }
    val importantCount = tasks.count { !it.isCompleted && it.isImportant }
    val plannedCount = tasks.count { !it.isCompleted && (!it.dueDate.isNullOrBlank() || it.recurrenceRule != "none") }
    val defaultList = lists.find { it.isDefault }
    val customLists = lists.filter { !it.isDefault }
    val groupIds = remember(groups) { groups.map { it.id }.toSet() }
    val ungroupedCustomLists = remember(customLists, groupIds) {
        customLists.filter { it.groupId.isNullOrBlank() || it.groupId !in groupIds }
    }

    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    BackHandler(enabled = searchOpen) {
        keyboardController?.hide()
        searchQuery = ""
        searchOpen = false
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(60)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (searchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.Surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.size(14.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                    cursorBrush = SolidColor(AppColors.AccentBlue),
                    singleLine = true,
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) Text("搜索任务、备注...", color = AppColors.TextMuted, fontSize = 16.sp)
                        inner()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFocusRequester)
                )
                IconButton(
                    onClick = {
                        if (searchQuery.isNotEmpty()) {
                            searchQuery = ""
                        } else {
                            keyboardController?.hide()
                            searchOpen = false
                        }
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = AppColors.TextSecondary)
                }
            }
            HorizontalDivider(color = AppColors.Divider)
        } else {
            // Top header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AppColors.AccentBlue.copy(alpha = 0.2f))
                        .clickable { onRefresh() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = username.take(1).uppercase().ifBlank { "U" },
                        color = AppColors.AccentBlue,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
                Spacer(Modifier.size(12.dp))
                val syncText = when {
                    isGuest -> "本地模式 · 点此登录同步"
                    authExpired -> "登录已过期 · 点此重登"
                    !isOnline && pendingCount > 0 -> "离线 · 待同步 $pendingCount 项"
                    !isOnline -> "离线模式"
                    isSyncing -> "正在同步..."
                    pendingCount > 0 -> "待同步 $pendingCount 项"
                    lastSyncAtMs > 0L -> {
                        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                        "已同步 ${fmt.format(java.util.Date(lastSyncAtMs))}"
                    }
                    else -> serverUrl.removePrefix("https://").removePrefix("http://")
                }
                val syncColor = when {
                    isGuest -> AppColors.AccentBlue
                    authExpired || pendingCount > 0 -> Color(0xFFD97706)
                    !isOnline -> AppColors.TextMuted
                    isSyncing -> AppColors.AccentBlue
                    lastSyncAtMs > 0L -> Color(0xFF059669)
                    else -> AppColors.TextMuted
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isGuest) "本地离线用户" else username.ifBlank { "CloudToDo" },
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        color = AppColors.TextPrimary
                    )
                    Text(
                        text = syncText,
                        fontSize = 12.sp,
                        color = syncColor
                    )
                }
                Box {
                    IconButton(onClick = { if (authExpired || isGuest) onReLoginClick() else onRefresh() }) {
                        Icon(
                            Icons.Outlined.Sync,
                            contentDescription = "同步",
                            tint = if (isGuest) AppColors.AccentBlue else if (authExpired || pendingCount > 0) Color(0xFFD97706) else AppColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (pendingCount > 0 && !isSyncing) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 10.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD97706))
                        )
                    }
                }
                IconButton(onClick = { searchOpen = true }) {
                    Icon(Icons.Outlined.Search, contentDescription = "搜索", tint = AppColors.TextSecondary, modifier = Modifier.size(24.dp))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "设置", tint = AppColors.TextSecondary, modifier = Modifier.size(22.dp))
                }
            }
            if (authExpired) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFFBEB))
                        .clickable { onReLoginClick() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "登录状态已过期，本地修改已安全保留，点击重新登录同步",
                        color = Color(0xFF92400E),
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "重登",
                        color = Color(0xFFB45309),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (searchOpen && searchQuery.isNotBlank()) {
            val q = searchQuery.trim().lowercase()
            val matched = tasks.filter { it.title.lowercase().contains(q) || it.note.lowercase().contains(q) }
            LazyColumn(modifier = Modifier.weight(1f)) {
                if (matched.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                            Text("没有找到匹配的任务", color = AppColors.TextMuted, fontSize = 14.sp)
                        }
                    }
                } else {
                    items(matched, key = { it.id }) { task ->
                        val steps = remember(task.stepsJson) { task.parseSteps() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppColors.Surface)
                                .clickable { onOpenTask(task) }
                                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Checkable completion circle in search results
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (task.isCompleted) AppColors.AccentBlue else Color.Transparent)
                                    .border(1.5.dp, if (task.isCompleted) AppColors.AccentBlue else AppColors.TextSecondary, CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleComplete(task)
                                    },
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
                                val meta = buildList {
                                    lists.find { it.id == task.listId }?.let { add(it.name) }
                                    if (steps.isNotEmpty()) add("${steps.count { it.isCompleted }}/${steps.size} 步")
                                    if (!task.dueDate.isNullOrBlank()) add("${task.dueDate} ${task.dueTime ?: "全天"}")
                                }
                                if (meta.isNotEmpty()) {
                                    Text(meta.joinToString(" · "), fontSize = 12.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleImportant(task)
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (task.isImportant) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "重要",
                                    tint = if (task.isImportant) AppColors.AccentBlue else AppColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = AppColors.Divider, thickness = 0.8.dp)
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    DarkDirectoryRow(
                        icon = Icons.Outlined.WbSunny,
                        iconTint = if (AppColors.IsDark) Color(0xFFD1D5DB) else Color(0xFF4B5563),
                        title = "我的一天",
                        count = myDayCount,
                        onClick = { onOpenDestination(SelectedDestination.Smart("myday", "我的一天", "theme-aurora")) }
                    )
                }
                item {
                    DarkDirectoryRow(
                        icon = Icons.Outlined.StarOutline,
                        iconTint = AppColors.AccentRose,
                        title = "重要",
                        count = importantCount,
                        onClick = { onOpenDestination(SelectedDestination.Smart("important", "重要", "theme-rose")) }
                    )
                }
                item {
                    DarkDirectoryRow(
                        icon = Icons.Outlined.CalendarMonth,
                        iconTint = AppColors.AccentTeal,
                        title = "计划内",
                        count = plannedCount,
                        onClick = { onOpenDestination(SelectedDestination.Smart("planned", "计划内", "theme-teal")) }
                    )
                }
                item {
                    DarkDirectoryRow(
                        icon = Icons.Outlined.Schedule,
                        iconTint = AppColors.AccentBlue,
                        title = "日历时间轴",
                        count = 0,
                        onClick = { onOpenDestination(SelectedDestination.Timeline) }
                    )
                }
                defaultList?.let { def ->
                    val defCount = tasks.count { !it.isCompleted && it.listId == def.id }
                    item {
                        DarkDirectoryRow(
                            icon = Icons.Outlined.Home,
                            iconTint = AppColors.AccentGreen,
                            title = def.name,
                            count = defCount,
                            onClick = { onOpenDestination(SelectedDestination.CustomList(def)) }
                        )
                    }
                }

                item {
                    HorizontalDivider(
                        color = AppColors.Divider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                items(ungroupedCustomLists, key = { it.id }) { list ->
                    val count = tasks.count { !it.isCompleted && it.listId == list.id }
                    CustomListRow(
                        list = list,
                        count = count,
                        indented = false,
                        onClick = { onOpenDestination(SelectedDestination.CustomList(list)) }
                    )
                }

                items(groups, key = { "group_${it.id}" }) { group ->
                    val memberLists = customLists.filter { it.groupId == group.id }
                    var menuOpen by remember(group.id) { mutableStateOf(false) }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleGroupCollapse(group) }
                                .padding(start = 20.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = AppColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.MoreVert,
                                        contentDescription = "分组操作",
                                        tint = AppColors.TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                    modifier = Modifier.background(AppColors.Dialog)
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Outlined.List, null, tint = AppColors.TextSecondary)
                                        },
                                        text = { Text("添加/删除列表", color = AppColors.TextPrimary) },
                                        onClick = { menuOpen = false; onManageGroupLists(group) }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Edit, null, tint = AppColors.TextSecondary)
                                        },
                                        text = { Text("重命名组", color = AppColors.TextPrimary) },
                                        onClick = { menuOpen = false; onRenameGroup(group) }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Workspaces, null, tint = AppColors.TextSecondary)
                                        },
                                        text = { Text("取消分组列表", color = AppColors.TextPrimary) },
                                        onClick = { menuOpen = false; onUngroupAndDelete(group) }
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onToggleGroupCollapse(group) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (group.isCollapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                    contentDescription = if (group.isCollapsed) "展开" else "折叠",
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        if (!group.isCollapsed) {
                            if (memberLists.isEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onManageGroupLists(group) }
                                        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.5.dp)
                                            .height(34.dp)
                                            .background(AppColors.Divider)
                                    )
                                    Spacer(Modifier.size(22.dp))
                                    Text(
                                        text = "点击此处以添加列表",
                                        fontSize = 14.sp,
                                        color = AppColors.TextMuted
                                    )
                                }
                            } else {
                                memberLists.forEach { list ->
                                    val count = tasks.count { !it.isCompleted && it.listId == list.id }
                                    CustomListRow(
                                        list = list,
                                        count = count,
                                        indented = true,
                                        onClick = { onOpenDestination(SelectedDestination.CustomList(list)) }
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }

        // Microsoft To Do bottom bar: "+ 新建列表" left, Join / QR / Create Group right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.Background)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onCreateList() }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(23.dp))
                Spacer(Modifier.size(14.dp))
                Text("新建列表", color = AppColors.TextSecondary, fontSize = 15.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onJoinSharedList) {
                    Icon(Icons.Outlined.Group, contentDescription = "输入共享码加入", tint = AppColors.TextSecondary, modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = onScanToJoin) {
                    Icon(Icons.Outlined.QrCodeScanner, contentDescription = "扫码加入共享清单", tint = AppColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onCreateGroup) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = "创建组", tint = AppColors.TextSecondary, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun CustomListRow(
    list: ListEntity,
    count: Int,
    indented: Boolean,
    onClick: () -> Unit
) {
    val accent = CloudThemes.byKey(list.themeGradient).primaryColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = if (indented) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indented) {
            Box(
                modifier = Modifier
                    .width(1.5.dp)
                    .height(48.dp)
                    .background(AppColors.Divider)
            )
            Spacer(Modifier.size(16.dp))
        }
        if (list.icon.isBlank() || list.icon == "📋") {
            Icon(
                Icons.AutoMirrored.Outlined.List,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(23.dp)
            )
        } else {
            Text(list.icon, fontSize = 18.sp)
        }
        Spacer(Modifier.size(18.dp))
        Text(
            text = list.name,
            fontSize = 16.sp,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (list.shareEnabled || list.memberCount > 1) {
            Icon(
                Icons.Outlined.Group,
                contentDescription = "共享",
                tint = AppColors.TextMuted,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.size(10.dp))
        }
        if (count > 0) {
            Text(text = "$count", fontSize = 14.sp, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun DarkDirectoryRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    count: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(23.dp))
        Spacer(Modifier.size(18.dp))
        Text(text = title, fontSize = 16.sp, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
        if (count > 0) {
            Text(text = "$count", fontSize = 14.sp, color = AppColors.TextSecondary)
        }
    }
}
