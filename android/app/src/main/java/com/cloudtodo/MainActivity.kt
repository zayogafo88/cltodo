package com.cloudtodo

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.data.TaskEntity
import com.cloudtodo.data.TaskStepDto
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.ui.AppColors
import com.cloudtodo.ui.AuthScreen
import com.cloudtodo.ui.CalendarTimelineScreen
import com.cloudtodo.ui.CloudThemes
import com.cloudtodo.ui.HomeScreen
import com.cloudtodo.ui.ListDetailScreen
import com.cloudtodo.ui.SelectedDestination
import com.cloudtodo.ui.ShareListSheet
import com.cloudtodo.ui.TaskDetailScreen
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

private val LIST_ICONS = listOf("📋", "🏠", "🛒", "💼", "📚", "💪", "✈️", "💡", "🎯", "⚡")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlarmScheduler.ensureChannel(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AppColors.AccentBlue,
                    onPrimary = Color.Black,
                    secondary = AppColors.AccentTeal,
                    background = AppColors.Background,
                    surface = AppColors.Dialog,
                    surfaceVariant = AppColors.SurfaceElevated,
                    onBackground = AppColors.TextPrimary,
                    onSurface = AppColors.TextPrimary,
                    onSurfaceVariant = AppColors.TextSecondary,
                    outline = AppColors.Divider
                )
            ) {
                CloudToDoRoot()
            }
        }
    }
}

