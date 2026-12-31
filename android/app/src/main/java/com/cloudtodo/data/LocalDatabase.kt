package com.cloudtodo.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

data class TaskStepDto(
    val id: String,
    val title: String,
    val isCompleted: Boolean
)

@Entity(tableName = "lists")
data class ListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String = "📋",
    val themeGradient: String = "theme-aurora",
    val isDefault: Boolean = false,
    val shareEnabled: Boolean = false,
    val shareCode: String? = null,
    val memberCount: Int = 1,
    val myRole: String = "owner",
    val groupId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "list_groups")
data class ListGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isCollapsed: Boolean = false,
    val sortOrder: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val listId: String,
    val title: String,
    val note: String = "",
    val isCompleted: Boolean = false,
    val isImportant: Boolean = false,
    val myDayDate: String? = null,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val durationMinutes: Int = 60,
    val reminderAt: Long? = null,
    val recurrenceRule: String = "none",
    val creatorUsername: String = "",
    val stepsJson: String = "[]",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "SYNCED"
) {
    fun parseSteps(): List<TaskStepDto> {
        return try {
            val arr = JSONArray(stepsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TaskStepDto(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            isCompleted = o.optInt("is_completed", 0) == 1 || o.optBoolean("isCompleted", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun encodeSteps(steps: List<TaskStepDto>): String {
            val arr = JSONArray()
            for (s in steps) {
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("title", s.title)
                        .put("is_completed", if (s.isCompleted) 1 else 0)
                )
            }
            return arr.toString()
        }
    }
}

/**
 * Offline mutation queue so edits made without network are replayed BEFORE cloud pull,
 * guaranteeing cloud sync never overwrites unsynced local work.
 */
@Entity(tableName = "pending_ops")
data class PendingOpEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val opType: String, // "CREATE_TASK" | "UPDATE_TASK" | "TOGGLE_COMPLETE" | "DELETE_TASK"
    val entityId: String,
    val payloadJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface ListDao {
    @Query("SELECT * FROM lists ORDER BY isDefault DESC, name ASC")
    fun observeLists(): Flow<List<ListEntity>>

    @Query("SELECT * FROM lists ORDER BY isDefault DESC, name ASC")
    suspend fun getAllSnapshot(): List<ListEntity>

    @Query("SELECT * FROM lists WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ListEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ListEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ListEntity>)

    @Query("UPDATE lists SET groupId = :groupId WHERE id = :listId")
    suspend fun setGroupId(listId: String, groupId: String?)

    @Query("UPDATE lists SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroupId(groupId: String)

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM lists")
    suspend fun clearAll()
}

@Dao
interface ListGroupDao {
    @Query("SELECT * FROM list_groups ORDER BY sortOrder ASC, updatedAt ASC")
    fun observeGroups(): Flow<List<ListGroupEntity>>

    @Query("SELECT * FROM list_groups ORDER BY sortOrder ASC, updatedAt ASC")
    suspend fun getAllSnapshot(): List<ListGroupEntity>

    @Query("SELECT * FROM list_groups WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ListGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(group: ListGroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ListGroupEntity>)

    @Query("DELETE FROM list_groups WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM list_groups")
    suspend fun clearAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, isImportant DESC, dueDate ASC, dueTime ASC, updatedAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, isImportant DESC, dueDate ASC, dueTime ASC, updatedAt DESC")
    suspend fun getAllSnapshot(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE myDayDate = :today AND isCompleted = 0 ORDER BY isImportant DESC, dueTime ASC, updatedAt DESC LIMIT 15")
    suspend fun getMyDaySnapshot(today: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isImportant = 1 AND isCompleted = 0 ORDER BY dueDate ASC, dueTime ASC, updatedAt DESC LIMIT 15")
    suspend fun getImportantSnapshot(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE (dueDate IS NOT NULL OR recurrenceRule != 'none') AND isCompleted = 0 ORDER BY dueDate ASC, dueTime ASC, updatedAt DESC LIMIT 15")
    suspend fun getPlannedSnapshot(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE listId = :listId AND isCompleted = 0 ORDER BY isImportant DESC, dueDate ASC, dueTime ASC, updatedAt DESC LIMIT 15")
    suspend fun getListSnapshot(listId: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY isImportant DESC, dueDate ASC, dueTime ASC, updatedAt DESC LIMIT 15")
    suspend fun getAllPendingSnapshot(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND dueDate IS NOT NULL AND dueTime IS NOT NULL")
    suspend fun getPendingTimedTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tasks WHERE listId = :listId")
    suspend fun deleteByListId(listId: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAll()
}

@Dao
interface PendingOpDao {
    @Query("SELECT * FROM pending_ops ORDER BY id ASC")
    suspend fun getAll(): List<PendingOpEntity>

    @Query("SELECT * FROM pending_ops WHERE id > :afterId ORDER BY id ASC")
    suspend fun getAfter(afterId: Long): List<PendingOpEntity>

    @Query("SELECT COUNT(*) FROM pending_ops")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(op: PendingOpEntity)

    @Query("DELETE FROM pending_ops WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pending_ops WHERE id <= :maxId")
    suspend fun deleteUpTo(maxId: Long)

    @Query("DELETE FROM pending_ops WHERE opType = :opType AND entityId = :entityId")
    suspend fun deleteMatching(opType: String, entityId: String)

    @Query("DELETE FROM pending_ops WHERE entityId = :entityId")
    suspend fun deleteForEntity(entityId: String)

    @Query("DELETE FROM pending_ops")
    suspend fun clearAll()
}

@Database(
    entities = [ListEntity::class, ListGroupEntity::class, TaskEntity::class, PendingOpEntity::class],
    version = 5,
    exportSchema = false
)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun listDao(): ListDao
    abstract fun listGroupDao(): ListGroupDao
    abstract fun taskDao(): TaskDao
    abstract fun pendingOpDao(): PendingOpDao

    companion object {
        @Volatile private var instance: LocalDatabase? = null
        fun get(context: Context): LocalDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalDatabase::class.java,
                    "cloudtodo_offline.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
