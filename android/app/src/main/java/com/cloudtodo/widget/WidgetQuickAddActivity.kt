package com.cloudtodo.widget

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.data.SyncManager
import com.cloudtodo.data.TaskEntity
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.ui.AppColors
import com.cloudtodo.ui.CloudThemes
import com.cloudtodo.ui.DarkCloudPalette
import com.cloudtodo.ui.LightCloudPalette
import com.cloudtodo.ui.LocalCloudColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle as JavaTextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

/**
 * Translucent home-screen quick-add Activity floating directly over the launcher wallpaper,
 * matching Microsoft To Do's desktop widget "+" button experience (no jumping into main App).
 */
class WidgetQuickAddActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val scopeParam = intent?.getStringExtra(EXTRA_SCOPE) ?: "myday"

        setContent {
            val prefs = remember { ServerPrefs(applicationContext) }
            val themeMode by prefs.themeMode.collectAsState(initial = "system")
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            val palette = if (useDark) DarkCloudPalette else LightCloudPalette

            CompositionLocalProvider(LocalCloudColors provides palette) {
                MaterialTheme(
                    colorScheme = if (useDark) {
                        darkColorScheme(
                            primary = palette.accentBlue,
                            surface = palette.surface,
                            background = palette.background
                        )
                    } else {
                        lightColorScheme(
                            primary = palette.accentBlue,
                            surface = palette.surface,
                            background = palette.background
                        )
                    }
                ) {
                    WidgetQuickAddOverlay(
                        widgetScope = scopeParam,
                        onDismiss = { finishWithoutAnim() }
                    )
                }
            }
        }
    }

    private fun finishWithoutAnim() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_SCOPE = "widget_scope"
    }
}

