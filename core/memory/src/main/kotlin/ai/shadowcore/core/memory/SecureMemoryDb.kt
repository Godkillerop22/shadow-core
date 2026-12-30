package ai.shadowcore.core.memory

import android.content.Context
import android.util.Base64
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.json.JSONArray
import org.json.JSONObject

/** One fact the user explicitly asked the assistant to remember. */
@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey val id: String,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface MemoryFactDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(fact: MemoryFactEntity)

    @Query("SELECT * FROM memory_facts ORDER BY updatedAt DESC")
    suspend fun all(): List<MemoryFactEntity>

    @Query("SELECT * FROM memory_facts WHERE text LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    suspend fun search(query: String): List<MemoryFactEntity>

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM memory_facts")
    suspend fun clear()
}

/**
 * SQLCipher-encrypted store for remembered facts. The passphrase is a
 * random 32-byte key generated on first use and kept in
 * EncryptedSharedPreferences — never inside the database file itself.
 */
@Database(entities = [MemoryFactEntity::class], version = 1, exportSchema = false)
abstract class SecureMemoryDb : RoomDatabase() {

    abstract fun factDao(): MemoryFactDao

    companion object {
        private const val DB_NAME = "shadow_memory_encrypted.db"
        private const val KEY_DB_PASSPHRASE = "memory_db_passphrase"

        @Volatile
        private var instance: SecureMemoryDb? = null

        fun get(context: Context): SecureMemoryDb = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

        private fun build(context: Context): SecureMemoryDb {
            System.loadLibrary("sqlcipher")
            val prefs = SecurePrefs.get(context)
            val keyB64 = prefs.getString(KEY_DB_PASSPHRASE, null) ?: newKey().also {
                prefs.edit().putString(KEY_DB_PASSPHRASE, it).apply()
            }
            val passphrase = Base64.decode(keyB64, Base64.NO_WRAP)
            return Room.databaseBuilder(context, SecureMemoryDb::class.java, DB_NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
        }

        private fun newKey(): String {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }
}

/** High-level API over the encrypted fact store, plus JSON export. */
class MemoryRepository(context: Context) {

    private val dao = SecureMemoryDb.get(context).factDao()

    suspend fun remember(text: String): MemoryFactEntity {
        val now = System.currentTimeMillis()
        val fact = MemoryFactEntity(
            id = UUID.randomUUID().toString(),
            text = text.trim(),
            createdAt = now,
            updatedAt = now,
        )
        dao.upsert(fact)
        return fact
    }

    suspend fun all(): List<MemoryFactEntity> = withContext(Dispatchers.IO) { dao.all() }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    suspend fun clear() = withContext(Dispatchers.IO) { dao.clear() }

    /** Exports the facts as JSON for backup (local file or Drive upload). */
    suspend fun exportJson(): ByteArray = withContext(Dispatchers.IO) {
        val array = JSONArray()
        dao.all().forEach { fact ->
            array.put(JSONObject().put("text", fact.text).put("createdAt", fact.createdAt))
        }
        JSONObject().put("exportedAt", System.currentTimeMillis()).put("facts", array)
            .toString(2).toByteArray(Charsets.UTF_8)
    }
}
