package com.cloudtodo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AuthResult(val token: String, val userId: String, val username: String)
data class ListMemberDto(val id: String, val username: String, val role: String)
data class ShareStateDto(val shareEnabled: Boolean, val shareCode: String?)

class ApiHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

object CloudToDoApi {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun normalize(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    private fun executeJson(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val obj = if (raw.isNotBlank()) runCatching { JSONObject(raw) }.getOrDefault(JSONObject()) else JSONObject()
            if (!resp.isSuccessful) {
                throw ApiHttpException(resp.code, obj.optString("error", "请求失败 (${resp.code})"))
            }
            return obj
        }
    }

    suspend fun sync(baseUrl: String, token: String, payload: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/sync")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            executeJson(req)
        }

    suspend fun health(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("${normalize(baseUrl)}/api/v1/health").get().build()
            executeJson(req).optBoolean("ok", false)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun login(baseUrl: String, username: String, password: String): AuthResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("username", username.trim())
                .put("password", password)
                .put("deviceName", "Android")
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/auth/login")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val res = executeJson(req)
            val u = res.getJSONObject("user")
            AuthResult(res.getString("token"), u.getString("id"), u.getString("username"))
        }

    suspend fun register(baseUrl: String, username: String, password: String, inviteCode: String): AuthResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("username", username.trim())
                .put("password", password)
                .put("inviteCode", inviteCode.trim().uppercase())
                .put("deviceName", "Android")
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/auth/register")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val res = executeJson(req)
            val u = res.getJSONObject("user")
            AuthResult(res.getString("token"), u.getString("id"), u.getString("username"))
        }

    suspend fun fetchLists(baseUrl: String, token: String): List<ListEntity> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            val arr = executeJson(req).optJSONArray("lists") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ListEntity(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            icon = o.optString("icon", "📋"),
                            themeGradient = o.optString("theme_gradient", "theme-aurora"),
                            isDefault = o.optInt("is_default", 0) == 1,
                            shareEnabled = o.optInt("share_enabled", 0) == 1,
                            shareCode = o.optString("share_code").takeIf { it.isNotBlank() && it != "null" },
                            memberCount = o.optInt("member_count", 1),
                            myRole = o.optString("my_role", "owner"),
                            groupId = o.optString("group_id").takeIf { it.isNotBlank() && it != "null" },
                            updatedAt = o.optLong("updated_at", System.currentTimeMillis())
                        )
                    )
                }
            }
        }

    suspend fun fetchTasks(baseUrl: String, token: String, today: String): List<TaskEntity> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks?today=$today")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            val arr = executeJson(req).optJSONArray("tasks") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                    add(
                        TaskEntity(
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
                            stepsJson = stepsArr.toString(),
                            updatedAt = o.optLong("updated_at", System.currentTimeMillis()),
                            syncStatus = "SYNCED"
                        )
                    )
                }
            }
        }

    suspend fun createTask(baseUrl: String, token: String, task: TaskEntity): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("id", task.id)
                .put("list_id", task.listId)
                .put("title", task.title)
                .put("note", task.note)
                .put("is_important", task.isImportant)
                .put("my_day_date", task.myDayDate ?: JSONObject.NULL)
                .put("due_date", task.dueDate ?: JSONObject.NULL)
                .put("due_time", task.dueTime ?: JSONObject.NULL)
                .put("duration_minutes", task.durationMinutes)
                .put("recurrence_rule", task.recurrenceRule)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeJson(req)
        }

    suspend fun toggleComplete(baseUrl: String, token: String, taskId: String, completed: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("completed", completed)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks/$taskId/complete")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val res = executeJson(req)
            !res.isNull("nextTask")
        }

    suspend fun updateTask(baseUrl: String, token: String, task: TaskEntity): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("list_id", task.listId)
                .put("title", task.title)
                .put("note", task.note)
                .put("is_important", task.isImportant)
                .put("my_day_date", task.myDayDate ?: JSONObject.NULL)
                .put("due_date", task.dueDate ?: JSONObject.NULL)
                .put("due_time", task.dueTime ?: JSONObject.NULL)
                .put("duration_minutes", task.durationMinutes)
                .put("recurrence_rule", task.recurrenceRule)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks/${task.id}")
                .header("Authorization", "Bearer $token")
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeJson(req)
        }

    suspend fun deleteTask(baseUrl: String, token: String, taskId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks/$taskId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }

    suspend fun addStep(baseUrl: String, token: String, taskId: String, title: String): TaskStepDto =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("title", title.trim())
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks/$taskId/steps")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val s = executeJson(req).getJSONObject("step")
            TaskStepDto(s.getString("id"), s.getString("title"), s.optInt("is_completed", 0) == 1)
        }

    suspend fun toggleStep(baseUrl: String, token: String, stepId: String, completed: Boolean): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("is_completed", completed)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks/steps/$stepId")
                .header("Authorization", "Bearer $token")
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeJson(req)
        }

    suspend fun deleteStep(baseUrl: String, token: String, stepId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/tasks/steps/$stepId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }

    suspend fun createList(baseUrl: String, token: String, name: String, icon: String = "📋", theme: String = "theme-aurora"): ListEntity =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("name", name.trim())
                .put("icon", icon)
                .put("theme_gradient", theme)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val o = executeJson(req).getJSONObject("list")
            ListEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                icon = o.optString("icon", icon),
                themeGradient = o.optString("theme_gradient", theme),
                isDefault = o.optInt("is_default", 0) == 1,
                shareEnabled = o.optInt("share_enabled", 0) == 1,
                shareCode = o.optString("share_code").takeIf { it.isNotBlank() && it != "null" },
                memberCount = o.optInt("member_count", 1),
                myRole = o.optString("my_role", "owner"),
                groupId = o.optString("group_id").takeIf { it.isNotBlank() && it != "null" },
                updatedAt = o.optLong("updated_at", System.currentTimeMillis())
            )
        }

    suspend fun updateList(baseUrl: String, token: String, listId: String, name: String? = null, icon: String? = null, theme: String? = null): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
            if (name != null) body.put("name", name.trim())
            if (icon != null) body.put("icon", icon)
            if (theme != null) body.put("theme_gradient", theme)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/$listId")
                .header("Authorization", "Bearer $token")
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeJson(req)
        }

    suspend fun deleteList(baseUrl: String, token: String, listId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/$listId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }

    suspend fun enableOrResetShare(baseUrl: String, token: String, listId: String): ShareStateDto =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/$listId/share")
                .header("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonType))
                .build()
            val res = executeJson(req)
            ShareStateDto(res.optBoolean("shareEnabled", true), res.optString("shareCode").takeIf { it.isNotBlank() })
        }

    suspend fun disableShare(baseUrl: String, token: String, listId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/$listId/share")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }

    suspend fun fetchMembers(baseUrl: String, token: String, listId: String): List<ListMemberDto> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/$listId/members")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            val arr = executeJson(req).optJSONArray("members") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(ListMemberDto(o.getString("id"), o.getString("username"), o.getString("role")))
                }
            }
        }

    suspend fun removeMember(baseUrl: String, token: String, listId: String, userId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/$listId/members/$userId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }

    suspend fun joinSharedList(baseUrl: String, token: String, code: String): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("code", code.trim().uppercase())
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/lists/join")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeJson(req).getJSONObject("list").getString("name")
        }

    // --- List Groups ---

    suspend fun fetchGroups(baseUrl: String, token: String): List<ListGroupEntity> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/groups")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            val arr = executeJson(req).optJSONArray("groups") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ListGroupEntity(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            isCollapsed = o.optInt("is_collapsed", 0) == 1,
                            sortOrder = o.optLong("sort_order", 0L),
                            updatedAt = o.optLong("updated_at", System.currentTimeMillis())
                        )
                    )
                }
            }
        }

    suspend fun createGroup(baseUrl: String, token: String, name: String): ListGroupEntity =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("name", name.trim())
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/groups")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            val o = executeJson(req).getJSONObject("group")
            ListGroupEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                isCollapsed = o.optInt("is_collapsed", 0) == 1,
                sortOrder = o.optLong("sort_order", 0L),
                updatedAt = o.optLong("updated_at", System.currentTimeMillis())
            )
        }

    suspend fun updateGroup(
        baseUrl: String,
        token: String,
        groupId: String,
        name: String? = null,
        isCollapsed: Boolean? = null
    ): Unit = withContext(Dispatchers.IO) {
        val body = JSONObject()
        if (name != null) body.put("name", name.trim())
        if (isCollapsed != null) body.put("is_collapsed", isCollapsed)
        val req = Request.Builder()
            .url("${normalize(baseUrl)}/api/v1/groups/$groupId")
            .header("Authorization", "Bearer $token")
            .patch(body.toString().toRequestBody(jsonType))
            .build()
        executeJson(req)
    }

    suspend fun deleteGroup(baseUrl: String, token: String, groupId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/groups/$groupId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }

    suspend fun addListToGroup(baseUrl: String, token: String, groupId: String, listId: String): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("list_id", listId)
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/groups/$groupId/lists")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeJson(req)
        }

    suspend fun removeListFromGroup(baseUrl: String, token: String, groupId: String, listId: String): Unit =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${normalize(baseUrl)}/api/v1/groups/$groupId/lists/$listId")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
            executeJson(req)
        }
}
