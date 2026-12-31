package com.cloudtodo

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.data.TaskEntity
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.ui.AuthScreen
import com.cloudtodo.ui.HomeScreen
import com.cloudtodo.ui.ListDetailScreen
import com.cloudtodo.ui.SelectedDestination
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlarmScheduler.ensureChannel(this)
        setContent {
            MaterialTheme {
                CloudToDoRoot()
            }
        }
    }
}

private fun parseScannedServerUrl(raw: String): String {
    val trimmed = raw.trim()
    return try {
        val uri = Uri.parse(trimmed)
        if (uri.scheme == "cloudtodo") {
            uri.getQueryParameter("server")?.trim()?.trimEnd('/') ?: trimmed
        } else {
            trimmed.trimEnd('/')
        }
    } catch (_: Exception) {
        trimmed.trimEnd('/')
    }
}

@Composable
private fun CloudToDoRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ServerPrefs(context) }
    val db = remember { LocalDatabase.get(context) }
    val today = remember { LocalDate.now().toString() }

    val savedServerUrl by prefs.serverUrl.collectAsState(initial = BuildConfig.DEFAULT_SERVER_URL)
    val token by prefs.token.collectAsState(initial = null)
    val username by prefs.username.collectAsState(initial = "")
    val lists by db.listDao().observeLists().collectAsState(initial = emptyList())
    val allTasks by db.taskDao().observeAll().collectAsState(initial = emptyList())

    var serverInput by remember(savedServerUrl) { mutableStateOf(savedServerUrl) }
    var destination by remember { mutableStateOf<SelectedDestination?>(null) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    var showSettings by remember { mutableStateOf(false) }
    var showNewListDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun syncFromCloud(activeToken: String, activeUrl: String) {
        scope.launch {
            isSyncing = true
            try {
                val remoteLists = CloudToDoApi.fetchLists(activeUrl, activeToken)
                val remoteTasks = CloudToDoApi.fetchTasks(activeUrl, activeToken, today)
                db.listDao().clearAll()
                db.listDao().upsertAll(remoteLists)
                db.taskDao().clearAll()
                db.taskDao().upsertAll(remoteTasks)
                remoteTasks.filter { !it.isCompleted && it.reminderAt != null }.forEach {
                    AlarmScheduler.scheduleTaskReminder(context, it.id, it.title, it.reminderAt!!)
                }
            } catch (_: Exception) {
                // Keep offline cache available
            } finally {
                isSyncing = false
            }
        }
    }

    LaunchedEffect(token, savedServerUrl) {
        val tk = token
        if (!tk.isNullOrBlank()) syncFromCloud(tk, savedServerUrl)
    }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents ?: return@rememberLauncherForActivityResult
        val parsed = parseScannedServerUrl(raw)
        if (parsed.startsWith("http://") || parsed.startsWith("https://")) {
            serverInput = parsed
            scope.launch {
                prefs.saveServerUrl(parsed)
                toast("已扫码填入地址：$parsed")
            }
        } else {
            toast("未识别到有效的服务器地址")
        }
    }

    fun launchQrScanner() {
        val options = ScanOptions().apply {
            setPrompt("扫描网页端「手机 App 扫码连接」二维码")
            setBeepEnabled(true)
            setOrientationLocked(false)
        }
        qrLauncher.launch(options)
    }

    if (token.isNullOrBlank()) {
        AuthScreen(
            serverUrl = serverInput,
            onServerUrlChange = { serverInput = it },
            onScanQr = ::launchQrScanner,
            onLogin = { user, pwd ->
                scope.launch {
                    authLoading = true
                    authError = null
                    try {
                        val url = serverInput.trim().trimEnd('/').ifBlank { BuildConfig.DEFAULT_SERVER_URL }
                        prefs.saveServerUrl(url)
                        val res = CloudToDoApi.login(url, user, pwd)
                        prefs.saveSession(res.token, res.username)
                        syncFromCloud(res.token, url)
                    } catch (e: Exception) {
                        authError = e.message ?: "登录失败"
                    } finally {
                        authLoading = false
                    }
                }
            },
            onRegister = { user, pwd, invite ->
                scope.launch {
                    authLoading = true
                    authError = null
                    try {
                        val url = serverInput.trim().trimEnd('/').ifBlank { BuildConfig.DEFAULT_SERVER_URL }
                        prefs.saveServerUrl(url)
                        val res = CloudToDoApi.register(url, user, pwd, invite)
                        prefs.saveSession(res.token, res.username)
                        syncFromCloud(res.token, url)
                    } catch (e: Exception) {
                        authError = e.message ?: "注册失败"
                    } finally {
                        authLoading = false
                    }
                }
            },
            isLoading = authLoading,
            errorMessage = authError
        )
        return
    }

    val currentDest = destination
    if (currentDest == null) {
        HomeScreen(
            username = username,
            serverUrl = savedServerUrl,
            lists = lists,
            tasks = allTasks,
            isSyncing = isSyncing,
            onRefresh = { syncFromCloud(token!!, savedServerUrl) },
            onOpenSettings = {
                serverInput = savedServerUrl
                showSettings = true
            },
            onOpenDestination = { destination = it },
            onCreateList = { showNewListDialog = true },
            onJoinSharedList = { showJoinDialog = true }
        )
    } else {
        val (title, icon, themeKey, isCustom) = when (currentDest) {
            is SelectedDestination.Smart -> Quad(currentDest.title, currentDest.icon, currentDest.theme, false)
            is SelectedDestination.CustomList -> {
                val latest = lists.find { it.id == currentDest.list.id } ?: currentDest.list
                Quad(latest.name, latest.icon, latest.themeGradient, true)
            }
        }
        val filteredTasks = when (currentDest) {
            is SelectedDestination.Smart -> when (currentDest.key) {
                "myday" -> allTasks.filter { it.myDayDate == today }
                "important" -> allTasks.filter { it.isImportant }
                else -> allTasks.filter { !it.dueDate.isNullOrBlank() || it.recurrenceRule != "none" }
            }
            is SelectedDestination.CustomList -> allTasks.filter { it.listId == currentDest.list.id }
        }

        ListDetailScreen(
            title = title,
            icon = icon,
            themeKey = themeKey,
            isCustomList = isCustom,
            tasks = filteredTasks,
            allLists = lists,
            onBack = { destination = null },
            onChangeTheme = { newTheme ->
                if (currentDest is SelectedDestination.CustomList) {
                    scope.launch {
                        db.listDao().upsert(currentDest.list.copy(themeGradient = newTheme))
                        runCatching { CloudToDoApi.updateListTheme(savedServerUrl, token!!, currentDest.list.id, newTheme) }
                        syncFromCloud(token!!, savedServerUrl)
                    }
                }
            },
            onAddTask = { newTitle, dueDate, dueTime ->
                scope.launch {
                    val defaultList = lists.find { it.isDefault }?.id ?: lists.firstOrNull()?.id ?: "default"
                    val targetListId = if (currentDest is SelectedDestination.CustomList) currentDest.list.id else defaultList
                    val item = TaskEntity(
                        id = UUID.randomUUID().toString(),
                        listId = targetListId,
                        title = newTitle,
                        isImportant = currentDest is SelectedDestination.Smart && currentDest.key == "important",
                        myDayDate = if (currentDest is SelectedDestination.Smart && currentDest.key == "myday") today else null,
                        dueDate = dueDate ?: if (currentDest is SelectedDestination.Smart && currentDest.key == "planned") today else null,
                        dueTime = dueTime,
                        creatorUsername = username,
                        syncStatus = "PENDING_PUSH"
                    )
                    db.taskDao().upsert(item)
                    runCatching { CloudToDoApi.createTask(savedServerUrl, token!!, item) }
                    syncFromCloud(token!!, savedServerUrl)
                }
            },
            onToggleComplete = { task ->
                scope.launch {
                    val next = !task.isCompleted
                    db.taskDao().upsert(task.copy(isCompleted = next))
                    if (next) AlarmScheduler.cancelReminder(context, task.id)
                    runCatching { CloudToDoApi.toggleComplete(savedServerUrl, token!!, task.id, next) }
                    syncFromCloud(token!!, savedServerUrl)
                }
            },
            onToggleImportant = { task ->
                val updated = task.copy(isImportant = !task.isImportant)
                scope.launch {
                    db.taskDao().upsert(updated)
                    runCatching { CloudToDoApi.updateTask(savedServerUrl, token!!, updated) }
                    syncFromCloud(token!!, savedServerUrl)
                }
            },
            onUpdateTask = { updated ->
                scope.launch {
                    db.taskDao().upsert(updated)
                    runCatching { CloudToDoApi.updateTask(savedServerUrl, token!!, updated) }
                    syncFromCloud(token!!, savedServerUrl)
                    toast("已保存并同步")
                }
            },
            onDeleteTask = { task ->
                scope.launch {
                    db.taskDao().deleteById(task.id)
                    AlarmScheduler.cancelReminder(context, task.id)
                    runCatching { CloudToDoApi.deleteTask(savedServerUrl, token!!, task.id) }
                    syncFromCloud(token!!, savedServerUrl)
                }
            }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text("Worker 服务器地址") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = ::launchQrScanner) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "扫码")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { AlarmScheduler.sendTestNotification(context) }, modifier = Modifier.weight(1f)) {
                            Text("测试提醒")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val ok = CloudToDoApi.health(serverInput)
                                    toast(if (ok) "服务器连接正常" else "无法连接服务器")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("测速")
                        }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            prefs.saveSession(null)
                            db.listDao().clearAll()
                            db.taskDao().clearAll()
                            showSettings = false
                            destination = null
                        }
                    }) {
                        Text("退出登录", color = Color(0xFFDC2626))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        prefs.saveServerUrl(serverInput)
                        showSettings = false
                        toast("已保存服务器地址")
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) { Text("关闭") }
            }
        )
    }

    if (showNewListDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewListDialog = false },
            title = { Text("新建自定义清单") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("清单名称") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        scope.launch {
                            runCatching { CloudToDoApi.createList(savedServerUrl, token!!, trimmed) }
                            syncFromCloud(token!!, savedServerUrl)
                            showNewListDialog = false
                        }
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showNewListDialog = false }) { Text("取消") } }
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("输入 6 位共享邀请码") },
            text = {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(6) }, label = { Text("例如 K7M9P2") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        runCatching { CloudToDoApi.joinSharedList(savedServerUrl, token!!, code) }
                            .onSuccess { joined ->
                                toast("已加入「$joined」")
                                syncFromCloud(token!!, savedServerUrl)
                                showJoinDialog = false
                            }
                            .onFailure { toast(it.message ?: "共享码无效") }
                    }
                }) { Text("加入") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("取消") } }
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
