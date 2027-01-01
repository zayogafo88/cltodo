package com.cloudtodo

import android.Manifest
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.GeneralPrefs
import com.cloudtodo.data.ListEntity
import com.cloudtodo.data.ListGroupEntity
import com.cloudtodo.data.ListSortPref
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.data.SyncManager
import com.cloudtodo.data.SyncOutcome
import com.cloudtodo.data.TaskEntity
import com.cloudtodo.data.TaskStepDto
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.notification.ReminderScheduleStatus
import com.cloudtodo.util.RecurrenceHelper
import com.cloudtodo.ui.AppColors
import com.cloudtodo.ui.AuthScreen
import com.cloudtodo.ui.CalendarTimelineScreen
import com.cloudtodo.ui.CloudThemes
import com.cloudtodo.ui.DarkCloudPalette
import com.cloudtodo.ui.HomeScreen
import com.cloudtodo.ui.LightCloudPalette
import com.cloudtodo.ui.ListDetailScreen
import com.cloudtodo.ui.LocalCloudColors
import com.cloudtodo.ui.SelectedDestination
import com.cloudtodo.ui.SettingsScreen
import com.cloudtodo.ui.ShareListSheet
import com.cloudtodo.ui.TaskDetailScreen
import com.cloudtodo.util.DateTextParser
import com.cloudtodo.util.SoundEffects
import com.cloudtodo.widget.MyDayWidget
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

private val LIST_ICONS = listOf("📋", "🏠", "🛒", "💼", "📚", "💪", "✈️", "💡", "🎯", "⚡")
private const val TOKEN_LOADING = "__CLOUDTODO_LOADING__"

class MainActivity : ComponentActivity() {
    private val widgetActionState = mutableStateOf<String?>(null)
    private val widgetScopeExtra = mutableStateOf<String?>(null)
    private val widgetActionNonce = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlarmScheduler.ensureChannel(this)
        SoundEffects.preload(this)
        handleIncomingIntent(intent)

        setContent {
            val prefs = remember { ServerPrefs(this) }
            val themeMode by prefs.themeMode.collectAsState(initial = "system")
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }

            // Keep window background + system bars synchronized to eliminate any light/dark flash
            LaunchedEffect(isDark) {
                window.setBackgroundDrawable(
                    ColorDrawable(if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                )
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val palette = if (isDark) DarkCloudPalette else LightCloudPalette
            val m3Scheme = if (isDark) {
                darkColorScheme(
                    primary = palette.accentBlue,
                    onPrimary = palette.onAccent,
                    secondary = palette.accentTeal,
                    background = palette.background,
                    surface = palette.dialog,
                    surfaceVariant = palette.surfaceElevated,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary,
                    onSurfaceVariant = palette.textSecondary,
                    outline = palette.divider
                )
            } else {
                lightColorScheme(
                    primary = palette.accentBlue,
                    onPrimary = palette.onAccent,
                    secondary = palette.accentTeal,
                    background = palette.background,
                    surface = palette.dialog,
                    surfaceVariant = palette.surfaceElevated,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary,
                    onSurfaceVariant = palette.textSecondary,
                    outline = palette.divider
                )
            }

            CompositionLocalProvider(LocalCloudColors provides palette) {
                MaterialTheme(colorScheme = m3Scheme) {
                    CloudToDoRoot(
                        activity = this,
                        prefs = prefs,
                        themeMode = themeMode,
                        widgetAction = widgetActionState.value,
                        widgetScopeParam = widgetScopeExtra.value,
                        widgetActionNonce = widgetActionNonce.intValue,
                        onConsumeWidgetAction = {
                            widgetActionState.value = null
                            widgetScopeExtra.value = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val action = intent?.getStringExtra("widget_action")
        if (!action.isNullOrBlank()) {
            widgetActionState.value = action
            widgetScopeExtra.value = intent.getStringExtra("widget_scope")
            widgetActionNonce.intValue += 1
            intent.removeExtra("widget_action")
            intent.removeExtra("widget_scope")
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
private fun CloudToDoRoot(
    activity: ComponentActivity,
    prefs: ServerPrefs,
    themeMode: String,
    widgetAction: String?,
    widgetScopeParam: String?,
    widgetActionNonce: Int,
    onConsumeWidgetAction: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val db = remember { LocalDatabase.get(context) }

    // Reactive today date refreshed on resume so midnight rollover never gets stale
    var today by remember { mutableStateOf(LocalDate.now().toString()) }

    val savedServerUrl by prefs.serverUrl.collectAsState(initial = BuildConfig.DEFAULT_SERVER_URL)
    val generalPrefs by prefs.generalPrefs.collectAsState(initial = GeneralPrefs())
    val tokenState by prefs.token.collectAsState(initial = TOKEN_LOADING)
    val guestMode by prefs.guestMode.collectAsState(initial = false)
    val userId by prefs.userId.collectAsState(initial = "")
    val username by prefs.username.collectAsState(initial = "")
    val lists by db.listDao().observeLists().collectAsState(initial = emptyList())
    val groups by db.listGroupDao().observeGroups().collectAsState(initial = emptyList())
    val allTasks by db.taskDao().observeAll().collectAsState(initial = emptyList())

    var showLoginFromGuest by remember { mutableStateOf(false) }

    var serverInput by remember(savedServerUrl) { mutableStateOf(savedServerUrl) }
    var destination by remember { mutableStateOf<SelectedDestination?>(null) }
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var openAddBarOnNextList by remember { mutableStateOf(false) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    val isSyncing by SyncManager.isSyncing.collectAsState()
    val isOnline by SyncManager.isOnline.collectAsState()
    val authExpired by SyncManager.authExpired.collectAsState()
    val lastSyncAtMs by SyncManager.lastSyncAtMs.collectAsState()
    val pendingCount by db.pendingOpDao().observeCount().collectAsState(initial = 0)
    var showReLoginDialog by remember { mutableStateOf(false) }
    var reLoginPassword by remember { mutableStateOf("") }
    var reLoginLoading by remember { mutableStateOf(false) }
    var reLoginError by remember { mutableStateOf<String?>(null) }
    var confirmForceLogoutCount by remember { mutableStateOf(0) }
    var promptedNotifOnce by remember { mutableStateOf(false) }

    var showNewListDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renameGroupTarget by remember { mutableStateOf<ListGroupEntity?>(null) }
    var manageGroupTarget by remember { mutableStateOf<ListGroupEntity?>(null) }
    var manageGroupIsNew by remember { mutableStateOf(false) }
    var ungroupConfirmTarget by remember { mutableStateOf<ListGroupEntity?>(null) }
    var editListTarget by remember { mutableStateOf<ListEntity?>(null) }
    var shareListTarget by remember { mutableStateOf<ListEntity?>(null) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var timelineOriginListId by remember { mutableStateOf<String?>(null) }
    var timelineUndo by remember { mutableStateOf<Triple<TaskEntity, String, String>?>(null) } // task, prevTime, newTime
    var qrMode by remember { mutableStateOf("server") } // "server" | "join"
    var showServerQrDialog by remember { mutableStateOf(false) }

    val listNameById = remember(lists) { lists.associate { it.id to it.name } }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun resolveWidgetDestination(scopeKey: String?): SelectedDestination {
        return when {
            scopeKey == "important" -> SelectedDestination.Smart("important", "重要", "theme-rose")
            scopeKey == "planned" -> SelectedDestination.Smart("planned", "计划内", "theme-teal")
            scopeKey != null && scopeKey.startsWith("list:") -> {
                val id = scopeKey.removePrefix("list:")
                val found = lists.find { it.id == id }
                if (found != null) SelectedDestination.CustomList(found)
                else SelectedDestination.Smart("myday", "我的一天", "theme-aurora")
            }
            else -> SelectedDestination.Smart("myday", "我的一天", "theme-aurora")
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            toast("已开启通知权限，任务将准点提醒")
        } else {
            toast("未允许通知权限，可在设置中手动开启")
        }
    }

    fun requestNotificationPermissionOrOpenSettings() {
        if (AlarmScheduler.hasNotificationPermission(context)) {
            AlarmScheduler.openNotificationSettings(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shouldShow = ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (shouldShow || !promptedNotifOnce) {
                promptedNotifOnce = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                AlarmScheduler.openNotificationSettings(context)
            }
        } else {
            AlarmScheduler.openNotificationSettings(context)
        }
    }

    fun scheduleLocalAlarm(task: TaskEntity, notifyUser: Boolean = false) {
        if (task.isCompleted) {
            AlarmScheduler.cancelReminder(context, task.id)
            return
        }
        val ts = AlarmScheduler.computeLocalTriggerMillis(task.dueDate, task.dueTime)
        if (ts != null) {
            val status = AlarmScheduler.scheduleTaskReminder(context, task.id, task.title, ts)
            if (notifyUser) {
                when (status) {
                    ReminderScheduleStatus.SCHEDULED_EXACT ->
                        toast("已设提醒：${task.dueDate} ${task.dueTime}")
                    ReminderScheduleStatus.SCHEDULED_INEXACT ->
                        toast("已设提醒：${task.dueDate} ${task.dueTime}（建议在设置中开启精确闹钟）")
                    ReminderScheduleStatus.NO_NOTIFICATION_PERMISSION -> {
                        toast("已保存提醒，请先允许通知权限")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !promptedNotifOnce) {
                            promptedNotifOnce = true
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    ReminderScheduleStatus.PAST_TIME ->
                        toast("提醒时间早于当前时间，请选择未来时间")
                }
            }
        } else {
            AlarmScheduler.cancelReminder(context, task.id)
        }
    }

    // Single-request merged sync with optional user-facing toast on manual trigger
    fun syncFromCloud(
        activeToken: String,
        activeUrl: String,
        minIntervalMs: Long = 0L,
        force: Boolean = false,
        notifyResult: Boolean = false
    ) {
        scope.launch {
            val outcome = SyncManager.syncAll(
                context = context,
                serverUrl = activeUrl,
                token = activeToken,
                today = today,
                minIntervalMs = minIntervalMs,
                force = force
            )
            if (notifyResult) {
                when (outcome) {
                    SyncOutcome.SUCCESS -> toast("已同步最新数据")
                    SyncOutcome.OFFLINE -> toast("当前处于离线模式，改动已保存在本地")
                    SyncOutcome.AUTH_EXPIRED -> {
                        reLoginError = null
                        reLoginPassword = ""
                        showReLoginDialog = true
                        toast("登录已过期，请重新登录")
                    }
                    SyncOutcome.ERROR -> toast("同步失败，本地改动已保留")
                    SyncOutcome.SKIPPED -> Unit
                }
            }
        }
    }

    // Handle widget shortcut actions (open list / quick add into widget's current list / pick widget list)
    LaunchedEffect(widgetAction, widgetScopeParam, widgetActionNonce, tokenState, lists) {
        if (tokenState == TOKEN_LOADING || tokenState.isNullOrBlank() || widgetAction == null) return@LaunchedEffect
        when (widgetAction) {
            "open_scope" -> {
                showSettings = false
                selectedTaskId = null
                openAddBarOnNextList = false
                destination = resolveWidgetDestination(widgetScopeParam)
                onConsumeWidgetAction()
            }
            "quick_add_scope", "quick_add_myday" -> {
                showSettings = false
                selectedTaskId = null
                openAddBarOnNextList = true
                destination = resolveWidgetDestination(widgetScopeParam)
                onConsumeWidgetAction()
            }
            "settings" -> {
                showSettings = true
                onConsumeWidgetAction()
            }
        }
    }

    // Auto-dismiss timeline reschedule Undo pill after 5s
    LaunchedEffect(timelineUndo) {
        if (timelineUndo != null) {
            delay(5_000L)
            timelineUndo = null
        }
    }

    // 1) Resume (5min cooldown, or immediately if dirty) + midnight check + ON_STOP dirty flush
    DisposableEffect(lifecycleOwner, tokenState, savedServerUrl) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val latestToday = LocalDate.now().toString()
                    if (latestToday != today) today = latestToday
                    val tk = tokenState
                    if (tk != TOKEN_LOADING && !tk.isNullOrBlank()) {
                        syncFromCloud(tk, savedServerUrl, minIntervalMs = SyncManager.RESUME_COOLDOWN_MS)
                    }
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    SyncManager.flushIfDirty(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 2) Request notification permission once after login on Android 13+
    LaunchedEffect(tokenState) {
        if (tokenState != TOKEN_LOADING && !tokenState.isNullOrBlank()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !AlarmScheduler.hasNotificationPermission(context) && !promptedNotifOnce) {
                promptedNotifOnce = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // 3) One-shot startup sync on login + start ConnectivityManager reconnect monitor (no polling!)
    LaunchedEffect(tokenState, savedServerUrl) {
        val tk = tokenState
        if (tk != TOKEN_LOADING && !tk.isNullOrBlank()) {
            SyncManager.startNetworkMonitor(context)
            syncFromCloud(tk, savedServerUrl, minIntervalMs = 0L)
        }
    }

    val qrLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents ?: return@rememberLauncherForActivityResult
        if (qrMode == "join") {
            val code = parseJoinCode(raw)
            val tk = tokenState
            if (code != null && tk != TOKEN_LOADING && !tk.isNullOrBlank()) {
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
            setCaptureActivity(com.cloudtodo.ui.PortraitCaptureActivity::class.java)
            setPrompt("扫描网页端齿轮菜单中的「手机 App 扫码连接」二维码")
            setBeepEnabled(true)
            setOrientationLocked(true)
        })
    }

    fun launchJoinQr() {
        qrMode = "join"
        qrLauncher.launch(ScanOptions().apply {
            setCaptureActivity(com.cloudtodo.ui.PortraitCaptureActivity::class.java)
            setPrompt("扫描好友「共享清单」二维码直接加入")
            setBeepEnabled(true)
            setOrientationLocked(true)
        })
    }

    // Prevent flash while DataStore loads saved session (~15ms)
    if (tokenState == TOKEN_LOADING) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.Background))
        return
    }

    // System back button handling
    BackHandler(enabled = showSettings || selectedTaskId != null || destination != null) {
        when {
            showSettings -> showSettings = false
            selectedTaskId != null -> selectedTaskId = null
            else -> {
                openAddBarOnNextList = false
                destination = null
            }
        }
    }

    // Ensure a local default list exists when operating in unauthenticated local-only mode
    LaunchedEffect(guestMode, tokenState) {
        if (guestMode && tokenState.isNullOrBlank()) {
            val currentLists = db.listDao().getAllSnapshot()
            if (currentLists.none { it.isDefault }) {
                db.listDao().upsert(
                    ListEntity(
                        id = "local-default",
                        name = "任务",
                        icon = "📥",
                        themeGradient = "theme-graphite",
                        isDefault = true
                    )
                )
                MyDayWidget.refreshAll(context)
            }
        }
    }

    if ((tokenState.isNullOrBlank() && !guestMode) || showLoginFromGuest) {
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
                        prefs.setGuestMode(false)
                        showLoginFromGuest = false
                        SyncManager.clearAuthExpired()
                        syncFromCloud(res.token, url, force = true, notifyResult = true)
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
                        prefs.setGuestMode(false)
                        showLoginFromGuest = false
                        SyncManager.clearAuthExpired()
                        syncFromCloud(res.token, url, force = true, notifyResult = true)
                    } catch (e: Exception) {
                        authError = e.message ?: "注册失败"
                    } finally {
                        authLoading = false
                    }
                }
            },
            onUseOffline = if (!showLoginFromGuest) {
                {
                    scope.launch {
                        prefs.setGuestMode(true)
                        if (db.listDao().getAllSnapshot().none { it.isDefault }) {
                            db.listDao().upsert(
                                ListEntity(
                                    id = "local-default",
                                    name = "任务",
                                    icon = "📥",
                                    themeGradient = "theme-graphite",
                                    isDefault = true
                                )
                            )
                            MyDayWidget.refreshAll(context)
                        }
                    }
                }
            } else null,
            onCancel = if (showLoginFromGuest) {
                { showLoginFromGuest = false }
            } else null,
            isLoading = authLoading,
            errorMessage = authError
        )
        return
    }

    val isGuest = tokenState.isNullOrBlank() && guestMode
    val activeToken = tokenState.orEmpty()
    val activeTask = selectedTaskId?.let { id -> allTasks.find { it.id == id } }

    fun handleToggleComplete(task: TaskEntity) {
        val next = !task.isCompleted
        if (next && generalPrefs.playSoundOnComplete) SoundEffects.playComplete(context)
        val ts = maxOf(SyncManager.nowServerMs(), task.updatedAt + 1L)
        val updated = task.copy(isCompleted = next, updatedAt = ts, syncStatus = "PENDING_PUSH")
        scope.launch {
            db.taskDao().upsert(updated)
            scheduleLocalAlarm(updated, notifyUser = false)
            SyncManager.enqueueOp(
                db,
                "UPSERT_TASK",
                task.id,
                JSONObject().put("base_updated_at", task.updatedAt)
            )
            // Local recurrence spawn: only the latest date occurrence may spawn the next task
            if (next && !task.isCompleted && task.recurrenceRule != "none") {
                val nextDueDate = RecurrenceHelper.computeNextDueDate(task.dueDate, task.recurrenceRule)
                val currentTasks = db.taskDao().getAllSnapshot()
                if (RecurrenceHelper.shouldSpawnNextRecurrence(task, currentTasks, nextDueDate)) {
                    val nextId = UUID.randomUUID().toString()
                    val copiedSteps = task.parseSteps().map {
                        TaskStepDto(id = UUID.randomUUID().toString(), title = it.title, isCompleted = false)
                    }
                    val spawned = task.copy(
                        id = nextId,
                        isCompleted = false,
                        myDayDate = if (nextDueDate == today) today else null,
                        dueDate = nextDueDate,
                        stepsJson = TaskEntity.encodeSteps(copiedSteps),
                        updatedAt = ts,
                        syncStatus = "PENDING_PUSH"
                    )
                    db.taskDao().upsert(spawned)
                    scheduleLocalAlarm(spawned, notifyUser = false)
                    SyncManager.enqueueOp(db, "UPSERT_TASK", nextId)
                    copiedSteps.forEachIndexed { idx, st ->
                        SyncManager.enqueueOp(
                            db,
                            "UPSERT_STEP",
                            st.id,
                            JSONObject()
                                .put("task_id", nextId)
                                .put("title", st.title)
                                .put("is_completed", 0)
                                .put("sort_order", idx.toLong())
                                .put("updated_at", ts)
                        )
                    }
                    toast("已完成重复任务，已自动生成下一期")
                }
            }
            MyDayWidget.refreshAll(context)
            SyncManager.scheduleDebouncedSync(context)
        }
    }

    fun handleUpdateTask(updated: TaskEntity, notifyReminder: Boolean? = null) {
        val prev = allTasks.find { it.id == updated.id }
        val shouldNotify = notifyReminder ?: ((prev?.dueDate != updated.dueDate || prev?.dueTime != updated.dueTime) && !updated.dueTime.isNullOrBlank())
        val ts = maxOf(SyncManager.nowServerMs(), (prev?.updatedAt ?: updated.updatedAt) + 1L)
        val pendingTask = updated.copy(updatedAt = ts, syncStatus = "PENDING_PUSH")
        scope.launch {
            db.taskDao().upsert(pendingTask)
            scheduleLocalAlarm(pendingTask, notifyUser = shouldNotify)
            MyDayWidget.refreshAll(context)
            val payload = JSONObject()
            if (prev != null) payload.put("base_updated_at", prev.updatedAt)
            SyncManager.enqueueOp(db, "UPSERT_TASK", pendingTask.id, payload)
            SyncManager.scheduleDebouncedSync(context)
        }
    }

    fun handleDeleteTask(task: TaskEntity) {
        scope.launch {
            val ts = maxOf(SyncManager.nowServerMs(), task.updatedAt + 1L)
            db.taskDao().deleteById(task.id)
            AlarmScheduler.cancelReminder(context, task.id)
            if (selectedTaskId == task.id) selectedTaskId = null
            MyDayWidget.refreshAll(context)
            SyncManager.enqueueOp(
                db,
                "DELETE_TASK",
                task.id,
                JSONObject()
                    .put("updated_at", ts)
                    .put("deleted_at", ts)
                    .put("base_updated_at", task.updatedAt)
            )
            SyncManager.scheduleDebouncedSync(context)
        }
    }

    val screenKey = when {
        showSettings -> "settings"
        activeTask != null -> "detail"
        destination == null -> "home"
        destination is SelectedDestination.Timeline -> "timeline"
        else -> "list"
    }

    // Solid themed root container prevents raw window flash during navigation transitions
    Box(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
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
                "settings" -> {
                    SettingsScreen(
                        username = username,
                        serverUrl = savedServerUrl,
                        themeMode = themeMode,
                        generalPrefs = generalPrefs,
                        isSyncing = isSyncing,
                        pendingCount = pendingCount,
                        isGuest = isGuest,
                        onLoginClick = {
                            showSettings = false
                            showLoginFromGuest = true
                        },
                        onBack = { showSettings = false },
                        onSelectThemeMode = { mode ->
                            scope.launch { prefs.saveThemeMode(mode) }
                        },
                        onToggleGeneralFlag = { flagKey, value ->
                            scope.launch { prefs.saveGeneralFlag(flagKey, value) }
                        },
                        onSelectStartOfWeek = { weekMode ->
                            scope.launch { prefs.saveStartOfWeek(weekMode) }
                        },
                        onSaveServerUrl = { newUrl ->
                            scope.launch {
                                val normalized = newUrl.trim().trimEnd('/').ifBlank { BuildConfig.DEFAULT_SERVER_URL }
                                serverInput = normalized
                                prefs.saveServerUrl(normalized)
                                toast("已保存服务器地址")
                                syncFromCloud(activeToken, normalized)
                            }
                        },
                        onScanServerQr = { showServerQrDialog = true },
                        onSyncNow = {
                            syncFromCloud(activeToken, savedServerUrl, minIntervalMs = 0L, force = true, notifyResult = true)
                        },
                        onRequestNotificationPermission = ::requestNotificationPermissionOrOpenSettings,
                        onLogout = {
                            scope.launch {
                                val hasPendingBefore = db.pendingOpDao().getAll().isNotEmpty()
                                if (hasPendingBefore && activeToken.isNotBlank()) {
                                    toast("退出前正在同步本地修改...")
                                    SyncManager.syncAll(
                                        context = context,
                                        serverUrl = savedServerUrl,
                                        token = activeToken,
                                        today = today,
                                        force = true
                                    )
                                }
                                val remaining = db.pendingOpDao().getAll().size
                                if (remaining > 0) {
                                    confirmForceLogoutCount = remaining
                                    return@launch
                                }
                                SyncManager.clearAuthExpired()
                                prefs.saveSyncCursor(0L)
                                prefs.saveSession(null)
                                db.pendingOpDao().clearAll()
                                db.listDao().clearAll()
                                db.listGroupDao().clearAll()
                                db.taskDao().clearAll()
                                MyDayWidget.refreshAll(context)
                                showSettings = false
                                destination = null
                                selectedTaskId = null
                            }
                        },
                        onToast = ::toast
                    )
                }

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
                        confirmBeforeDelete = generalPrefs.confirmBeforeDelete,
                        startOfWeek = generalPrefs.startOfWeek,
                        onBack = { selectedTaskId = null },
                        onUpdate = { updated -> handleUpdateTask(updated) },
                        onToggleComplete = ::handleToggleComplete,
                        onDelete = ::handleDeleteTask,
                        onAddStep = { t, stepTitle ->
                            val ts = SyncManager.nowServerMs()
                            val currentSteps = t.parseSteps()
                            val newStep = TaskStepDto(UUID.randomUUID().toString(), stepTitle.trim(), false)
                            val nextSteps = currentSteps + newStep
                            scope.launch {
                                db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(nextSteps)))
                                MyDayWidget.refreshAll(context)
                                SyncManager.enqueueOp(
                                    db,
                                    "UPSERT_STEP",
                                    newStep.id,
                                    JSONObject()
                                        .put("task_id", t.id)
                                        .put("title", newStep.title)
                                        .put("is_completed", 0)
                                        .put("sort_order", currentSteps.size.toLong())
                                        .put("updated_at", ts)
                                )
                                SyncManager.scheduleDebouncedSync(context)
                            }
                        },
                        onToggleStep = { t, step ->
                            val nextDone = !step.isCompleted
                            if (nextDone && generalPrefs.playSoundOnComplete) SoundEffects.playComplete(context)
                            val ts = SyncManager.nowServerMs()
                            val currentSteps = t.parseSteps()
                            val sortOrder = currentSteps.indexOfFirst { it.id == step.id }.coerceAtLeast(0).toLong()
                            val nextSteps = currentSteps.map { if (it.id == step.id) it.copy(isCompleted = nextDone) else it }
                            scope.launch {
                                db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(nextSteps)))
                                MyDayWidget.refreshAll(context)
                                SyncManager.enqueueOp(
                                    db,
                                    "UPSERT_STEP",
                                    step.id,
                                    JSONObject()
                                        .put("task_id", t.id)
                                        .put("title", step.title)
                                        .put("is_completed", if (nextDone) 1 else 0)
                                        .put("sort_order", sortOrder)
                                        .put("updated_at", ts)
                                )
                                SyncManager.scheduleDebouncedSync(context)
                            }
                        },
                        onDeleteStep = { t, step ->
                            val ts = SyncManager.nowServerMs()
                            val nextSteps = t.parseSteps().filterNot { it.id == step.id }
                            scope.launch {
                                db.taskDao().upsert(t.copy(stepsJson = TaskEntity.encodeSteps(nextSteps)))
                                MyDayWidget.refreshAll(context)
                                SyncManager.enqueueOp(
                                    db,
                                    "DELETE_STEP",
                                    step.id,
                                    JSONObject()
                                        .put("task_id", t.id)
                                        .put("updated_at", ts)
                                        .put("deleted_at", ts)
                                )
                                SyncManager.scheduleDebouncedSync(context)
                            }
                        }
                    )
                }

                "timeline" -> {
                    CalendarTimelineScreen(
                        tasks = allTasks,
                        lists = lists,
                        defaultListId = timelineOriginListId,
                        listNameById = listNameById,
                        startOfWeek = generalPrefs.startOfWeek,
                        undoLabel = timelineUndo?.let { "已调整至 ${it.third}" },
                        onUndoReschedule = {
                            timelineUndo?.let { (task, prevTime, _) ->
                                timelineUndo = null
                                handleUpdateTask(task.copy(dueTime = prevTime), notifyReminder = false)
                                toast("已撤回至 $prevTime")
                            }
                        },
                        onBack = { destination = null },
                        onOpenTask = { selectedTaskId = it.id },
                        onToggleComplete = ::handleToggleComplete,
                        onCreateTimedTask = { newTitle, pickedListId, date, time, recurrence ->
                            val parsed = if (generalPrefs.detectDateInTitle) {
                                DateTextParser.parse(newTitle, LocalDate.parse(today))
                            } else null
                            val finalTitle = if (parsed != null && generalPrefs.removeDateFromTitle && (parsed.date != null || parsed.time != null)) {
                                parsed.cleanedTitle
                            } else newTitle
                            val finalTime = time ?: parsed?.time
                            val item = TaskEntity(
                                id = UUID.randomUUID().toString(),
                                listId = pickedListId,
                                title = finalTitle,
                                dueDate = date,
                                dueTime = finalTime,
                                recurrenceRule = recurrence,
                                myDayDate = if (date == today) today else null,
                                creatorUsername = username,
                                updatedAt = SyncManager.nowServerMs(),
                                syncStatus = "PENDING_PUSH"
                            )
                            scope.launch {
                                db.taskDao().upsert(item)
                                scheduleLocalAlarm(item, notifyUser = !finalTime.isNullOrBlank())
                                MyDayWidget.refreshAll(context)
                                SyncManager.enqueueOp(db, "UPSERT_TASK", item.id)
                                SyncManager.scheduleDebouncedSync(context)
                            }
                        },
                        onRescheduleTask = { task, newTime ->
                            val prevTime = task.dueTime ?: "09:00"
                            timelineUndo = Triple(task, prevTime, newTime)
                            handleUpdateTask(task.copy(dueTime = newTime), notifyReminder = false)
                        }
                    )
                }

                "list" -> {
                    val dest = destination ?: return@AnimatedContent
                    val isCustom = dest is SelectedDestination.CustomList
                    val latestList = if (dest is SelectedDestination.CustomList) {
                        lists.find { it.id == dest.list.id } ?: dest.list
                    } else null
                    val listSortKey = when (dest) {
                        is SelectedDestination.Smart -> "smart_${dest.key}"
                        is SelectedDestination.CustomList -> "list_${latestList!!.id}"
                        else -> "default"
                    }
                    val listScopeKey = when (dest) {
                        is SelectedDestination.Smart -> dest.key
                        is SelectedDestination.CustomList -> "list:${latestList!!.id}"
                        else -> "myday"
                    }
                    val listSort by remember(listSortKey) { prefs.observeListSort(listSortKey) }.collectAsState(initial = ListSortPref())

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
                            "myday" -> allTasks.filter {
                                it.myDayDate == today || (generalPrefs.showDueTodayInMyDay && it.dueDate == today)
                            }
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
                        isSyncing = isSyncing,
                        initialAddBarOpen = openAddBarOnNextList,
                        tasks = filtered,
                        listNameById = listNameById,
                        showListNameOnCards = !isCustom,
                        sortBy = listSort.sortBy,
                        sortAsc = listSort.ascending,
                        addTaskAtTop = generalPrefs.addTaskAtTop,
                        moveStarredToTop = generalPrefs.moveStarredToTop,
                        confirmBeforeDelete = generalPrefs.confirmBeforeDelete,
                        startOfWeek = generalPrefs.startOfWeek,
                        onChangeSort = { by, asc ->
                            scope.launch { prefs.saveListSort(listSortKey, by, asc) }
                        },
                        onPinShortcut = {
                            val shortcutManager = context.getSystemService(ShortcutManager::class.java)
                            if (shortcutManager != null && shortcutManager.isRequestPinShortcutSupported) {
                                val launchIntent = Intent(context, MainActivity::class.java).apply {
                                    action = Intent.ACTION_VIEW
                                    data = Uri.parse("cloudtodo://shortcut/$listScopeKey")
                                    putExtra("widget_action", "open_scope")
                                    putExtra("widget_scope", listScopeKey)
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                                val shortcut = ShortcutInfo.Builder(context, "list_$listScopeKey")
                                    .setShortLabel(title.take(12).ifBlank { "清单" })
                                    .setLongLabel(title.ifBlank { "CloudToDo 清单" })
                                    .setIcon(AndroidIcon.createWithResource(context, R.drawable.ic_widget_brand))
                                    .setIntent(launchIntent)
                                    .build()
                                val requested = shortcutManager.requestPinShortcut(shortcut, null)
                                toast(if (requested) "请在系统弹窗确认添加「$title」快捷方式" else "无法添加快捷方式，请检查桌面权限")
                            } else {
                                toast("当前桌面不支持固定快捷方式")
                            }
                        },
                        onSendCopy = {
                            val pendingItems = filtered.filter { !it.isCompleted }
                            val doneItems = filtered.filter { it.isCompleted }
                            val text = buildString {
                                appendLine(title)
                                appendLine("────────")
                                pendingItems.forEach { t ->
                                    val duePart = listOfNotNull(t.dueDate, t.dueTime).joinToString(" ").trim()
                                    val suffix = if (duePart.isNotBlank()) " ($duePart)" else ""
                                    appendLine("☐ ${t.title}$suffix")
                                }
                                if (doneItems.isNotEmpty()) {
                                    appendLine()
                                    appendLine("已完成 (${doneItems.size})")
                                    doneItems.forEach { t -> appendLine("☑ ${t.title}") }
                                }
                            }.trim()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "发送「$title」副本"))
                        },
                        onDuplicateList = {
                            val src = latestList ?: return@ListDetailScreen
                            val srcTasks = allTasks.filter { !it.isCompleted && it.listId == src.id }
                            scope.launch {
                                val ts = SyncManager.nowServerMs()
                                val created = ListEntity(
                                    id = UUID.randomUUID().toString(),
                                    name = "${src.name} 副本",
                                    icon = src.icon,
                                    themeGradient = src.themeGradient,
                                    isDefault = false,
                                    updatedAt = ts
                                )
                                db.listDao().upsert(created)
                                SyncManager.enqueueOp(db, "UPSERT_LIST", created.id)
                                srcTasks.forEach { t ->
                                    val dupTaskId = UUID.randomUUID().toString()
                                    val copiedSteps = t.parseSteps().map {
                                        TaskStepDto(id = UUID.randomUUID().toString(), title = it.title, isCompleted = false)
                                    }
                                    val dupTask = t.copy(
                                        id = dupTaskId,
                                        listId = created.id,
                                        isCompleted = false,
                                        stepsJson = TaskEntity.encodeSteps(copiedSteps),
                                        updatedAt = ts,
                                        syncStatus = "PENDING_PUSH"
                                    )
                                    db.taskDao().upsert(dupTask)
                                    SyncManager.enqueueOp(db, "UPSERT_TASK", dupTaskId)
                                    copiedSteps.forEachIndexed { idx, st ->
                                        SyncManager.enqueueOp(
                                            db,
                                            "UPSERT_STEP",
                                            st.id,
                                            JSONObject()
                                                .put("task_id", dupTaskId)
                                                .put("title", st.title)
                                                .put("is_completed", 0)
                                                .put("sort_order", idx.toLong())
                                                .put("updated_at", ts)
                                        )
                                    }
                                }
                                MyDayWidget.refreshAll(context)
                                SyncManager.scheduleDebouncedSync(context)
                                toast("已复制生成「${created.name}」")
                                destination = SelectedDestination.CustomList(created)
                            }
                        },
                        onBack = {
                            openAddBarOnNextList = false
                            destination = null
                        },
                        onRefresh = { syncFromCloud(activeToken, savedServerUrl, minIntervalMs = 0L, force = true, notifyResult = true) },
                        onOpenCalendar = {
                            timelineOriginListId = latestList?.id
                            openAddBarOnNextList = false
                            destination = SelectedDestination.Timeline
                        },
                        onClearCompleted = { completedList ->
                            scope.launch {
                                val ts = SyncManager.nowServerMs()
                                completedList.forEach { task ->
                                    db.taskDao().deleteById(task.id)
                                    AlarmScheduler.cancelReminder(context, task.id)
                                    if (selectedTaskId == task.id) selectedTaskId = null
                                    SyncManager.enqueueOp(
                                        db,
                                        "DELETE_TASK",
                                        task.id,
                                        JSONObject()
                                            .put("updated_at", ts)
                                            .put("deleted_at", ts)
                                            .put("base_updated_at", task.updatedAt)
                                    )
                                }
                                MyDayWidget.refreshAll(context)
                                SyncManager.scheduleDebouncedSync(context)
                                toast("已清空 ${completedList.size} 条已完成任务")
                            }
                        },
                        onChangeTheme = { newTheme ->
                            if (latestList != null) {
                                scope.launch {
                                    val ts = maxOf(SyncManager.nowServerMs(), latestList.updatedAt + 1L)
                                    db.listDao().upsert(latestList.copy(themeGradient = newTheme, updatedAt = ts))
                                    MyDayWidget.refreshAll(context)
                                    SyncManager.enqueueOp(
                                        db,
                                        "UPSERT_LIST",
                                        latestList.id,
                                        JSONObject().put("base_updated_at", latestList.updatedAt)
                                    )
                                    SyncManager.scheduleDebouncedSync(context)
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
                                    val ts = maxOf(SyncManager.nowServerMs(), latestList.updatedAt + 1L)
                                    allTasks.filter { it.listId == latestList.id }.forEach { t ->
                                        AlarmScheduler.cancelReminder(context, t.id)
                                    }
                                    db.taskDao().deleteByListId(latestList.id)
                                    db.listDao().deleteById(latestList.id)
                                    MyDayWidget.refreshAll(context)
                                    destination = null
                                    SyncManager.enqueueOp(
                                        db,
                                        "DELETE_LIST",
                                        latestList.id,
                                        JSONObject()
                                            .put("updated_at", ts)
                                            .put("deleted_at", ts)
                                            .put("base_updated_at", latestList.updatedAt)
                                    )
                                    SyncManager.scheduleDebouncedSync(context)
                                    toast("已删除清单「${latestList.name}」")
                                }
                            }
                        },
                        onAddTask = { newTitle, dueDate, dueTime, recurrence ->
                            openAddBarOnNextList = false
                            val parsed = if (generalPrefs.detectDateInTitle) {
                                DateTextParser.parse(newTitle, LocalDate.parse(today))
                            } else null
                            val finalTitle = if (parsed != null && generalPrefs.removeDateFromTitle && (parsed.date != null || parsed.time != null)) {
                                parsed.cleanedTitle
                            } else newTitle
                            val finalDueDate = dueDate ?: parsed?.date ?: if (dest is SelectedDestination.Smart && dest.key == "planned") today else null
                            val finalDueTime = dueTime ?: parsed?.time
                            scope.launch {
                                val defaultId = lists.find { it.isDefault }?.id ?: lists.firstOrNull()?.id ?: "default"
                                val targetListId = latestList?.id ?: defaultId
                                val item = TaskEntity(
                                    id = UUID.randomUUID().toString(),
                                    listId = targetListId,
                                    title = finalTitle,
                                    isImportant = dest is SelectedDestination.Smart && dest.key == "important",
                                    myDayDate = if (dest is SelectedDestination.Smart && dest.key == "myday") today else null,
                                    dueDate = finalDueDate,
                                    dueTime = finalDueTime,
                                    recurrenceRule = recurrence,
                                    creatorUsername = username,
                                    updatedAt = SyncManager.nowServerMs(),
                                    syncStatus = "PENDING_PUSH"
                                )
                                db.taskDao().upsert(item)
                                scheduleLocalAlarm(item, notifyUser = !finalDueTime.isNullOrBlank())
                                MyDayWidget.refreshAll(context)
                                SyncManager.enqueueOp(db, "UPSERT_TASK", item.id)
                                SyncManager.scheduleDebouncedSync(context)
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
                        today = today,
                        username = username,
                        serverUrl = savedServerUrl,
                        lists = lists,
                        groups = groups,
                        tasks = allTasks,
                        showDueTodayInMyDay = generalPrefs.showDueTodayInMyDay,
                        isSyncing = isSyncing,
                        isOnline = isOnline,
                        pendingCount = pendingCount,
                        authExpired = authExpired,
                        isGuest = isGuest,
                        lastSyncAtMs = lastSyncAtMs,
                        onReLoginClick = {
                            if (isGuest) {
                                showLoginFromGuest = true
                            } else {
                                reLoginError = null
                                reLoginPassword = ""
                                showReLoginDialog = true
                            }
                        },
                        onRefresh = {
                            if (isGuest) showLoginFromGuest = true
                            else syncFromCloud(activeToken, savedServerUrl, minIntervalMs = 0L, force = true, notifyResult = true)
                        },
                        onOpenSettings = {
                            serverInput = savedServerUrl
                            showSettings = true
                        },
                        onOpenDestination = { next ->
                            openAddBarOnNextList = false
                            if (next is SelectedDestination.Timeline) timelineOriginListId = null
                            destination = next
                        },
                        onOpenTask = { selectedTaskId = it.id },
                        onToggleComplete = ::handleToggleComplete,
                        onToggleImportant = { task -> handleUpdateTask(task.copy(isImportant = !task.isImportant)) },
                        onCreateList = { showNewListDialog = true },
                        onCreateGroup = { showCreateGroupDialog = true },
                        onToggleGroupCollapse = { g ->
                            val next = !g.isCollapsed
                            scope.launch {
                                val ts = maxOf(SyncManager.nowServerMs(), g.updatedAt + 1L)
                                db.listGroupDao().upsert(g.copy(isCollapsed = next, updatedAt = ts))
                                SyncManager.enqueueOp(
                                    db,
                                    "UPSERT_GROUP",
                                    g.id,
                                    JSONObject().put("base_updated_at", g.updatedAt)
                                )
                                SyncManager.scheduleDebouncedSync(context)
                            }
                        },
                        onManageGroupLists = { g ->
                            manageGroupIsNew = false
                            manageGroupTarget = g
                        },
                        onRenameGroup = { g -> renameGroupTarget = g },
                        onUngroupAndDelete = { g -> ungroupConfirmTarget = g },
                        onJoinSharedList = { showJoinDialog = true },
                        onScanToJoin = { showServerQrDialog = true }
                    )
                }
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
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                            cursorBrush = SolidColor(activeAccent),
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
                                    color = if (icon == ic) AppColors.ListCanvas else Color.Transparent,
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
                                val created = ListEntity(
                                    id = UUID.randomUUID().toString(),
                                    name = trimmed,
                                    icon = icon,
                                    themeGradient = selectedTheme,
                                    isDefault = false,
                                    updatedAt = SyncManager.nowServerMs()
                                )
                                db.listDao().upsert(created)
                                MyDayWidget.refreshAll(context)
                                SyncManager.enqueueOp(db, "UPSERT_LIST", created.id)
                                SyncManager.scheduleDebouncedSync(context)
                                showNewListDialog = false
                                toast("已创建列表「$trimmed」")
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
                                color = if (icon == ic) AppColors.ListCanvas else Color.Transparent,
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
                            val ts = maxOf(SyncManager.nowServerMs(), target.updatedAt + 1L)
                            db.listDao().upsert(target.copy(name = trimmed, icon = icon, themeGradient = selectedTheme, updatedAt = ts))
                            MyDayWidget.refreshAll(context)
                            SyncManager.enqueueOp(
                                db,
                                "UPSERT_LIST",
                                target.id,
                                JSONObject().put("base_updated_at", target.updatedAt)
                            )
                            SyncManager.scheduleDebouncedSync(context)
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
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentBlue, contentColor = AppColors.OnAccent),
                    shape = RoundedCornerShape(8.dp),
                    onClick = {
                        scope.launch {
                            runCatching { CloudToDoApi.joinSharedList(savedServerUrl, activeToken, code) }
                                .onSuccess { joined ->
                                    toast("已加入「$joined」")
                                    syncFromCloud(activeToken, savedServerUrl, force = true)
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

    if (showServerQrDialog) {
        com.cloudtodo.ui.ServerQrDialog(
            serverUrl = savedServerUrl,
            onDismiss = { showServerQrDialog = false },
            onScanJoinQr = ::launchJoinQr,
            onScanServerQr = ::launchServerQr,
            onToast = ::toast
        )
    }

    // Create Group Dialog (matching Screenshot 2: "创建组" + "对此组命名" underline input)
    if (showCreateGroupDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("创建组", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                    cursorBrush = SolidColor(AppColors.AccentBlue),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Column {
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                if (name.isEmpty()) Text("对此组命名", color = AppColors.TextMuted, fontSize = 16.sp)
                                inner()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(AppColors.AccentBlue)
                            )
                        }
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            showCreateGroupDialog = false
                            scope.launch {
                                val ts = SyncManager.nowServerMs()
                                val created = ListGroupEntity(
                                    id = UUID.randomUUID().toString(),
                                    name = trimmed,
                                    isCollapsed = false,
                                    sortOrder = ts,
                                    updatedAt = ts
                                )
                                db.listGroupDao().upsert(created)
                                SyncManager.enqueueOp(db, "UPSERT_GROUP", created.id)
                                SyncManager.scheduleDebouncedSync(context)
                                manageGroupIsNew = true
                                manageGroupTarget = created
                            }
                        }
                    }
                ) {
                    Text(
                        "创建组",
                        color = if (name.trim().isNotEmpty()) AppColors.AccentBlue else AppColors.TextMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    // Rename Group Dialog
    renameGroupTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameGroupTarget = null },
            containerColor = AppColors.Dialog,
            title = { Text("重命名组", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                    cursorBrush = SolidColor(AppColors.AccentBlue),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Column {
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                if (name.isEmpty()) Text("对此组命名", color = AppColors.TextMuted, fontSize = 16.sp)
                                inner()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(AppColors.AccentBlue)
                            )
                        }
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            renameGroupTarget = null
                            scope.launch {
                                val ts = maxOf(SyncManager.nowServerMs(), target.updatedAt + 1L)
                                db.listGroupDao().upsert(target.copy(name = trimmed, updatedAt = ts))
                                SyncManager.enqueueOp(
                                    db,
                                    "UPSERT_GROUP",
                                    target.id,
                                    JSONObject().put("base_updated_at", target.updatedAt)
                                )
                                SyncManager.scheduleDebouncedSync(context)
                                toast("已重命名分组")
                            }
                        }
                    }
                ) {
                    Text("保存", color = AppColors.AccentBlue, fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameGroupTarget = null }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    // Add / Remove Lists in Group Dialog (matching Screenshot 1: "将列表添加到组中" + blue '+' / '✓')
    manageGroupTarget?.let { target ->
        val latestLists = lists.filter { !it.isDefault }
        AlertDialog(
            onDismissRequest = { manageGroupTarget = null },
            containerColor = AppColors.Dialog,
            title = {
                Text(
                    "将列表添加到组中",
                    color = AppColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (latestLists.isEmpty()) {
                        Text("暂无可添加的自定义列表", color = AppColors.TextMuted, fontSize = 14.sp)
                    } else {
                        latestLists.forEach { l ->
                            val inThisGroup = l.groupId == target.id
                            val otherGroupName = if (!inThisGroup && !l.groupId.isNullOrBlank()) {
                                groups.find { it.id == l.groupId }?.name
                            } else null
                            val accent = CloudThemes.byKey(l.themeGradient).primaryColor
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        scope.launch {
                                            val nextGroupId = if (inThisGroup) null else target.id
                                            db.listDao().setGroupId(l.id, nextGroupId)
                                            SyncManager.enqueueOp(
                                                db,
                                                "SET_LIST_GROUP",
                                                l.id,
                                                JSONObject().put("group_id", nextGroupId ?: JSONObject.NULL)
                                            )
                                            SyncManager.scheduleDebouncedSync(context)
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (l.icon.isBlank() || l.icon == "📋") {
                                    Icon(Icons.AutoMirrored.Outlined.List, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                                } else {
                                    Text(l.icon, fontSize = 18.sp)
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 14.dp)
                                ) {
                                    Text(l.name, color = AppColors.TextPrimary, fontSize = 15.sp)
                                    if (!otherGroupName.isNullOrBlank()) {
                                        Text("当前在「$otherGroupName」", color = AppColors.TextMuted, fontSize = 11.sp)
                                    }
                                }
                                Icon(
                                    imageVector = if (inThisGroup) Icons.Default.Check else Icons.Outlined.Add,
                                    contentDescription = if (inThisGroup) "已添加" else "添加",
                                    tint = AppColors.AccentBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { manageGroupTarget = null }) {
                    Text(if (manageGroupIsNew) "跳过" else "完成", color = AppColors.TextPrimary)
                }
            },
            dismissButton = {
                if (!manageGroupIsNew) {
                    TextButton(onClick = { manageGroupTarget = null }) {
                        Text("取消", color = AppColors.TextSecondary)
                    }
                }
            }
        )
    }

    // Confirm Ungroup Dialog
    ungroupConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { ungroupConfirmTarget = null },
            containerColor = AppColors.Dialog,
            title = { Text("取消分组「${target.name}」？", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "组内的所有列表和任务都会完整保留，仅移除该分组。",
                    color = AppColors.TextSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ungroupConfirmTarget = null
                    scope.launch {
                        db.listDao().clearGroupId(target.id)
                        db.listGroupDao().deleteById(target.id)
                        SyncManager.enqueueOp(db, "DELETE_GROUP", target.id)
                        SyncManager.scheduleDebouncedSync(context)
                        toast("已取消分组「${target.name}」")
                    }
                }) {
                    Text("取消分组", color = AppColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { ungroupConfirmTarget = null }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    // In-place Re-Login Dialog on HTTP 401 (never wipes local Room cache or pending_ops)
    if (showReLoginDialog) {
        AlertDialog(
            onDismissRequest = { if (!reLoginLoading) showReLoginDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("重新登录以同步", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "账号「$username」的登录凭证已失效。你的本地数据与待同步修改仍完整保留，输入密码后将自动恢复同步。",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = reLoginPassword,
                        onValueChange = { reLoginPassword = it },
                        label = { Text("登录密码", color = AppColors.TextSecondary) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.AccentBlue,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!reLoginError.isNullOrBlank()) {
                        Text(reLoginError!!, color = AppColors.Danger, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !reLoginLoading && reLoginPassword.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.AccentBlue, contentColor = AppColors.OnAccent),
                    onClick = {
                        scope.launch {
                            reLoginLoading = true
                            reLoginError = null
                            try {
                                val res = CloudToDoApi.login(savedServerUrl, username, reLoginPassword)
                                prefs.saveSession(res.token, res.userId, res.username)
                                SyncManager.clearAuthExpired()
                                showReLoginDialog = false
                                reLoginPassword = ""
                                syncFromCloud(res.token, savedServerUrl, force = true, notifyResult = true)
                            } catch (e: Exception) {
                                reLoginError = e.message ?: "登录失败"
                            } finally {
                                reLoginLoading = false
                            }
                        }
                    }
                ) {
                    Text(if (reLoginLoading) "登录中..." else "登录并同步")
                }
            },
            dismissButton = {
                TextButton(enabled = !reLoginLoading, onClick = { showReLoginDialog = false }) {
                    Text("稍后再说", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (confirmForceLogoutCount > 0) {
        AlertDialog(
            onDismissRequest = { confirmForceLogoutCount = 0 },
            containerColor = AppColors.Dialog,
            title = { Text("仍有未同步的修改", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "当前处于离线状态或同步失败，仍有 $confirmForceLogoutCount 条本地修改未上传到云端。强制退出将丢弃这些本地记录，确定继续吗？",
                    color = AppColors.TextSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmForceLogoutCount = 0
                    scope.launch {
                        SyncManager.clearAuthExpired()
                        prefs.saveSyncCursor(0L)
                        prefs.saveSession(null)
                        db.pendingOpDao().clearAll()
                        db.listDao().clearAll()
                        db.listGroupDao().clearAll()
                        db.taskDao().clearAll()
                        MyDayWidget.refreshAll(context)
                        showSettings = false
                        destination = null
                        selectedTaskId = null
                    }
                }) {
                    Text("仍要退出", color = AppColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForceLogoutCount = 0 }) {
                    Text("保留数据", color = AppColors.TextSecondary)
                }
            }
        )
    }
}
