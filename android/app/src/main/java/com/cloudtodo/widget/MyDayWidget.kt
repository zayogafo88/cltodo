package com.cloudtodo.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.cloudtodo.MainActivity
import com.cloudtodo.R
import com.cloudtodo.data.CloudToDoApi
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.data.SyncManager
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.ui.CloudThemes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

private val TASK_ID_KEY = ActionParameters.Key<String>("task_id")
private val REFRESH_NONCE_KEY = longPreferencesKey("widget_refresh_nonce")

class MyDayWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    companion object {
        /**
         * Forces every active CloudToDo widget instance on the launcher to re-render immediately
         * by bumping its Glance state nonce before invoking update().
         */
        suspend fun refreshAll(context: Context) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val manager = GlanceAppWidgetManager(context)
                    val ids = manager.getGlanceIds(MyDayWidget::class.java)
                    val widget = MyDayWidget()
                    val nonce = System.currentTimeMillis()
                    for (gid in ids) {
                        runCatching {
                            updateAppWidgetState(context, PreferencesGlanceStateDefinition, gid) { prefs ->
                                prefs.toMutablePreferences().apply {
                                    this[REFRESH_NONCE_KEY] = nonce
                                }
                            }
                            widget.update(context, gid)
                        }
                    }
                }
            }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now().toString()
        val prefs = ServerPrefs(context)
        val rawScope = runCatching { prefs.widgetScope.first() }.getOrDefault("myday")
        val db = LocalDatabase.get(context)
        val lists = db.listDao().getAllSnapshot()
        val taskDao = db.taskDao()

        val selectedList = if (rawScope.startsWith("list:")) {
            val targetId = rawScope.removePrefix("list:")
            lists.find { it.id == targetId }
        } else null

        val effectiveScope = when {
            rawScope == "myday" || rawScope == "important" || rawScope == "planned" || rawScope == "all" -> rawScope
            selectedList != null -> rawScope
            else -> "myday"
        }

        val tasks = when {
            effectiveScope == "myday" -> taskDao.getMyDaySnapshot(today)
            effectiveScope == "important" -> taskDao.getImportantSnapshot()
            effectiveScope == "planned" -> taskDao.getPlannedSnapshot()
            effectiveScope == "all" -> taskDao.getAllPendingSnapshot()
            selectedList != null -> taskDao.getListSnapshot(selectedList.id)
            else -> taskDao.getMyDaySnapshot(today)
        }

        val headerTitle = when {
            effectiveScope == "myday" -> "我的一天 ⌄"
            effectiveScope == "important" -> "重要 ⌄"
            effectiveScope == "planned" -> "计划内 ⌄"
            effectiveScope == "all" -> "全部待办 ⌄"
            selectedList != null -> "${selectedList.name} ⌄"
            else -> "我的一天 ⌄"
        }

        val themePreset = when {
            effectiveScope == "important" -> CloudThemes.byKey("theme-rose")
            effectiveScope == "planned" -> CloudThemes.byKey("theme-teal")
            selectedList != null -> CloudThemes.byKey(selectedList.themeGradient)
            else -> CloudThemes.byKey("theme-forest")
        }

        // Adaptive Day/Night colors matching the user's Microsoft To Do widget screenshot
        val cardBg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1D2024))
        val textPrimary = ColorProvider(day = Color(0xFF111827), night = Color(0xFFE5E7EB))
        val textSecondary = ColorProvider(day = Color(0xFF6B7280), night = Color(0xFF9CA3AF))
        val iconTint = ColorProvider(day = Color(0xFF374151), night = Color(0xFFE5E7EB))
        val dividerColor = ColorProvider(day = Color(0xFFE5E7EB), night = Color(0xFF2B2F36))
        val rowAccent = ColorProvider(day = themePreset.lightAccent, night = themePreset.darkAccent)

        val openListIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("widget_action", "open_scope")
            putExtra("widget_scope", effectiveScope)
        }
        val quickAddIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("widget_action", "quick_add_scope")
            putExtra("widget_scope", effectiveScope)
        }
        val pickWidgetListIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("widget_action", "pick_widget_list")
        }

        provideContent {
            // Read state nonce so Compose/Glance always invalidates on refreshAll()
            @Suppress("UNUSED_VARIABLE")
            val nonce = currentState(REFRESH_NONCE_KEY) ?: 0L

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(cardBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Header row: Brand Check + "<List Name> ⌄" (tap to cycle) | Refresh + Add + Pick List
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_brand),
                        contentDescription = "CloudToDo",
                        modifier = GlanceModifier
                            .size(21.dp)
                            .clickable(actionStartActivity(openListIntent))
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        text = headerTitle,
                        maxLines = 1,
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = textPrimary
                        ),
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(actionRunCallback<CycleWidgetScopeAction>())
                    )
                    Box(
                        modifier = GlanceModifier
                            .size(30.dp)
                            .clickable(actionRunCallback<RefreshWidgetAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_refresh),
                            contentDescription = "同步刷新",
                            colorFilter = ColorFilter.tint(iconTint),
                            modifier = GlanceModifier.size(19.dp)
                        )
                    }
                    Spacer(GlanceModifier.width(4.dp))
                    Box(
                        modifier = GlanceModifier
                            .size(30.dp)
                            .clickable(actionStartActivity(quickAddIntent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_add),
                            contentDescription = "添加任务",
                            colorFilter = ColorFilter.tint(iconTint),
                            modifier = GlanceModifier.size(21.dp)
                        )
                    }
                    Spacer(GlanceModifier.width(4.dp))
                    Box(
                        modifier = GlanceModifier
                            .size(30.dp)
                            .clickable(actionStartActivity(pickWidgetListIntent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_settings),
                            contentDescription = "选择清单",
                            colorFilter = ColorFilter.tint(iconTint),
                            modifier = GlanceModifier.size(18.dp)
                        )
                    }
                }

                if (tasks.isEmpty()) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .clickable(actionStartActivity(openListIntent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "当前清单暂无待办，点标题切换清单或点 + 新建",
                            style = TextStyle(fontSize = 12.sp, color = textSecondary)
                        )
                    }
                } else {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        items(tasks, itemId = { it.id.hashCode().toLong() }) { task ->
                            Column(modifier = GlanceModifier.fillMaxWidth()) {
                                Row(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = GlanceModifier
                                            .size(26.dp)
                                            .clickable(
                                                actionRunCallback<CompleteTaskWidgetAction>(
                                                    actionParametersOf(TASK_ID_KEY to task.id)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_widget_circle),
                                            contentDescription = "完成",
                                            colorFilter = ColorFilter.tint(rowAccent),
                                            modifier = GlanceModifier.size(19.dp)
                                        )
                                    }
                                    Spacer(GlanceModifier.width(8.dp))
                                    Column(
                                        modifier = GlanceModifier
                                            .defaultWeight()
                                            .clickable(actionStartActivity(openListIntent))
                                    ) {
                                        Text(
                                            text = task.title,
                                            maxLines = 1,
                                            style = TextStyle(
                                                fontSize = 14.sp,
                                                color = textPrimary
                                            )
                                        )
                                        if (!task.dueTime.isNullOrBlank()) {
                                            Text(
                                                text = "${task.dueDate?.takeLast(5) ?: ""} ${task.dueTime}".trim(),
                                                maxLines = 1,
                                                style = TextStyle(
                                                    fontSize = 11.sp,
                                                    color = textSecondary
                                                )
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = GlanceModifier
                                            .size(28.dp)
                                            .clickable(
                                                actionRunCallback<ToggleImportantWidgetAction>(
                                                    actionParametersOf(TASK_ID_KEY to task.id)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            provider = ImageProvider(
                                                if (task.isImportant) R.drawable.ic_widget_star_filled
                                                else R.drawable.ic_widget_star_outline
                                            ),
                                            contentDescription = "重要",
                                            colorFilter = ColorFilter.tint(rowAccent),
                                            modifier = GlanceModifier.size(18.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .height(0.8.dp)
                                        .background(dividerColor)
                                ) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val prefs = ServerPrefs(context)
        val token = runCatching { prefs.token.first() }.getOrNull()
        val serverUrl = runCatching { prefs.serverUrl.first() }.getOrNull()
        if (!token.isNullOrBlank() && !serverUrl.isNullOrBlank()) {
            SyncManager.syncAll(context, serverUrl, token)
        } else {
            MyDayWidget.refreshAll(context)
        }
    }
}

class CycleWidgetScopeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val lists = LocalDatabase.get(context).listDao().getAllSnapshot()
        val scopes = buildList {
            add("myday")
            add("important")
            add("planned")
            lists.forEach { add("list:${it.id}") }
            add("all")
        }
        ServerPrefs(context).cycleWidgetScope(scopes)
        MyDayWidget.refreshAll(context)
    }
}

class CompleteTaskWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TASK_ID_KEY] ?: return
        val db = LocalDatabase.get(context)
        val task = db.taskDao().getById(taskId) ?: return
        val updated = task.copy(isCompleted = true, syncStatus = "PENDING_PUSH")
        db.taskDao().upsert(updated)
        AlarmScheduler.cancelReminder(context, taskId)
        MyDayWidget.refreshAll(context)

        val prefs = ServerPrefs(context)
        val token = runCatching { prefs.token.first() }.getOrNull()
        val serverUrl = runCatching { prefs.serverUrl.first() }.getOrNull()
        if (!token.isNullOrBlank() && !serverUrl.isNullOrBlank()) {
            runCatching { CloudToDoApi.toggleComplete(serverUrl, token, taskId, true) }
                .onSuccess { spawned ->
                    if (spawned) SyncManager.syncAll(context, serverUrl, token)
                }
                .onFailure {
                    SyncManager.enqueueOp(db, "TOGGLE_COMPLETE", taskId, JSONObject().put("completed", true))
                }
        } else {
            SyncManager.enqueueOp(db, "TOGGLE_COMPLETE", taskId, JSONObject().put("completed", true))
        }
    }
}

class ToggleImportantWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TASK_ID_KEY] ?: return
        val db = LocalDatabase.get(context)
        val task = db.taskDao().getById(taskId) ?: return
        val updated = task.copy(isImportant = !task.isImportant, syncStatus = "PENDING_PUSH")
        db.taskDao().upsert(updated)
        MyDayWidget.refreshAll(context)

        val prefs = ServerPrefs(context)
        val token = runCatching { prefs.token.first() }.getOrNull()
        val serverUrl = runCatching { prefs.serverUrl.first() }.getOrNull()
        if (!token.isNullOrBlank() && !serverUrl.isNullOrBlank()) {
            runCatching { CloudToDoApi.updateTask(serverUrl, token, updated) }
                .onFailure { SyncManager.enqueueOp(db, "UPDATE_TASK", taskId) }
        } else {
            SyncManager.enqueueOp(db, "UPDATE_TASK", taskId)
        }
    }
}

class MyDayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MyDayWidget()
}
