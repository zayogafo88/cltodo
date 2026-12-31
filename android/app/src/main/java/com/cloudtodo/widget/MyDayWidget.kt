package com.cloudtodo.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
private val WIDGET_SCOPE_KEY = stringPreferencesKey("widget_scope_v2")

class MyDayWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    companion object {
        /**
         * Updates the selected list scope for either a specific widget instance (when picked
         * directly on the home screen) or all active widgets (when picked in App Settings),
         * then forces an immediate Glance re-render.
         */
        suspend fun setScope(context: Context, scopeKey: String, appWidgetId: Int? = null) {
            withContext(Dispatchers.IO) {
                runCatching { ServerPrefs(context).saveWidgetScope(scopeKey) }
                runCatching {
                    val manager = GlanceAppWidgetManager(context)
                    val targetIds = if (appWidgetId != null && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        listOfNotNull(runCatching { manager.getGlanceIdBy(appWidgetId) }.getOrNull())
                            .ifEmpty { manager.getGlanceIds(MyDayWidget::class.java) }
                    } else {
                        manager.getGlanceIds(MyDayWidget::class.java)
                    }
                    val widget = MyDayWidget()
                    val nonce = System.currentTimeMillis()
                    for (gid in targetIds) {
                        runCatching {
                            updateAppWidgetState(context, PreferencesGlanceStateDefinition, gid) { prefs ->
                                prefs.toMutablePreferences().apply {
                                    this[WIDGET_SCOPE_KEY] = scopeKey
                                    this[REFRESH_NONCE_KEY] = nonce
                                }
                            }
                            widget.update(context, gid)
                        }
                    }
                }
            }
        }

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
        val db = LocalDatabase.get(context)
        val prefs = ServerPrefs(context)
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val initialScope = runCatching { prefs.widgetScope.first() }.getOrDefault("myday")
        val initialLists = runCatching { db.listDao().getAllSnapshot() }.getOrDefault(emptyList())
        val initialTasks = runCatching { db.taskDao().getAllPendingSnapshot() }.getOrDefault(emptyList())

        // Adaptive Day/Night colors matching Microsoft To Do desktop widget
        val cardBg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1D2024))
        val textPrimary = ColorProvider(day = Color(0xFF111827), night = Color(0xFFE5E7EB))
        val textSecondary = ColorProvider(day = Color(0xFF6B7280), night = Color(0xFF9CA3AF))
        val iconTint = ColorProvider(day = Color(0xFF374151), night = Color(0xFFE5E7EB))
        val dividerColor = ColorProvider(day = Color(0xFFE5E7EB), night = Color(0xFF2B2F36))

        provideContent {
            // Read live Glance state & live Room Flows INSIDE provideContent so switching lists
            // or completing/editing tasks updates the home-screen widget immediately!
            @Suppress("UNUSED_VARIABLE")
            val nonce = currentState(REFRESH_NONCE_KEY) ?: 0L
            val rawScope = currentState(WIDGET_SCOPE_KEY) ?: initialScope
            val lists by db.listDao().observeLists().collectAsState(initial = initialLists)
            val allTasks by db.taskDao().observeAll().collectAsState(initial = initialTasks)

            val today = LocalDate.now().toString()
            val selectedList = if (rawScope.startsWith("list:")) {
                val targetId = rawScope.removePrefix("list:")
                lists.find { it.id == targetId }
            } else null

            val effectiveScope = when {
                rawScope == "myday" || rawScope == "important" || rawScope == "planned" || rawScope == "all" -> rawScope
                selectedList != null -> rawScope
                else -> "myday"
            }

            val pendingTasks = allTasks.filter { !it.isCompleted }
            val tasks = when {
                effectiveScope == "myday" -> pendingTasks.filter { it.myDayDate == today }
                effectiveScope == "important" -> pendingTasks.filter { it.isImportant }
                effectiveScope == "planned" -> pendingTasks.filter { !it.dueDate.isNullOrBlank() || it.recurrenceRule != "none" }
                effectiveScope == "all" -> pendingTasks
                selectedList != null -> pendingTasks.filter { it.listId == selectedList.id }
                else -> pendingTasks.filter { it.myDayDate == today }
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
            val rowAccent = ColorProvider(day = themePreset.lightAccent, night = themePreset.darkAccent)

            // Unique Intent data URIs prevent Android PendingIntent caching stale extras
            val openListIntent = Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("cloudtodo://widget/open/$appWidgetId/$effectiveScope")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("widget_action", "open_scope")
                putExtra("widget_scope", effectiveScope)
            }
            val quickAddIntent = Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("cloudtodo://widget/add/$appWidgetId/$effectiveScope")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("widget_action", "quick_add_scope")
                putExtra("widget_scope", effectiveScope)
            }
            val openDesktopPickerIntent = Intent(context, WidgetListPickerActivity::class.java).apply {
                data = Uri.parse("cloudtodo://widget/picker/$appWidgetId/$effectiveScope/$nonce")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(WidgetListPickerActivity.EXTRA_CURRENT_SCOPE, effectiveScope)
            }
            val openSettingsIntent = Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("cloudtodo://widget/settings/$appWidgetId")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("widget_action", "settings")
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(cardBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Header row: Brand Check + "<List Name> ⌄" (pops desktop translucent picker!) | Refresh + Add + Settings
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
                            .clickable(actionStartActivity(openDesktopPickerIntent))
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
                            .clickable(actionStartActivity(openSettingsIntent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_settings),
                            contentDescription = "设置",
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
                            text = "暂无待办，点上方标题切换列表或点 + 添加任务",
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
