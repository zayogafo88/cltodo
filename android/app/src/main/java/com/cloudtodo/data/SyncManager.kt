package com.cloudtodo.data

import android.content.Context
import androidx.room.withTransaction
import com.cloudtodo.notification.AlarmScheduler
import com.cloudtodo.widget.MyDayWidget
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDate

object SyncManager {
    private val syncMutex = Mutex()
    @Volatile
    var lastSuccessSyncMs: Long = 0L
        private set

    suspend fun enqueueOp(
        db: LocalDatabase,
        opType: String,
        entityId: String,
        payload: JSONObject = JSONObject()
    ) {
        db.pendingOpDao().insert(
            PendingOpEntity(
                opType = opType,
                entityId = entityId,
                payloadJson = payload.toString()
            )
        )
    }

    /**
     * Replay offline mutations to Cloudflare D1 before pulling remote state.
     * Returns true if all pending operations were flushed (or none existed).
     */
    private suspend fun drainPendingOps(
        db: LocalDatabase,
        serverUrl: String,
        token: String
    ): Boolean {
        val ops = db.pendingOpDao().getAll()
        if (ops.isEmpty()) return true
        for (op in ops) {
            try {
                when (op.opType) {
                    "CREATE_TASK" -> {
                        val local = db.taskDao().getById(op.entityId)
                        if (local != null) {
                            CloudToDoApi.createTask(serverUrl, token, local)
                        }
                    }
                    "UPDATE_TASK" -> {
                        val local = db.taskDao().getById(op.entityId)
                        if (local != null) {
                            CloudToDoApi.updateTask(serverUrl, token, local)
                        }
                    }
                    "TOGGLE_COMPLETE" -> {
                        val completed = runCatching { JSONObject(op.payloadJson).optBoolean("completed", true) }
                            .getOrDefault(true)
                        CloudToDoApi.toggleComplete(serverUrl, token, op.entityId, completed)
                    }
                    "DELETE_TASK" -> {
                        CloudToDoApi.deleteTask(serverUrl, token, op.entityId)
                    }
                }
                db.pendingOpDao().deleteById(op.id)
            } catch (_: Exception) {
                return false
            }
        }
        return true
    }

    /**
     * Full safe sync:
     * 1) Flush any offline pending mutations first.
     * 2) Pull fresh lists & tasks from Cloudflare Workers.
     * 3) Reschedule local alarms & refresh home screen widgets.
     */
    suspend fun syncAll(
        context: Context,
        serverUrl: String,
        token: String,
        today: String = LocalDate.now().toString(),
        minIntervalMs: Long = 0L
    ): Boolean {
        if (token.isBlank()) return false
        val now = System.currentTimeMillis()
        if (minIntervalMs > 0L && now - lastSuccessSyncMs < minIntervalMs) {
            return false
        }
        return syncMutex.withLock {
            val recheck = System.currentTimeMillis()
            if (minIntervalMs > 0L && recheck - lastSuccessSyncMs < minIntervalMs) {
                return@withLock false
            }
            val db = LocalDatabase.get(context)
            try {
                val flushed = drainPendingOps(db, serverUrl, token)
                if (!flushed) return@withLock false

                val remoteLists = CloudToDoApi.fetchLists(serverUrl, token)
                val remoteGroups = runCatching { CloudToDoApi.fetchGroups(serverUrl, token) }.getOrNull()
                val remoteTasks = CloudToDoApi.fetchTasks(serverUrl, token, today)
                db.withTransaction {
                    db.listDao().clearAll()
                    db.listDao().upsertAll(remoteLists)
                    if (remoteGroups != null) {
                        db.listGroupDao().clearAll()
                        db.listGroupDao().upsertAll(remoteGroups)
                    }
                    db.taskDao().clearAll()
                    db.taskDao().upsertAll(remoteTasks)
                }

                remoteTasks.forEach { task ->
                    if (task.isCompleted) {
                        AlarmScheduler.cancelReminder(context, task.id)
                    } else {
                        val ts = AlarmScheduler.computeLocalTriggerMillis(task.dueDate, task.dueTime)
                        if (ts != null) {
                            AlarmScheduler.scheduleTaskReminder(context, task.id, task.title, ts)
                        } else {
                            AlarmScheduler.cancelReminder(context, task.id)
                        }
                    }
                }
                lastSuccessSyncMs = System.currentTimeMillis()
                MyDayWidget.refreshAll(context)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
