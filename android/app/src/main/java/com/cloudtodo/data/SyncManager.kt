package com.cloudtodo.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.room.withTransaction
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.widget.MyDayWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

enum class SyncOutcome {
    SUCCESS,
    SKIPPED,
    OFFLINE,
    AUTH_EXPIRED,
    ERROR
}

object SyncManager {
    private data class StepRow(
        val id: String,
        val taskId: String,
        val title: String,
        val isCompleted: Boolean,
        val deleted: Boolean,
        val sortOrder: Long
    )

    const val DEBOUNCE_DELAY_MS = 30_000L
    const val WIDGET_DEBOUNCE_MS = 8_000L
    const val RESUME_COOLDOWN_MS = 5 * 60_000L
    const val RECONNECT_COOLDOWN_MS = 60_000L

    private val syncMutex = Mutex()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val networkMonitorStarted = AtomicBoolean(false)

    private var debounceJob: Job? = null
    private var reconnectJob: Job? = null

    @Volatile
    var lastSuccessSyncMs: Long = 0L
        private set

    @Volatile
    var serverOffsetMs: Long = 0L
        private set

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _authExpired = MutableStateFlow(false)
    val authExpired: StateFlow<Boolean> = _authExpired.asStateFlow()

    private val _lastSyncAtMs = MutableStateFlow(0L)
    val lastSyncAtMs: StateFlow<Long> = _lastSyncAtMs.asStateFlow()

    fun nowServerMs(): Long = System.currentTimeMillis() + serverOffsetMs