private fun localReminderMillis(dueDate: String?, dueTime: String?): Long? {
    if (dueDate.isNullOrBlank() || dueTime.isNullOrBlank()) return null
    return try {
        val d = LocalDate.parse(dueDate)
        val t = LocalTime.parse(dueTime)
        LocalDateTime.of(d, t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (_: Exception) {
        null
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

private fun parseJoinCode(raw: String): String? {
    val trimmed = raw.trim()
    return try {
        val uri = Uri.parse(trimmed)
        val q = uri.getQueryParameter("join")
        if (!q.isNullOrBlank() && q.length == 6) q.uppercase()
        else if (trimmed.length == 6 && trimmed.all { it.isLetterOrDigit() }) trimmed.uppercase()
        else null
    } catch (_: Exception) {
        if (trimmed.length == 6 && trimmed.all { it.isLetterOrDigit() }) trimmed.uppercase() else null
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
    val userId by prefs.userId.collectAsState(initial = "")
    val username by prefs.username.collectAsState(initial = "")
    val lists by db.listDao().observeLists().collectAsState(initial = emptyList())
    val allTasks by db.taskDao().observeAll().collectAsState(initial = emptyList())

    var serverInput by remember(savedServerUrl) { mutableStateOf(savedServerUrl) }
    var destination by remember { mutableStateOf<SelectedDestination?>(null) }
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    var showSettings by remember { mutableStateOf(false) }
    var showNewListDialog by remember { mutableStateOf(false) }
    var editListTarget by remember { mutableStateOf<ListEntity?>(null) }
    var shareListTarget by remember { mutableStateOf<ListEntity?>(null) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var pendingTimedCreate by remember { mutableStateOf<Pair<String, String>?>(null) }
    var qrMode by remember { mutableStateOf("server") } // "server" | "join"

    val listNameById = remember(lists) { lists.associate { it.id to it.name } }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun scheduleLocalAlarm(task: TaskEntity) {
        if (task.isCompleted) {
            AlarmScheduler.cancelReminder(context, task.id)
            return
        }
        val ts = localReminderMillis(task.dueDate, task.dueTime)
        if (ts != null) {
            AlarmScheduler.scheduleTaskReminder(context, task.id, task.title, ts)
        } else {
            AlarmScheduler.cancelReminder(context, task.id)
        }
    }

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
                remoteTasks.forEach { scheduleLocalAlarm(it) }
            } catch (_: Exception) {
                // Keep offline Room cache intact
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
        if (qrMode == "join") {
            val code = parseJoinCode(raw)
            val tk = token
            if (code != null && !tk.isNullOrBlank()) {
                scope.launch {
                    runCatching { CloudToDoApi.joinSharedList(savedServerUrl, tk, code) }
                        .onSuccess { joined ->
                            toast("已加入共享清单「$joined」")
                            syncFromCloud(tk, savedServerUrl)
                        }
                        .onFailure { toast(it.message ?: "共享码无效") }
                }
            } else {
                toast("未识别到有效的 6 位共享邀请码")
            }
        } else {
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
    }

    fun launchServerQr() {
        qrMode = "server"
        qrLauncher.launch(ScanOptions().apply {
            setPrompt("扫描网页端齿轮菜单中的「手机 App 扫码连接」二维码")
            setBeepEnabled(true)
            setOrientationLocked(false)
        })
    }

    fun launchJoinQr() {
        qrMode = "join"
        qrLauncher.launch(ScanOptions().apply {
            setPrompt("扫描好友「共享清单」二维码直接加入")
            setBeepEnabled(true)
            setOrientationLocked(false)
        })
    }

    // System back button handling
    BackHandler(enabled = selectedTaskId != null || destination != null) {
        if (selectedTaskId != null) {
            selectedTaskId = null
        } else {
            destination = null
        }
    }

    if (token.isNullOrBlank()) {
        AuthScreen(
            serverUrl = serverInput,
            onServerUrlChange = { serverInput = it },
            onScanQr = ::launchServerQr,
            onLogin = { user, pwd ->
                scope.launch {
                    authLoading = true
                    authError = null
                    try {
                        val url = serverInput.trim().trimEnd('/').ifBlank { BuildConfig.DEFAULT_SERVER_URL }
                        prefs.saveServerUrl(url)
                        val res = CloudToDoApi.login(url, user, pwd)
                        prefs.saveSession(res.token, res.userId, res.username)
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
                        prefs.saveSession(res.token, res.userId, res.username)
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

    val activeToken = token!!
    val activeTask = selectedTaskId?.let { id -> allTasks.find { it.id == id } }

    fun handleToggleComplete(task: TaskEntity) {
        val next = !task.isCompleted
        val updated = task.copy(isCompleted = next)
        scope.launch {
            db.taskDao().upsert(updated)
            scheduleLocalAlarm(updated)
            runCatching { CloudToDoApi.toggleComplete(savedServerUrl, activeToken, task.id, next) }
                .onSuccess { spawned ->
                    if (spawned) {
                        toast("已完成重复任务，已自动生成下一期")
                        syncFromCloud(activeToken, savedServerUrl)
                    }
                }
                .onFailure { toast(it.message ?: "同步失败，已本地保存") }
        }
    }

    fun handleUpdateTask(updated: TaskEntity) {
        scope.launch {
            db.taskDao().upsert(updated)
            scheduleLocalAlarm(updated)
            runCatching { CloudToDoApi.updateTask(savedServerUrl, activeToken, updated) }
                .onFailure { toast(it.message ?: "保存失败") }
        }
    }

    fun handleDeleteTask(task: TaskEntity) {
        scope.launch {
            db.taskDao().deleteById(task.id)
            AlarmScheduler.cancelReminder(context, task.id)
            if (selectedTaskId == task.id) selectedTaskId = null
            runCatching { CloudToDoApi.deleteTask(savedServerUrl, activeToken, task.id) }
                .onFailure { toast(it.message ?: "删除同步失败") }
        }
    }

    val screenKey = when {
        activeTask != null -> "detail"
        destination == null -> "home"
        destination is SelectedDestination.Timeline -> "timeline"
        else -> "list"
    }

    AnimatedContent(
        targetState = screenKey,
        transitionSpec = {
            if (targetState == "home") {
                (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
            }
        },
        label = "nav"
    ) { key ->
        when (key) {
            "detail" -> {
                val task = activeTask ?: return@AnimatedContent
                val parentTitle = when (val d = destination) {
                    is SelectedDestination.Smart -> d.title
                    is SelectedDestination.CustomList -> d.list.name
                    SelectedDestination.Timeline -> "日历时间轴"
                    null -> "返回"
                }
                TaskDetailScreen(
                    task = task,
                    parentTitle = parentTitle,
                    allLists = lists,
                    onBack = { selectedTaskId = null },
                    onUpdate = ::handleUpdateTask,
                    onToggleComplete = ::handleToggleComplete,
                    onDelete = ::handleDeleteTask,
                    onAddStep = { t, stepTitle ->
                        val tempStep = TaskStepDto("temp-${System.currentTimeMillis()}", stepTitle, false)
                        val optimisticSteps = t.parseSteps() + tempStep
                        scope.launch {
                            db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(optimisticSteps)))
                            runCatching { CloudToDoApi.addStep(savedServerUrl, activeToken, t.id, stepTitle) }
                                .onSuccess { realStep ->
                                    val fixed = optimisticSteps.map { if (it.id == tempStep.id) realStep else it }
                                    db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(fixed)))
                                }
                        }
                    },
                    onToggleStep = { t, step ->
                        val nextDone = !step.isCompleted
                        val nextSteps = t.parseSteps().map { if (it.id == step.id) it.copy(isCompleted = nextDone) else it }
                        scope.launch {
                            db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(nextSteps)))
                            runCatching { CloudToDoApi.toggleStep(savedServerUrl, activeToken, step.id, nextDone) }
                        }
                    },
                    onDeleteStep = { t, step ->
                        val nextSteps = t.parseSteps().filterNot { it.id == step.id }
                        scope.launch {
                            db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(nextSteps)))
                            runCatching { CloudToDoApi.deleteStep(savedServerUrl, activeToken, step.id) }
                        }
                    }
                )
            }

            "timeline" -> {
                CalendarTimelineScreen(
                    tasks = allTasks,
                    listNameById = listNameById,
                    onBack = { destination = null },
                    onOpenTask = { selectedTaskId = it.id },
                    onToggleComplete = ::handleToggleComplete,
                    onAddTimedTask = { date, time -> pendingTimedCreate = date to time }
                )
            }

            "list" -> {
                val dest = destination ?: return@AnimatedContent
                val isCustom = dest is SelectedDestination.CustomList
                val latestList = if (dest is SelectedDestination.CustomList) {
                    lists.find { it.id == dest.list.id } ?: dest.list
                } else null

                val title = when (dest) {
                    is SelectedDestination.Smart -> dest.title
                    is SelectedDestination.CustomList -> latestList!!.name
                    else -> ""
                }
                val themeKey = when (dest) {
                    is SelectedDestination.Smart -> dest.theme
                    is SelectedDestination.CustomList -> latestList!!.themeGradient
                    else -> "theme-aurora"
                }
                val filtered = when (dest) {
                    is SelectedDestination.Smart -> when (dest.key) {
                        "myday" -> allTasks.filter { it.myDayDate == today }
                        "important" -> allTasks.filter { it.isImportant }
                        else -> allTasks.filter { !it.dueDate.isNullOrBlank() || it.recurrenceRule != "none" }
                    }
                    is SelectedDestination.CustomList -> allTasks.filter { it.listId == latestList!!.id }
                    else -> emptyList()
                }

                ListDetailScreen(
                    title = title,
                    subtitle = "$today · ${filtered.count { !it.isCompleted }} 项未完成",
                    themeKey = themeKey,
                    isCustomList = isCustom,
                    isDefaultList = latestList?.isDefault == true,
                    isShared = latestList?.shareEnabled == true || (latestList?.memberCount ?: 1) > 1,
                    tasks = filtered,
                    listNameById = listNameById,
                    showListNameOnCards = !isCustom,
                    onBack = { destination = null },
                    onChangeTheme = { newTheme ->
                        if (latestList != null) {
                            scope.launch {
                                db.listDao().upsert(latestList.copy(themeGradient = newTheme))
                                runCatching { CloudToDoApi.updateList(savedServerUrl, activeToken, latestList.id, theme = newTheme) }
                            }
                        }
                    },
                    onOpenShare = {
                        if (latestList != null) shareListTarget = latestList
                    },
                    onRenameList = {
                        if (latestList != null) editListTarget = latestList
                    },
                    onDeleteList = {
                        if (latestList != null) {
                            scope.launch {
                                db.listDao().deleteById(latestList.id)
                                destination = null
                                runCatching { CloudToDoApi.deleteList(savedServerUrl, activeToken, latestList.id) }
                                    .onSuccess { toast("已删除清单「${latestList.name}」") }
                                    .onFailure { toast(it.message ?: "删除失败") }
                            }
                        }
                    },
                    onAddTask = { newTitle, dueDate, dueTime, recurrence ->
                        scope.launch {
                            val defaultId = lists.find { it.isDefault }?.id ?: lists.firstOrNull()?.id ?: "default"
                            val targetListId = latestList?.id ?: defaultId
                            val item = TaskEntity(
                                id = UUID.randomUUID().toString(),
                                listId = targetListId,
                                title = newTitle,
                                isImportant = dest is SelectedDestination.Smart && dest.key == "important",
                                myDayDate = if (dest is SelectedDestination.Smart && dest.key == "myday") today else null,
                                dueDate = dueDate ?: if (dest is SelectedDestination.Smart && dest.key == "planned") today else null,
                                dueTime = dueTime,
                                recurrenceRule = recurrence,
                                creatorUsername = username,
                                syncStatus = "PENDING_PUSH"
                            )
                            db.taskDao().upsert(item)
                            scheduleLocalAlarm(item)
                            runCatching { CloudToDoApi.createTask(savedServerUrl, activeToken, item) }
                                .onFailure { toast(it.message ?: "已本地保存，稍后重试同步") }
                        }
                    },
                    onToggleComplete = ::handleToggleComplete,
                    onToggleImportant = { task -> handleUpdateTask(task.copy(isImportant = !task.isImportant)) },
                    onOpenTaskDetail = { selectedTaskId = it.id },
                    onDeleteTask = ::handleDeleteTask
                )
            }

            else -> {
                HomeScreen(
                    username = username,
                    serverUrl = savedServerUrl,
                    lists = lists,
                    tasks = allTasks,
                    isSyncing = isSyncing,
                    onRefresh = { syncFromCloud(activeToken, savedServerUrl) },
                    onOpenSettings = {
                        serverInput = savedServerUrl
                        showSettings = true
                    },
                    onOpenDestination = { destination = it },
                    onOpenTask = { selectedTaskId = it.id },
                    onCreateList = { showNewListDialog = true },
                    onJoinSharedList = { showJoinDialog = true },
                    onScanToJoin = ::launchJoinQr
                )
            }
        }
    }

    // Native Share List Sheet (6-digit code + QR + System share + Members + Leave)
    shareListTarget?.let { target ->
        ShareListSheet(
            list = target,
            serverUrl = savedServerUrl,
            token = activeToken,
            currentUserId = userId,
            onDismiss = { shareListTarget = null },
            onUpdated = { syncFromCloud(activeToken, savedServerUrl) },
            onLeftList = { destination = null },
            onToast = ::toast
        )
    }

    // Timeline Quick Create Dialog (with list selector)
    pendingTimedCreate?.let { (date, time) ->
        var title by remember { mutableStateOf("") }
        var pickedListId by remember { mutableStateOf(lists.find { it.isDefault }?.id ?: lists.firstOrNull()?.id ?: "") }
        AlertDialog(
            onDismissRequest = { pendingTimedCreate = null },
            containerColor = AppColors.Dialog,
            title = { Text("新建日程 · $time", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("任务标题", color = AppColors.TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.AccentBlue,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("归属清单", fontSize = 12.sp, color = AppColors.TextSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        lists.forEach { l ->
                            val active = pickedListId == l.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) AppColors.AccentBlue else AppColors.SurfaceElevated,
                                onClick = { pickedListId = l.id }
                            ) {
                                Text(
                                    "${l.icon} ${l.name}",
                                    color = if (active) Color.Black else AppColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isNotEmpty() && pickedListId.isNotBlank()) {
                        val item = TaskEntity(
                            id = UUID.randomUUID().toString(),
                            listId = pickedListId,
                            title = trimmed,
                            dueDate = date,
                            dueTime = time,
                            myDayDate = if (date == today) today else null,
                            creatorUsername = username
                        )
                        scope.launch {
                            db.taskDao().upsert(item)
                            scheduleLocalAlarm(item)
                            runCatching { CloudToDoApi.createTask(savedServerUrl, activeToken, item) }
                        }
                        pendingTimedCreate = null
                    }
                }) { Text("创建", color = AppColors.AccentBlue, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingTimedCreate = null }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = AppColors.Dialog,
            title = { Text("设置", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text("Worker 服务器地址", color = AppColors.TextSecondary) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = ::launchServerQr) {
                                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "扫码", tint = AppColors.AccentBlue)
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.AccentBlue,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { AlarmScheduler.sendTestNotification(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("测试提醒", color = AppColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val ok = CloudToDoApi.health(serverInput)
                                    toast(if (ok) "服务器连接正常" else "无法连接服务器")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("测速", color = AppColors.TextPrimary) }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            prefs.saveSession(null)
                            db.listDao().clearAll()
                            db.taskDao().clearAll()
                            showSettings = false
                            destination = null
                            selectedTaskId = null
                        }
                    }) {
                        Text("退出登录", color = AppColors.Danger)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        prefs.saveServerUrl(serverInput)
                        showSettings = false
                        toast("已保存服务器地址")
                    }
                }) { Text("保存", color = AppColors.AccentBlue, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("关闭", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (showNewListDialog) {
        var name by remember { mutableStateOf("") }
        var icon by remember { mutableStateOf("📋") }
        var selectedTheme by remember { mutableStateOf(CloudThemes.presets.first().key) }
        var showEmojiPicker by remember { mutableStateOf(false) }
        val activeAccent = CloudThemes.byKey(selectedTheme).primaryColor
        AlertDialog(
            onDismissRequest = { showNewListDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("新建列表", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showEmojiPicker = !showEmojiPicker },
                            contentAlignment = Alignment.Center
                        ) {
                            if (showEmojiPicker || icon != "📋") {
                                Text(icon, fontSize = 20.sp)
                            } else {
                                Icon(
                                    Icons.Outlined.SentimentSatisfied,
                                    contentDescription = "选择图标",
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        androidx.compose.foundation.text.BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = AppColors.TextPrimary,
                                fontSize = 16.sp
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(activeAccent),
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                Column {
                                    Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                        if (name.isEmpty()) {
                                            Text("输入列表标题", color = AppColors.TextMuted, fontSize = 16.sp)
                                        }
                                        innerTextField()
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.5.dp)
                                            .background(activeAccent)
                                    )
                                }
                            }
                        )
                    }

                    if (showEmojiPicker) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LIST_ICONS.forEach { ic ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (icon == ic) AppColors.SurfaceElevated else Color.Transparent,
                                    modifier = Modifier.clickable {
                                        icon = ic
                                        showEmojiPicker = false
                                    }
                                ) {
                                    Text(ic, fontSize = 18.sp, modifier = Modifier.padding(6.dp))
                                }
                            }
                        }
                    }

                    // 7 muted circular theme color dots with white center dot on selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CloudThemes.presets.forEach { preset ->
                            val isSelected = selectedTheme == preset.key
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(preset.primaryColor)
                                    .clickable { selectedTheme = preset.key },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                runCatching {
                                    CloudToDoApi.createList(
                                        savedServerUrl,
                                        activeToken,
                                        trimmed,
                                        icon,
                                        selectedTheme
                                    )
                                }
                                syncFromCloud(activeToken, savedServerUrl)
                                showNewListDialog = false
                            }
                        }
                    }
                ) {
                    Text(
                        "创建列表",
                        color = if (name.trim().isNotEmpty()) activeAccent else AppColors.TextMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewListDialog = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    editListTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        var icon by remember(target.id) { mutableStateOf(target.icon) }
        var selectedTheme by remember(target.id) { mutableStateOf(target.themeGradient) }
        val activeAccent = CloudThemes.byKey(selectedTheme).primaryColor
        AlertDialog(
            onDismissRequest = { editListTarget = null },
            containerColor = AppColors.Dialog,
            title = { Text("编辑列表", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LIST_ICONS.forEach { ic ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (icon == ic) AppColors.SurfaceElevated else Color.Transparent,
                                modifier = Modifier.clickable { icon = ic }
                            ) { Text(ic, fontSize = 18.sp, modifier = Modifier.padding(8.dp)) }
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("列表名称", color = AppColors.TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = activeAccent,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CloudThemes.presets.forEach { preset ->
                            val isSelected = selectedTheme == preset.key
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(preset.primaryColor)
                                    .clickable { selectedTheme = preset.key },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        scope.launch {
                            db.listDao().upsert(target.copy(name = trimmed, icon = icon, themeGradient = selectedTheme))
                            runCatching {
                                CloudToDoApi.updateList(
                                    savedServerUrl,
                                    activeToken,
                                    target.id,
                                    name = trimmed,
                                    icon = icon,
                                    theme = selectedTheme
                                )
                            }
                            editListTarget = null
                            toast("已更新清单")
                        }
                    }
                }) { Text("保存", color = activeAccent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { editListTarget = null }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("加入共享列表", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().take(6) },
                        label = { Text("6 位共享邀请码（例如 K7M9P2）", color = AppColors.TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.AccentBlue,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { showJoinDialog = false; launchJoinQr() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = AppColors.AccentBlue)
                        Text("  扫码加入共享清单", color = AppColors.TextPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentBlue, contentColor = Color.Black),
                    shape = RoundedCornerShape(8.dp),
                    onClick = {
                        scope.launch {
                            runCatching { CloudToDoApi.joinSharedList(savedServerUrl, activeToken, code) }
                                .onSuccess { joined ->
                                    toast("已加入「$joined」")
                                    syncFromCloud(activeToken, savedServerUrl)
                                    showJoinDialog = false
                                }
                                .onFailure { toast(it.message ?: "共享码无效") }
                        }
                    }
                ) { Text("加入", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }
}
