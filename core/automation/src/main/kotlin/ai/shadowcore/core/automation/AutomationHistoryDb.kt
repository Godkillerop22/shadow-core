package ai.shadowcore.core.automation

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** One completed (or declined) automated action, for the review screen. */
@Entity(tableName = "automation_history")
data class AutomationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val actionType: String,     // TAP / TYPE / SCROLL / OPEN_APP / NOTIFY_REPLY / BACK
    val target: String,         // matched text, coordinates or package name
    val packageName: String,
    val riskCategory: String,   // SAFE / SEND / PAY / DELETE
    val status: String,         // EXECUTED / DECLINED / FAILED
)

@Dao
interface AutomationHistoryDao {
    @Insert
    suspend fun insert(entry: AutomationHistoryEntity): Long

    @Query("SELECT * FROM automation_history ORDER BY timestamp DESC LIMIT :limit")
    fun recent(limit: Int = 300): Flow<List<AutomationHistoryEntity>>

    @Query("DELETE FROM automation_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM automation_history")
    suspend fun clear()
}

@Database(entities = [AutomationHistoryEntity::class], version = 1, exportSchema = false)
abstract class AutomationDb : RoomDatabase() {

    abstract fun historyDao(): AutomationHistoryDao

    companion object {
        @Volatile
        private var instance: AutomationDb? = null

        fun get(context: Context): AutomationDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AutomationDb::class.java,
                "automation_history.db",
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}