    fun clearAuthExpired() {
        _authExpired.value = false
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    fun startNetworkMonitor(context: Context) {
        val appCtx = context.applicationContext
        _isOnline.value = isNetworkAvailable(appCtx)
        if (!networkMonitorStarted.compareAndSet(false, true)) return

        runCatching {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnline.value = true
                    reconnectJob?.cancel()
                    reconnectJob = appScope.launch {
                        delay(1_500L)
                        val prefs = ServerPrefs(appCtx)
                        val token = runCatching { prefs.token.first() }.getOrNull()
                        val serverUrl = runCatching { prefs.serverUrl.first() }.getOrNull()
                        if (token.isNullOrBlank() || serverUrl.isNullOrBlank() || _authExpired.value) return@launch

                        val hasPending = LocalDatabase.get(appCtx).pendingOpDao().getAll().isNotEmpty()
                        val elapsed = System.currentTimeMillis() - lastSuccessSyncMs
                        if (hasPending || lastSuccessSyncMs == 0L || elapsed >= RECONNECT_COOLDOWN_MS) {
                            syncAll(appCtx, serverUrl, token)
                        }
                    }
                }

                override fun onLost(network: Network) {
                    _isOnline.value = isNetworkAvailable(appCtx)
                }
            })
        }
    }

    /**
     * Deduplicating enqueue: collapses repeated edits to the same entity into one op
     * while preserving any earlier base_updated_at for clock-skew-safe LWW.
     */
    suspend fun enqueueOp(
        db: LocalDatabase,
        opType: String,
        entityId: String,
        payload: JSONObject = JSONObject()
    ) {
        val dao = db.pendingOpDao()
        val existingOps = dao.getAll().filter { it.entityId == entityId }
        val mergedPayload = JSONObject(payload.toString())

        // Preserve earliest base_updated_at across multiple edits to the same entity
        if (!mergedPayload.has("base_updated_at")) {
            val prevBase = existingOps
                .mapNotNull { runCatching { JSONObject(it.payloadJson) }.getOrNull() }
                .firstOrNull { it.has("base_updated_at") && !it.isNull("base_updated_at") }
                ?.optLong("base_updated_at")
            if (prevBase != null && prevBase > 0L) {
                mergedPayload.put("base_updated_at", prevBase)
            }
        }

        when (opType) {
            "DELETE_TASK" -> {
                dao.deleteMatching("UPSERT_TASK", entityId)
                dao.deleteMatching("CREATE_TASK", entityId)
                dao.deleteMatching("UPDATE_TASK", entityId)
                dao.deleteMatching("TOGGLE_COMPLETE", entityId)
                dao.deleteMatching("DELETE_TASK", entityId)
            }
            "DELETE_LIST" -> {
                dao.deleteMatching("UPSERT_LIST", entityId)
                dao.deleteMatching("SET_LIST_GROUP", entityId)
                dao.deleteMatching("DELETE_LIST", entityId)
            }
            "DELETE_GROUP" -> {
                dao.deleteMatching("UPSERT_GROUP", entityId)
                dao.deleteMatching("DELETE_GROUP", entityId)
            }
            "DELETE_STEP" -> {
                dao.deleteMatching("UPSERT_STEP", entityId)
                dao.deleteMatching("DELETE_STEP", entityId)
            }
            else -> {
                dao.deleteMatching(opType, entityId)
            }
        }

        dao.insert(
            PendingOpEntity(
                opType = opType,
                entityId = entityId,
                payloadJson = mergedPayload.toString(),
                createdAt = nowServerMs()
            )
        )
    }

    fun scheduleDebouncedSync(context: Context, delayMs: Long = DEBOUNCE_DELAY_MS) {
        val appCtx = context.applicationContext
        debounceJob?.cancel()
        if (!isNetworkAvailable(appCtx)) {
            _isOnline.value = false
            return
        }
        debounceJob = appScope.launch {
            delay(delayMs)
            val prefs = ServerPrefs(appCtx)
            val token = runCatching { prefs.token.first() }.getOrNull()
            val serverUrl = runCatching { prefs.serverUrl.first() }.getOrNull()
            if (!token.isNullOrBlank() && !serverUrl.isNullOrBlank() && !_authExpired.value) {
                syncAll(appCtx, serverUrl, token)
            }
        }
    }

    fun flushIfDirty(context: Context) {
        val appCtx = context.applicationContext
        debounceJob?.cancel()
        debounceJob = null
        appScope.launch {
            if (!isNetworkAvailable(appCtx)) {
                _isOnline.value = false
                return@launch
            }
            val db = LocalDatabase.get(appCtx)
            if (db.pendingOpDao().getAll().isEmpty()) return@launch
            val prefs = ServerPrefs(appCtx)
            val token = runCatching { prefs.token.first() }.getOrNull()
            val serverUrl = runCatching { prefs.serverUrl.first() }.getOrNull()
            if (!token.isNullOrBlank() && !serverUrl.isNullOrBlank() && !_authExpired.value) {
                syncAll(appCtx, serverUrl, token)
            }
        }
    }

    private suspend fun buildPushPayload(
        db: LocalDatabase,
        ops: List<PendingOpEntity>
    ): JSONObject? {
        if (ops.isEmpty()) return null

        val groupsMap = LinkedHashMap<String, JSONObject>()
        val deletedGroupsSet = LinkedHashSet<String>()
        val listsMap = LinkedHashMap<String, JSONObject>()
        val groupAssignMap = LinkedHashMap<String, JSONObject>()
        val tasksMap = LinkedHashMap<String, JSONObject>()
        val stepsMap = LinkedHashMap<String, JSONObject>()

        val now = nowServerMs()

        for (op in ops) {
            val payload = runCatching { JSONObject(op.payloadJson) }.getOrDefault(JSONObject())
            val baseUpdated = if (payload.has("base_updated_at") && !payload.isNull("base_updated_at")) {
                payload.optLong("base_updated_at")
            } else null

            when (op.opType) {
                "UPSERT_GROUP" -> {
                    val g = db.listGroupDao().getById(op.entityId) ?: continue
                    deletedGroupsSet.remove(g.id)
                    groupsMap[g.id] = JSONObject()
                        .put("id", g.id)
                        .put("name", g.name)
                        .put("is_collapsed", if (g.isCollapsed) 1 else 0)
                        .put("sort_order", g.sortOrder)
                        .put("updated_at", g.updatedAt)
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                }
                "DELETE_GROUP" -> {
                    groupsMap.remove(op.entityId)
                    deletedGroupsSet.add(op.entityId)
                }
                "UPSERT_LIST" -> {
                    val l = db.listDao().getById(op.entityId) ?: continue
                    listsMap[l.id] = JSONObject()
                        .put("id", l.id)
                        .put("name", l.name)
                        .put("icon", l.icon)
                        .put("theme_gradient", l.themeGradient)
                        .put("updated_at", l.updatedAt)
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                }
                "DELETE_LIST" -> {
                    listsMap[op.entityId] = JSONObject()
                        .put("id", op.entityId)
                        .put("updated_at", payload.optLong("updated_at", now))
                        .put("deleted_at", payload.optLong("deleted_at", now))
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                }
                "SET_LIST_GROUP" -> {
                    val gid = if (payload.isNull("group_id")) JSONObject.NULL else payload.optString("group_id").takeIf { it.isNotBlank() } ?: JSONObject.NULL
                    groupAssignMap[op.entityId] = JSONObject()
                        .put("list_id", op.entityId)
                        .put("group_id", gid)
                }
                "UPSERT_TASK", "CREATE_TASK", "UPDATE_TASK", "TOGGLE_COMPLETE" -> {
                    val t = db.taskDao().getById(op.entityId) ?: continue
                    val obj = JSONObject()
                        .put("id", t.id)
                        .put("list_id", t.listId)
                        .put("title", t.title)
                        .put("note", t.note)
                        .put("is_completed", if (t.isCompleted) 1 else 0)
                        .put("is_important", if (t.isImportant) 1 else 0)
                        .put("my_day_date", t.myDayDate ?: JSONObject.NULL)
                        .put("due_date", t.dueDate ?: JSONObject.NULL)
                        .put("due_time", t.dueTime ?: JSONObject.NULL)
                        .put("duration_minutes", t.durationMinutes)
                        .put("recurrence_rule", t.recurrenceRule)
                        .put("updated_at", t.updatedAt)
                        .put("deleted_at", JSONObject.NULL)
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                    tasksMap[t.id] = obj
                }
                "DELETE_TASK" -> {
                    tasksMap[op.entityId] = JSONObject()
                        .put("id", op.entityId)
                        .put("updated_at", payload.optLong("updated_at", now))
                        .put("deleted_at", payload.optLong("deleted_at", now))
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                }
                "UPSERT_STEP" -> {
                    stepsMap[op.entityId] = JSONObject()
                        .put("id", op.entityId)
                        .put("task_id", payload.optString("task_id"))
                        .put("title", payload.optString("title"))
                        .put("is_completed", if (payload.optBoolean("is_completed", false) || payload.optInt("is_completed", 0) == 1) 1 else 0)
                        .put("sort_order", payload.optLong("sort_order", op.createdAt))
                        .put("updated_at", payload.optLong("updated_at", op.createdAt))
                        .put("deleted_at", JSONObject.NULL)
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                }
                "DELETE_STEP" -> {
                    stepsMap[op.entityId] = JSONObject()
                        .put("id", op.entityId)
                        .put("task_id", payload.optString("task_id"))
                        .put("updated_at", payload.optLong("updated_at", now))
                        .put("deleted_at", payload.optLong("deleted_at", now))
                        .apply { if (baseUpdated != null) put("base_updated_at", baseUpdated) }
                }
            }
        }

        if (groupsMap.isEmpty() && deletedGroupsSet.isEmpty() && listsMap.isEmpty() &&
            groupAssignMap.isEmpty() && tasksMap.isEmpty() && stepsMap.isEmpty()
        ) {
            return null
        }

        return JSONObject().apply {
            if (groupsMap.isNotEmpty()) put("groups", JSONArray(groupsMap.values))
            if (deletedGroupsSet.isNotEmpty()) put("deleted_group_ids", JSONArray(deletedGroupsSet.toList()))
            if (listsMap.isNotEmpty()) put("lists", JSONArray(listsMap.values))
            if (groupAssignMap.isNotEmpty()) put("group_assignments", JSONArray(groupAssignMap.values))
            if (tasksMap.isNotEmpty()) put("tasks", JSONArray(tasksMap.values))
            if (stepsMap.isNotEmpty()) put("steps", JSONArray(stepsMap.values))
        }
    }

    /**
     * Unified single-request sync:
     * 1) Sends all pending local changes + cursor to POST /api/v1/sync.
     * 2) Never clears tokens or local Room data on network errors or 401.
     * 3) Merges server deltas while preserving any edits made while the sync was in flight.
     */
    suspend fun syncAll(
        context: Context,
        serverUrl: String,
        token: String,
        today: String = LocalDate.now().toString(),
        minIntervalMs: Long = 0L,
        force: Boolean = false
    ): SyncOutcome {
        val appCtx = context.applicationContext
        if (token.isBlank()) return SyncOutcome.SKIPPED
        if (_authExpired.value && !force) return SyncOutcome.AUTH_EXPIRED

        if (!isNetworkAvailable(appCtx)) {
            _isOnline.value = false
            return SyncOutcome.OFFLINE
        }
        _isOnline.value = true

        val db = LocalDatabase.get(appCtx)
        return syncMutex.withLock {
            val prefs = ServerPrefs(appCtx)
            val ops = db.pendingOpDao().getAll()
            val now = System.currentTimeMillis()
            if (!force && minIntervalMs > 0L && ops.isEmpty() && now - lastSuccessSyncMs < minIntervalMs) {
                return@withLock SyncOutcome.SKIPPED
            }

            _isSyncing.value = true
            try {
                val maxOpId = ops.maxOfOrNull { it.id } ?: 0L
                val cursor = runCatching { prefs.syncCursor.first() }.getOrDefault(0L)
                val pushObj = buildPushPayload(db, ops)

                val body = JSONObject()
                    .put("cursor", cursor)
                    .put("tz_offset_minutes", -(TimeZone.getDefault().getOffset(now) / 60_000))
                if (pushObj != null) {
                    body.put("push", pushObj)
                }

                val res = CloudToDoApi.sync(serverUrl, token, body)

                // Sync succeeded: clear expired state & update server clock offset
                _authExpired.value = false
                val serverTime = res.optLong("serverTime", now)
                serverOffsetMs = serverTime - System.currentTimeMillis()
                val full = res.optBoolean("full", cursor <= 0L)

                // Check if new edits arrived while HTTP call was in flight
                val newOpsAfter = db.pendingOpDao().getAfter(maxOpId)
                val dirtyGroupIds = mutableSetOf<String>()
                val dirtyDeletedGroupIds = mutableSetOf<String>()
                val dirtyListIds = mutableSetOf<String>()
                val dirtyDeletedListIds = mutableSetOf<String>()
                val dirtyListAssignIds = mutableSetOf<String>()
                val dirtyTaskIds = mutableSetOf<String>()
                val dirtyDeletedTaskIds = mutableSetOf<String>()
                val dirtyStepIds = mutableSetOf<String>()
                val dirtyDeletedStepIds = mutableSetOf<String>()

                for (nop in newOpsAfter) {
                    when (nop.opType) {
                        "UPSERT_GROUP" -> dirtyGroupIds.add(nop.entityId)
                        "DELETE_GROUP" -> dirtyDeletedGroupIds.add(nop.entityId)
                        "UPSERT_LIST" -> dirtyListIds.add(nop.entityId)
                        "DELETE_LIST" -> dirtyDeletedListIds.add(nop.entityId)
                        "SET_LIST_GROUP" -> dirtyListAssignIds.add(nop.entityId)
                        "UPSERT_TASK", "CREATE_TASK", "UPDATE_TASK", "TOGGLE_COMPLETE" -> dirtyTaskIds.add(nop.entityId)
                        "DELETE_TASK" -> dirtyDeletedTaskIds.add(nop.entityId)
                        "UPSERT_STEP" -> dirtyStepIds.add(nop.entityId)
                        "DELETE_STEP" -> dirtyDeletedStepIds.add(nop.entityId)
                    }
                }

                val listsArr = res.optJSONArray("lists") ?: JSONArray()
                val groupsArr = res.optJSONArray("groups") ?: JSONArray()
                val tasksArr = res.optJSONArray("tasks") ?: JSONArray()
                val stepsArr = res.optJSONArray("steps") ?: JSONArray()

                db.withTransaction {
                    val prevGroups = db.listGroupDao().getAllSnapshot().associateBy { it.id }
                    val prevLists = db.listDao().getAllSnapshot().associateBy { it.id }
                    val prevTasks = db.taskDao().getAllSnapshot().associateBy { it.id }

                    // 1. Merge groups
                    val mergedGroups = LinkedHashMap<String, ListGroupEntity>()
                    for (i in 0 until groupsArr.length()) {
                        val o = groupsArr.getJSONObject(i)
                        val id = o.getString("id")
                        if (id in dirtyDeletedGroupIds) continue
                        mergedGroups[id] = ListGroupEntity(
                            id = id,
                            name = o.getString("name"),
                            isCollapsed = o.optInt("is_collapsed", 0) == 1,
                            sortOrder = o.optLong("sort_order", 0L),
                            updatedAt = o.optLong("updated_at", serverTime)
                        )
                    }
                    for (id in dirtyGroupIds) {
                        prevGroups[id]?.let { mergedGroups[id] = it }
                    }
                    db.listGroupDao().clearAll()
                    db.listGroupDao().upsertAll(mergedGroups.values.toList())

                    // 2. Merge lists
                    val mergedLists = LinkedHashMap<String, ListEntity>()
                    for (i in 0 until listsArr.length()) {
                        val o = listsArr.getJSONObject(i)
                        val id = o.getString("id")
                        if (id in dirtyDeletedListIds) continue
                        mergedLists[id] = ListEntity(
                            id = id,
                            name = o.getString("name"),
                            icon = o.optString("icon", "📋"),
                            themeGradient = o.optString("theme_gradient", "theme-aurora"),
                            isDefault = o.optInt("is_default", 0) == 1,
                            shareEnabled = o.optInt("share_enabled", 0) == 1,
                            shareCode = o.optString("share_code").takeIf { it.isNotBlank() && it != "null" },
                            memberCount = o.optInt("member_count", 1),
                            myRole = o.optString("my_role", "owner"),
                            groupId = o.optString("group_id").takeIf { it.isNotBlank() && it != "null" },
                            updatedAt = o.optLong("updated_at", serverTime)
                        )
                    }
                    for (id in dirtyListIds) {
                        prevLists[id]?.let { mergedLists[id] = it }
                    }
                    for (id in dirtyListAssignIds) {
                        val cur = mergedLists[id]
                        val localAssign = prevLists[id]
                        if (cur != null && localAssign != null) {
                            mergedLists[id] = cur.copy(groupId = localAssign.groupId)
                        }
                    }
                    db.listDao().clearAll()
                    db.listDao().upsertAll(mergedLists.values.toList())
                    val validListIds = mergedLists.keys

                    // 3. Parse incoming steps grouped by taskId
                    val incomingStepsByTask = HashMap<String, MutableList<StepRow>>()
                    for (i in 0 until stepsArr.length()) {
                        val o = stepsArr.getJSONObject(i)
                        val id = o.getString("id")
                        val taskId = o.getString("task_id")
                        val deleted = !o.isNull("deleted_at") && o.optLong("deleted_at", 0L) > 0L
                        incomingStepsByTask.getOrPut(taskId) { mutableListOf() }.add(
                            StepRow(
                                id = id,
                                taskId = taskId,
                                title = o.optString("title", ""),
                                isCompleted = o.optInt("is_completed", 0) == 1,
                                deleted = deleted,
                                sortOrder = o.optLong("sort_order", 0L)
                            )
                        )
                    }

                    // 4. Merge tasks
                    val mergedTasks = LinkedHashMap<String, TaskEntity>()
                    if (full) {
                        for (i in 0 until tasksArr.length()) {
                            val o = tasksArr.getJSONObject(i)
                            val id = o.getString("id")
                            val deleted = !o.isNull("deleted_at") && o.optLong("deleted_at", 0L) > 0L
                            if (deleted || id in dirtyDeletedTaskIds) continue
                            if (id in dirtyTaskIds) {
                                prevTasks[id]?.let { mergedTasks[id] = it }
                                continue
                            }
                            val sRows = incomingStepsByTask[id].orEmpty().filter { !it.deleted }.sortedBy { it.sortOrder }
                            val stepsList = sRows.map { TaskStepDto(it.id, it.title, it.isCompleted) }.toMutableList()
                            // Preserve any dirty local steps on this task
                            prevTasks[id]?.parseSteps()?.forEach { localSt ->
                                if (localSt.id in dirtyStepIds) {
                                    stepsList.removeAll { it.id == localSt.id }
                                    stepsList.add(localSt)
                                } else if (localSt.id in dirtyDeletedStepIds) {
                                    stepsList.removeAll { it.id == localSt.id }
                                }
                            }
                            mergedTasks[id] = parseTaskEntity(o, TaskEntity.encodeSteps(stepsList), serverTime)
                        }
                        // Preserve newly created mid-flight local tasks
                        for (id in dirtyTaskIds) {
                            if (id !in mergedTasks && id !in dirtyDeletedTaskIds) {
                                prevTasks[id]?.let { mergedTasks[id] = it }
                            }
                        }
                    } else {
                        mergedTasks.putAll(prevTasks)
                        for (i in 0 until tasksArr.length()) {
                            val o = tasksArr.getJSONObject(i)
                            val id = o.getString("id")
                            if (id in dirtyTaskIds || id in dirtyDeletedTaskIds) continue
                            val deleted = !o.isNull("deleted_at") && o.optLong("deleted_at", 0L) > 0L
                            if (deleted) {
                                mergedTasks.remove(id)
                            } else {
                                val existingStepsJson = mergedTasks[id]?.stepsJson ?: "[]"
                                mergedTasks[id] = parseTaskEntity(o, existingStepsJson, serverTime)
                            }
                        }
                        // Apply step deltas
                        for ((taskId, sRows) in incomingStepsByTask) {
                            val parent = mergedTasks[taskId] ?: continue
                            val currentSteps = parent.parseSteps().toMutableList()
                            for (sr in sRows.sortedBy { it.sortOrder }) {
                                if (sr.id in dirtyStepIds || sr.id in dirtyDeletedStepIds) continue
                                currentSteps.removeAll { it.id == sr.id }
                                if (!sr.deleted) {
                                    currentSteps.add(TaskStepDto(sr.id, sr.title, sr.isCompleted))
                                }
                            }
                            mergedTasks[taskId] = parent.copy(stepsJson = TaskEntity.encodeSteps(currentSteps))
                        }
                        // Drop deleted local tasks not yet re-applied
                        for (id in dirtyDeletedTaskIds) mergedTasks.remove(id)
                    }

                    // Remove non-dirty tasks whose list is no longer accessible
                    val finalTasks = mergedTasks.values.filter { t ->
                        t.listId in validListIds || t.id in dirtyTaskIds
                    }
                    db.taskDao().clearAll()
                    db.taskDao().upsertAll(finalTasks)

                    if (maxOpId > 0L) {
                        db.pendingOpDao().deleteUpTo(maxOpId)
                    }
                }

                prefs.saveSyncCursor(serverTime)

                // Reschedule local alarms from authoritative Room state
                val pendingTimed = db.taskDao().getPendingTimedTasks()
                pendingTimed.forEach { task ->
                    val ts = AlarmScheduler.computeLocalTriggerMillis(task.dueDate, task.dueTime)
                    if (ts != null) {
                        AlarmScheduler.scheduleTaskReminder(appCtx, task.id, task.title, ts)
                    } else {
                        AlarmScheduler.cancelReminder(appCtx, task.id)
                    }
                }

                lastSuccessSyncMs = System.currentTimeMillis()
                _lastSyncAtMs.value = lastSuccessSyncMs
                MyDayWidget.refreshAll(appCtx)

                if (newOpsAfter.isNotEmpty()) {
                    scheduleDebouncedSync(appCtx)
                }

                SyncOutcome.SUCCESS
            } catch (e: ApiHttpException) {
                if (e.statusCode == 401) {
                    // NEVER clear session, token, Room cache, or pending_ops on 401!
                    _authExpired.value = true
                    SyncOutcome.AUTH_EXPIRED
                } else {
                    SyncOutcome.ERROR
                }
            } catch (_: Exception) {
                if (!isNetworkAvailable(appCtx)) {
                    _isOnline.value = false
                    SyncOutcome.OFFLINE
                } else {
                    SyncOutcome.ERROR
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun parseTaskEntity(o: JSONObject, stepsJson: String, fallbackTs: Long): TaskEntity {
        return TaskEntity(
            id = o.getString("id"),
            listId = o.getString("list_id"),
            title = o.getString("title"),
            note = o.optString("note", ""),
            isCompleted = o.optInt("is_completed", 0) == 1,
            isImportant = o.optInt("is_important", 0) == 1,
            myDayDate = o.optString("my_day_date").takeIf { it.isNotBlank() && it != "null" },
            dueDate = o.optString("due_date").takeIf { it.isNotBlank() && it != "null" },
            dueTime = o.optString("due_time").takeIf { it.isNotBlank() && it != "null" },
            durationMinutes = o.optInt("duration_minutes", 60),
            reminderAt = o.optLong("reminder_at", 0L).takeIf { it > 0L },
            recurrenceRule = o.optString("recurrence_rule", "none"),
            creatorUsername = o.optString("creator_username", ""),
            stepsJson = stepsJson,
            updatedAt = o.optLong("updated_at", fallbackTs),
            syncStatus = "SYNCED"
        )
    }
}
