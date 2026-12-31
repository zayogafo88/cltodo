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

@Dao
interface ListDao {
    @Query("SELECT * FROM lists ORDER BY isDefault DESC, name ASC")
    fun observeLists(): Flow<List<ListEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ListEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ListEntity>)

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM lists")
    suspend fun clearAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, isImportant DESC, dueDate ASC, dueTime ASC, updatedAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE myDayDate = :today AND isCompleted = 0 ORDER BY isImportant DESC, dueTime ASC LIMIT 5")
    suspend fun getMyDaySnapshot(today: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND dueDate IS NOT NULL AND dueTime IS NOT NULL")
    suspend fun getPendingTimedTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAll()
}

@Database(entities = [ListEntity::class, TaskEntity::class], version = 3, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun listDao(): ListDao
    abstract fun taskDao(): TaskDao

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
