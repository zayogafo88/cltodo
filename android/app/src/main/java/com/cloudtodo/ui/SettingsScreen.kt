package com.cloudtodo.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.GeneralPrefs
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.notification.ReminderScheduleStatus
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    username: String,
    serverUrl: String,
    themeMode: String,
    generalPrefs: GeneralPrefs,
    isSyncing: Boolean,
    pendingCount: Int = 0,
    isGuest: Boolean = false,
    onLoginClick: () -> Unit = {},
    onBack: () -> Unit,
    onSelectThemeMode: (String) -> Unit,
    onToggleGeneralFlag: (key: String, value: Boolean) -> Unit,
    onSelectStartOfWeek: (String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onScanServerQr: () -> Unit,
    onSyncNow: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onLogout: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var serverInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var notifGranted by remember { mutableStateOf(AlarmScheduler.hasNotificationPermission(context)) }
    var exactAlarmGranted by remember { mutableStateOf(AlarmScheduler.canScheduleExactAlarms(context)) }
    var confirmLogout by remember { mutableStateOf(false) }
    var showStartOfWeekDialog by remember { mutableStateOf(false) }

    // Re-check permissions whenever returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = AlarmScheduler.hasNotificationPermission(context)
                exactAlarmGranted = AlarmScheduler.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val cardBorder = if (AppColors.IsDark) null else BorderStroke(1.dp, AppColors.CardBorder)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.ListCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Native top app bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = AppColors.TextPrimary)
            }
            Text(
                text = "设置",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Account Profile Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Surface,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AppColors.AccentBlue.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = username.take(1).uppercase().ifBlank { "U" },
                            color = AppColors.AccentBlue,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.size(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isGuest) "本地离线用户" else username.ifBlank { "CloudToDo 用户" },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.TextPrimary
                        )
                        Text(
                            text = if (isGuest) "数据仅保存在本机 · 登录后自动同步" else serverUrl.removePrefix("https://").removePrefix("http://"),
                            fontSize = 12.sp,
                            color = AppColors.TextSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.AccentBlue.copy(alpha = 0.14f),
                        onClick = { if (isGuest) onLoginClick() else onSyncNow() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.CloudSync, null, tint = AppColors.AccentBlue, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (isGuest) "登录" else if (isSyncing) "同步中" else "同步",
                                color = AppColors.AccentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Section 2: General (matching Microsoft To Do Android settings screenshot)
            SectionHeader("常规")
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Surface,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    GeneralSwitchRow(
                        title = "在顶部添加新任务",
                        checked = generalPrefs.addTaskAtTop,
                        onCheckedChange = { onToggleGeneralFlag("addTaskAtTop", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    GeneralSwitchRow(
                        title = "将带有星标的任务移至顶部",
                        checked = generalPrefs.moveStarredToTop,
                        onCheckedChange = { onToggleGeneralFlag("moveStarredToTop", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    GeneralSwitchRow(
                        title = "播放完成提示音",
                        checked = generalPrefs.playSoundOnComplete,
                        onCheckedChange = { onToggleGeneralFlag("playSoundOnComplete", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    GeneralSwitchRow(
                        title = "在删除前确认",
                        checked = generalPrefs.confirmBeforeDelete,
                        onCheckedChange = { onToggleGeneralFlag("confirmBeforeDelete", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    GeneralSwitchRow(
                        title = "在\"我的一天\"中显示\"今天截止\"的任务",
                        checked = generalPrefs.showDueTodayInMyDay,
                        onCheckedChange = { onToggleGeneralFlag("showDueTodayInMyDay", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    GeneralSwitchRow(
                        title = "识别任务标题中的日期和时间",
                        checked = generalPrefs.detectDateInTitle,
                        onCheckedChange = { onToggleGeneralFlag("detectDateInTitle", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    GeneralSwitchRow(
                        title = "识别后从任务标题中删除日期和时间",
                        checked = generalPrefs.removeDateFromTitle,
                        enabled = generalPrefs.detectDateInTitle,
                        onCheckedChange = { onToggleGeneralFlag("removeDateFromTitle", it) }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showStartOfWeekDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("一周的开始", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                            val weekLabel = when (generalPrefs.startOfWeek) {
                                "monday" -> "星期一"
                                "sunday" -> "星期日"
                                else -> "系统默认"
                            }
                            Text(weekLabel, fontSize = 12.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Section 3: Appearance / Theme Mode
            SectionHeader("外观与主题")
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Surface,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("主题模式", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AppColors.ListCanvas, RoundedCornerShape(10.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeOptionChip(
                            label = "跟随系统",
                            icon = Icons.Outlined.BrightnessAuto,
                            selected = themeMode == "system",
                            onClick = { onSelectThemeMode("system") },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionChip(
                            label = "浅色",
                            icon = Icons.Outlined.LightMode,
                            selected = themeMode == "light",
                            onClick = { onSelectThemeMode("light") },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionChip(
                            label = "深色",
                            icon = Icons.Outlined.DarkMode,
                            selected = themeMode == "dark",
                            onClick = { onSelectThemeMode("dark") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Section 3: Reminders & Notification Diagnostics
            SectionHeader("提醒与系统通知")
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Surface,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    PermissionRow(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "系统通知权限",
                        subtitle = if (notifGranted) "已允许弹出任务提醒通知" else "未授权通知，点击立即开启",
                        granted = notifGranted,
                        onClick = {
                            if (notifGranted) {
                                AlarmScheduler.openNotificationSettings(context)
                            } else {
                                onRequestNotificationPermission()
                            }
                        }
                    )
                    HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(start = 52.dp))
                    PermissionRow(
                        icon = Icons.Outlined.Alarm,
                        title = "精确闹钟唤醒权限",
                        subtitle = if (exactAlarmGranted) "已允许准点唤醒提醒" else "建议开启，防止锁屏后延迟提醒",
                        granted = exactAlarmGranted,
                        onClick = { AlarmScheduler.openExactAlarmSettings(context) }
                    )
                    HorizontalDivider(color = AppColors.Divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val ok = AlarmScheduler.sendTestNotification(context)
                                if (ok) {
                                    onToast("已发送测试通知，请查看通知栏")
                                } else {
                                    onRequestNotificationPermission()
                                    onToast("请先开启通知权限")
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppColors.Divider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("立即测试通知", fontSize = 13.sp, color = AppColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                val status = AlarmScheduler.scheduleDelayedTestReminder(context, 5)
                                when (status) {
                                    ReminderScheduleStatus.SCHEDULED_EXACT ->
                                        onToast("已设 5 秒后定时提醒，可锁屏或切后台测试")
                                    ReminderScheduleStatus.SCHEDULED_INEXACT ->
                                        onToast("已设 5 秒后提醒（未开精确闹钟可能略有延迟）")
                                    ReminderScheduleStatus.NO_NOTIFICATION_PERMISSION -> {
                                        onRequestNotificationPermission()
                                        onToast("请先允许通知权限再测试提醒")
                                    }
                                    ReminderScheduleStatus.PAST_TIME -> Unit
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.AccentBlue,
                                contentColor = AppColors.OnAccent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("5 秒定时提醒", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Section 4: Server Connection
            SectionHeader("服务器连接")
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Surface,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text("Cloudflare Worker 地址", color = AppColors.TextSecondary) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = onScanServerQr) {
                                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "扫码", tint = AppColors.AccentBlue)
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.AccentBlue,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val ok = CloudToDoApi.health(serverInput)
                                    onToast(if (ok) "服务器连接正常" else "无法连接服务器，请检查地址")
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppColors.Divider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Speed, null, tint = AppColors.TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("连接测试", fontSize = 13.sp, color = AppColors.TextPrimary)
                        }
                        Button(
                            onClick = { onSaveServerUrl(serverInput) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.AccentBlue,
                                contentColor = AppColors.OnAccent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存地址", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Section 4.5: Home Screen Widget (independent per-widget list switching!)
            SectionHeader("桌面小组件")
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Surface,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CloudToDo 待办列表", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                        Text("可添加多个小组件，点各自标题独立切换显示清单", fontSize = 12.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
                    }
                    Spacer(Modifier.size(10.dp))
                    Button(
                        onClick = {
                            val mgr = android.appwidget.AppWidgetManager.getInstance(context)
                            val provider = android.content.ComponentName(context, com.cloudtodo.widget.MyDayWidgetReceiver::class.java)
                            if (mgr.isRequestPinAppWidgetSupported) {
                                val ok = mgr.requestPinAppWidget(provider, null, null)
                                onToast(if (ok) "请在系统弹窗中确认添加到桌面" else "请在手机桌面长按空白处 → 小组件 → CloudToDo 添加")
                            } else {
                                onToast("当前桌面不支持自动添加，请长按桌面空白处 → 小组件 → 找到 CloudToDo")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.AccentBlue,
                            contentColor = AppColors.OnAccent
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("添加到桌面", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Section 5: Login (guest) or Logout (signed in)
            if (isGuest) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = cardBorder,
                    onClick = onLoginClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, tint = AppColors.AccentBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("登录云端账号并同步", color = AppColors.AccentBlue, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = cardBorder,
                    onClick = { confirmLogout = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = AppColors.Danger, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("退出登录", color = AppColors.Danger, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Text(
                text = "CloudToDo Android · v3.1.2",
                fontSize = 12.sp,
                color = AppColors.TextMuted,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp)
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showStartOfWeekDialog) {
        val options = listOf(
            "system" to "系统默认",
            "monday" to "星期一",
            "sunday" to "星期日"
        )
        AlertDialog(
            onDismissRequest = { showStartOfWeekDialog = false },
            containerColor = AppColors.Dialog,
            title = { Text("一周的开始", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
            text = {
                Column {
                    options.forEach { (key, label) ->
                        val selected = generalPrefs.startOfWeek == key
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectStartOfWeek(key)
                                    showStartOfWeekDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    onSelectStartOfWeek(key)
                                    showStartOfWeekDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = AppColors.AccentBlue,
                                    unselectedColor = AppColors.TextMuted
                                )
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(label, fontSize = 15.sp, color = AppColors.TextPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStartOfWeekDialog = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = AppColors.Dialog,
            title = { Text("退出登录？", color = AppColors.TextPrimary) },
            text = {
                Text(
                    text = if (pendingCount > 0) {
                        "退出前将先自动同步本地 $pendingCount 条未上传修改；同步完成后清除本地离线缓存。"
                    } else {
                        "退出后会清除本地离线缓存，下次登录将重新从云端同步。"
                    },
                    color = AppColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text(if (pendingCount > 0) "同步并退出" else "确认退出", color = AppColors.Danger, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text("取消", color = AppColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun GeneralSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            color = AppColors.TextPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AppColors.OnAccent,
                checkedTrackColor = AppColors.AccentBlue,
                uncheckedThumbColor = AppColors.TextMuted,
                uncheckedTrackColor = AppColors.ListCanvas,
                uncheckedBorderColor = AppColors.Divider
            )
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = AppColors.TextSecondary,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun ThemeOptionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) AppColors.Surface else Color.Transparent,
        shadowElevation = if (selected && !AppColors.IsDark) 1.dp else 0.dp,
        border = if (selected && AppColors.IsDark) BorderStroke(1.dp, AppColors.Divider) else null,
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) AppColors.AccentBlue else AppColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.size(5.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) AppColors.AccentBlue else AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (granted) AppColors.AccentGreen else AppColors.Danger, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = AppColors.TextPrimary, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.size(8.dp))
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (granted) AppColors.AccentGreen.copy(alpha = 0.14f) else AppColors.Danger.copy(alpha = 0.14f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (granted) AppColors.AccentGreen else AppColors.Danger,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (granted) "已开启" else "去开启",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (granted) AppColors.AccentGreen else AppColors.Danger
                )
            }
        }
        Spacer(Modifier.size(4.dp))
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
    }
}
