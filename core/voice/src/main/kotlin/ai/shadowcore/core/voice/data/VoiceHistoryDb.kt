package ai.shadowcore.core.voice.data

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

/** One turn of a live voice session, kept on-device for quick recall. */
@Entity(tableName = "voice_turns")
data class VoiceTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String,
    val text: String,
    val createdAt: Long,
)

@Dao
interface VoiceTurnDao {
    @Insert
    suspend fun insert(turn: VoiceTurnEntity): Long

    @Query("SELECT * FROM voice_turns ORDER BY createdAt DESC LIMIT :limit")
    fun recent(limit: Int = 100): Flow<List<VoiceTurnEntity>>

    @Query("DELETE FROM voice_turns WHERE sessionId = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM voice_turns")
    suspend fun clear()
}

@Database(entities = [VoiceTurnEntity::class], version = 1, exportSchema = false)
abstract class VoiceHistoryDb : RoomDatabase() {

    abstract fun turnDao(): VoiceTurnDao

    companion object {
        @Volatile
        private var instance: VoiceHistoryDb? = null

        fun get(context: Context): VoiceHistoryDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                VoiceHistoryDb::class.java,
                "voice_history.db",
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}
