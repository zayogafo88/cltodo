package com.cloudtodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.data.TaskEntity
import com.cloudtodo.notification.AlarmScheduler
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlarmScheduler.ensureChannel(this)
        setContent {
            MaterialTheme {
                CloudToDoApp()
            }
        }
    }
}

@Composable
private fun CloudToDoApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ServerPrefs(context) }
    val db = remember { LocalDatabase.get(context) }
    val today = remember { LocalDate.now().toString() }

    val serverUrl by prefs.serverUrl.collectAsState(initial = BuildConfig.DEFAULT_SERVER_URL)
    val myDayTasks by db.taskDao().observeMyDay(today).collectAsState(initial = emptyList())

    var showSettings by remember { mutableStateOf(false) }
    var serverInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var newTaskTitle by remember { mutableStateOf("") }

    val auroraBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF3B5BDB), Color(0xFF5C7CFA), Color(0xFF74C0FC))
    )

    Box(modifier = Modifier.fillMaxSize().background(auroraBrush).padding(16.dp)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "☀️ 我的一天",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "$today · 离线可用 (Room)",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                OutlinedButton(onClick = { showSettings = !showSettings }) {
                    Text(if (showSettings) "返回" else "设置", color = Color.White)
                }
            }

            if (showSettings) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("服务器地址配置", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        OutlinedTextField(
                            value = serverInput,
                            onValueChange = { serverInput = it },
                            label = { Text("Worker URL") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { scope.launch { prefs.saveServerUrl(serverInput) } }) {
                                Text("保存地址")
                            }
                            OutlinedButton(onClick = { AlarmScheduler.sendTestNotification(context) }) {
                                Text("测试提醒")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(myDayTasks, key = { it.id }) { task ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.96f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    task.dueTime?.let {
                                        Text("⏰ $today $it", fontSize = 12.sp, color = Color(0xFF3B5BDB))
                                    }
                                }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        db.taskDao().upsert(task.copy(isCompleted = true, syncStatus = "PENDING_PUSH"))
                                        AlarmScheduler.cancelReminder(context, task.id)
                                    }
                                }) {
                                    Text("完成")
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.96f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newTaskTitle,
                            onValueChange = { newTaskTitle = it },
                            placeholder = { Text("添加任务到我的一天...") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(onClick = {
                            val title = newTaskTitle.trim()
                            if (title.isNotEmpty()) {
                                scope.launch {
                                    db.taskDao().upsert(
                                        TaskEntity(
                                            id = UUID.randomUUID().toString(),
                                            listId = "default",
                                            title = title,
                                            myDayDate = today,
                                            dueDate = today,
                                            syncStatus = "PENDING_PUSH"
                                        )
                                    )
                                    newTaskTitle = ""
                                }
                            }
                        }) {
                            Text("添加")
                        }
                    }
                }
            }
        }
    }
}
