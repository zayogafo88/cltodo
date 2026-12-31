package com.cloudtodo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.TaskEntity
import java.time.LocalDate

sealed class SelectedDestination {
    data class Smart(val key: String, val title: String, val icon: String, val theme: String) : SelectedDestination()
    data class CustomList(val list: ListEntity) : SelectedDestination()
}

@Composable
fun HomeScreen(
    username: String,
    serverUrl: String,
    lists: List<ListEntity>,
    tasks: List<TaskEntity>,
    isSyncing: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDestination: (SelectedDestination) -> Unit,
    onCreateList: () -> Unit,
    onJoinSharedList: () -> Unit
) {
    val today = LocalDate.now().toString()
    val myDayCount = tasks.count { !it.isCompleted && it.myDayDate == today }
    val importantCount = tasks.count { !it.isCompleted && it.isImportant }
    val plannedCount = tasks.count { !it.isCompleted && (!it.dueDate.isNullOrBlank() || it.recurrenceRule != "none") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        // Clean Top Profile Bar
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF3B5BDB)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = username.take(1).uppercase().ifBlank { "U" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Spacer(Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(username.ifBlank { "CloudToDo" }, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    Text(
                        text = if (isSyncing) "正在同步..." else serverUrl.removePrefix("https://").removePrefix("http://"),
                        fontSize = 12.sp,
                        color = Color(0xFF10B981)
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Sync, contentDescription = "同步", tint = Color(0xFF475569))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "设置", tint = Color(0xFF475569))
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SmartCardRow(
                    title = "我的一天",
                    count = myDayCount,
                    accent = Color(0xFF3B5BDB),
                    icon = { Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color(0xFF3B5BDB)) },
                    onClick = { onOpenDestination(SelectedDestination.Smart("myday", "我的一天", "☀️", "theme-aurora")) }
                )
            }
            item {
                SmartCardRow(
                    title = "重要",
                    count = importantCount,
                    accent = Color(0xFFE64980),
                    icon = { Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFE64980)) },
                    onClick = { onOpenDestination(SelectedDestination.Smart("important", "重要", "⭐", "theme-rose")) }
                )
            }
            item {
                SmartCardRow(
                    title = "计划内",
                    count = plannedCount,
                    accent = Color(0xFF2F9E6F),
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Color(0xFF2F9E6F)) },
                    onClick = { onOpenDestination(SelectedDestination.Smart("planned", "计划内", "📅", "theme-forest")) }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("我的清单", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    TextButton(onClick = onJoinSharedList) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("输入共享码", fontSize = 13.sp)
                    }
                }
            }

            items(lists, key = { it.id }) { list ->
                val count = tasks.count { !it.isCompleted && it.listId == list.id }
                val themeColor = CloudThemes.byKey(list.themeGradient).primaryColor
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDestination(SelectedDestination.CustomList(list)) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(themeColor)
                        )
                        Spacer(Modifier.size(12.dp))
                        Text(list.icon, fontSize = 17.sp)
                        Spacer(Modifier.size(8.dp))
                        Text(list.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E293B), modifier = Modifier.weight(1f))
                        if (list.shareEnabled) {
                            Surface(
                                color = Color(0xFFF3E8FF),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Text("共享", color = Color(0xFF7E22CE), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        if (count > 0) {
                            Text("$count", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        // Bottom Bar
        Surface(color = Color.White, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onCreateList() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF3B5BDB))
                    Spacer(Modifier.size(6.dp))
                    Text("新建清单", color = Color(0xFF3B5BDB), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text("共 ${lists.size} 个清单", color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SmartCardRow(
    title: String,
    count: Int,
    accent: Color,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.size(14.dp))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A), modifier = Modifier.weight(1f))
            if (count > 0) {
                Surface(color = accent.copy(alpha = 0.12f), shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = "$count",
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