@Composable
private fun WidgetQuickAddOverlay(
    widgetScope: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { LocalDatabase.get(context) }
    val prefs = remember { ServerPrefs(context) }
    val keyboardController = LocalSoftwareKeyboardController.current

    val lists by db.listDao().observeLists().collectAsState(initial = emptyList())
    val today = remember { LocalDate.now() }
    val tomorrow = remember { today.plusDays(1) }
    val nextMonday = remember { today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) }

    val initialListId = remember(widgetScope, lists) {
        when {
            widgetScope.startsWith("list:") -> {
                val id = widgetScope.removePrefix("list:")
                lists.find { it.id == id }?.id
            }
            else -> null
        } ?: lists.find { it.isDefault }?.id ?: lists.firstOrNull()?.id ?: ""
    }

    var title by remember { mutableStateOf("") }
    var selectedListId by remember(initialListId) { mutableStateOf(initialListId) }
    var dueDate by remember {
        mutableStateOf<String?>(if (widgetScope == "planned") today.toString() else null)
    }
    var dueTime by remember { mutableStateOf<String?>(null) }
    var recurrence by remember { mutableStateOf("none") }

    val generalPrefs by prefs.generalPrefs.collectAsState(initial = com.cloudtodo.data.GeneralPrefs())
    val startOfWeek = generalPrefs.startOfWeek
    var showListMenu by remember { mutableStateOf(false) }
    var showDueMenu by remember { mutableStateOf(false) }
    var showRemindMenu by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var dtPickerTab by remember { mutableStateOf<Int?>(null) }
    var showCustomRepeat by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }

    BackHandler {
        keyboardController?.hide()
        onDismiss()
    }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    val selectedList = lists.find { it.id == selectedListId }
        ?: lists.find { it.isDefault }
        ?: lists.firstOrNull()
    val accent = selectedList?.let { CloudThemes.byKey(it.themeGradient).primaryColor }
        ?: AppColors.AccentBlue

    fun submitTask() {
        val trimmed = title.trim()
        val targetListId = selectedListId.ifBlank { initialListId }
        if (trimmed.isEmpty() || targetListId.isBlank()) return

        val isMyDay = widgetScope == "myday"
        val isImportant = widgetScope == "important"
        val capturedDueDate = dueDate
        val capturedDueTime = dueTime
        val capturedRecurrence = recurrence

        title = ""
        dueDate = if (widgetScope == "planned") today.toString() else null
        dueTime = null
        recurrence = "none"

        scope.launch {
            val gPrefs = runCatching { prefs.generalPrefs.first() }.getOrDefault(com.cloudtodo.data.GeneralPrefs())
            val parsed = if (gPrefs.detectDateInTitle) {
                com.cloudtodo.util.DateTextParser.parse(trimmed, today)
            } else null
            val finalTitle = if (parsed != null && gPrefs.removeDateFromTitle && (parsed.date != null || parsed.time != null)) {
                parsed.cleanedTitle
            } else trimmed
            val finalDueDate = capturedDueDate ?: parsed?.date ?: if (widgetScope == "planned") today.toString() else null
            val finalDueTime = capturedDueTime ?: parsed?.time

            val username = runCatching { prefs.username.first() }.getOrDefault("")
            val finalTask = TaskEntity(
                id = UUID.randomUUID().toString(),
                listId = targetListId,
                title = finalTitle,
                isImportant = isImportant,
                myDayDate = if (isMyDay) today.toString() else null,
                dueDate = finalDueDate,
                dueTime = finalDueTime,
                recurrenceRule = capturedRecurrence,
                creatorUsername = username,
                syncStatus = "PENDING_PUSH"
            )
            db.taskDao().upsert(finalTask)
            AlarmScheduler.computeLocalTriggerMillis(finalTask.dueDate, finalTask.dueTime)?.let { ts ->
                AlarmScheduler.scheduleTaskReminder(context, finalTask.id, finalTask.title, ts)
            }
            MyDayWidget.refreshAll(context)
            val listName = lists.find { it.id == targetListId }?.name ?: "任务"
            val toastMsg = if (SyncManager.isNetworkAvailable(context)) {
                "已添加至「$listName」"
            } else {
                "离线已保存至「$listName」，联网后同步"
            }
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()

            SyncManager.enqueueOp(db, "UPSERT_TASK", finalTask.id)
            SyncManager.scheduleDebouncedSync(context, SyncManager.WIDGET_DEBOUNCE_MS)
        }
    }

    val barBg = if (AppColors.IsDark) Color(0xFF1F2126) else Color(0xFFFFFFFF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                keyboardController?.hide()
                onDismiss()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = barBg,
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                // Input row matching Microsoft To Do screenshot
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(1.5.dp, AppColors.TextMuted, CircleShape)
                    )
                    Spacer(Modifier.size(12.dp))
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it },
                        textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 16.sp),
                        cursorBrush = SolidColor(accent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitTask() }),
                        decorationBox = { inner ->
                            if (title.isEmpty()) Text("添加任务", color = AppColors.TextMuted, fontSize = 16.sp)
                            inner()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (title.isNotBlank()) accent else AppColors.Divider,
                        onClick = { submitTask() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = "添加",
                                tint = if (title.isNotBlank()) AppColors.OnAccent else AppColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Action chip row: List | Due Date | Remind Me | Repeat
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 归属清单 Dropdown
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showListMenu = true }.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.List,
                                contentDescription = null,
                                tint = AppColors.TextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = selectedList?.name ?: "任务",
                                fontSize = 13.sp,
                                color = AppColors.TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        DropdownMenu(
                            expanded = showListMenu,
                            onDismissRequest = { showListMenu = false },
                            modifier = Modifier.background(AppColors.Dialog)
                        ) {
                            lists.forEach { l ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${l.icon} ${l.name}",
                                            color = if (l.id == selectedList?.id) AppColors.AccentBlue else AppColors.TextPrimary,
                                            fontWeight = if (l.id == selectedList?.id) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        selectedListId = l.id
                                        showListMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // 设置截止日期 Dropdown
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showDueMenu = true }.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = if (dueDate != null) accent else AppColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = dueDate ?: "设置截止日期",
                                fontSize = 13.sp,
                                color = if (dueDate != null) accent else AppColors.TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = showDueMenu,
                            onDismissRequest = { showDueMenu = false },
                            modifier = Modifier.background(AppColors.Dialog)
                        ) {
                            val todayDow = today.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
                            val tmrDow = tomorrow.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
                            DropdownMenuItem(
                                text = { Text("今天 ($todayDow)", color = AppColors.TextPrimary) },
                                onClick = { dueDate = today.toString(); showDueMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("明天 ($tmrDow)", color = AppColors.TextPrimary) },
                                onClick = { dueDate = tomorrow.toString(); showDueMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("下周 (星期一)", color = AppColors.TextPrimary) },
                                onClick = { dueDate = nextMonday.toString(); showDueMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("选择日期与时间", color = AppColors.TextPrimary) },
                                onClick = {
                                    showDueMenu = false
                                    dtPickerTab = 0
                                }
                            )
                            if (dueDate != null) {
                                DropdownMenuItem(
                                    text = { Text("清除截止日期", color = AppColors.Danger) },
                                    onClick = { dueDate = null; dueTime = null; showDueMenu = false }
                                )
                            }
                        }
                    }

                    // 提醒我 Dropdown
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showRemindMenu = true }.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = if (dueTime != null) accent else AppColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = dueTime ?: "提醒我",
                                fontSize = 13.sp,
                                color = if (dueTime != null) accent else AppColors.TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = showRemindMenu,
                            onDismissRequest = { showRemindMenu = false },
                            modifier = Modifier.background(AppColors.Dialog)
                        ) {
                            val nowTime = LocalTime.now()
                            val oneHourLater = nowTime.plusHours(1)
                            val oneHourDate = if (oneHourLater.isBefore(nowTime)) tomorrow.toString() else today.toString()
                            val oneHourStr = String.format(Locale.US, "%02d:%02d", oneHourLater.hour, oneHourLater.minute)
                            DropdownMenuItem(
                                text = { Text("1 小时后 ($oneHourStr)", color = AppColors.TextPrimary) },
                                onClick = { dueDate = oneHourDate; dueTime = oneHourStr; showRemindMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("今日晚些时候 (22:00)", color = AppColors.TextPrimary) },
                                onClick = {
                                    dueDate = if (nowTime.hour >= 22) tomorrow.toString() else today.toString()
                                    dueTime = "22:00"
                                    showRemindMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("明天 (09:00)", color = AppColors.TextPrimary) },
                                onClick = { dueDate = tomorrow.toString(); dueTime = "09:00"; showRemindMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("选择日期和时间", color = AppColors.AccentBlue) },
                                onClick = {
                                    showRemindMenu = false
                                    dtPickerTab = 0
                                }
                            )
                            if (dueTime != null) {
                                DropdownMenuItem(
                                    text = { Text("清除提醒时间", color = AppColors.Danger) },
                                    onClick = { dueTime = null; showRemindMenu = false }
                                )
                            }
                        }
                    }

                    // 重复 Dropdown
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showRepeatMenu = true }.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Repeat,
                                contentDescription = null,
                                tint = if (recurrence != "none") accent else AppColors.TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = com.cloudtodo.util.RecurrenceHelper.formatCompact(recurrence, startOfWeek),
                                fontSize = 13.sp,
                                color = if (recurrence != "none") accent else AppColors.TextSecondary
                            )
                        }
                        DropdownMenu(
                            expanded = showRepeatMenu,
                            onDismissRequest = { showRepeatMenu = false },
                            modifier = Modifier.background(AppColors.Dialog)
                        ) {
                            CloudThemes.recurrenceLabels.forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, color = AppColors.TextPrimary) },
                                    onClick = { recurrence = key; showRepeatMenu = false }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("自定义...", color = accent, fontWeight = FontWeight.Medium) },
                                onClick = { showRepeatMenu = false; showCustomRepeat = true }
                            )
                        }
                    }
                }
            }
        }

        dtPickerTab?.let { tab ->
            val baseDate = runCatching { LocalDate.parse(dueDate) }.getOrNull() ?: today
            val baseTime = runCatching {
                if (!dueTime.isNullOrBlank()) LocalTime.parse(dueTime) else null
            }.getOrNull()
            com.cloudtodo.ui.DateTimePickerDialog(
                initialDate = baseDate,
                initialTime = baseTime,
                initialTab = tab,
                startOfWeek = startOfWeek,
                accent = accent,
                onDismiss = { dtPickerTab = null },
                onConfirm = { pickedDate, pickedTime ->
                    dueDate = pickedDate.toString()
                    dueTime = pickedTime?.let { String.format(Locale.US, "%02d:%02d", it.hour, it.minute) }
                    dtPickerTab = null
                }
            )
        }

        if (showCustomRepeat) {
            val baseDate = runCatching { LocalDate.parse(dueDate) }.getOrNull() ?: today
            com.cloudtodo.ui.CustomRecurrenceDialog(
                initialRule = recurrence,
                baseDate = baseDate,
                startOfWeek = startOfWeek,
                accent = accent,
                onDismiss = { showCustomRepeat = false },
                onConfirm = { rule ->
                    recurrence = rule
                    showCustomRepeat = false
                }
            )
        }
    }
}
