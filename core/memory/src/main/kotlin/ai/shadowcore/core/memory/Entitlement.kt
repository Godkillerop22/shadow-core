package ai.shadowcore.core.memory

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
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shadow Core's own local licensing layer, stored in a plain Room table.
 *
 * It only ever gates features the author built into Shadow Core — never
 * anything belonging to a third-party tool the user installs separately
 * (CLIs, Termux packages, external services). Everything stays on the
 * device: trial start, unlock flag and unlock codes are validated locally
 * with an original checksum algorithm.
 */
const val TRIAL_DAYS = 14L

@Entity(tableName = "entitlement")
data class EntitlementEntity(
    @PrimaryKey val id: Int = 1,
    val trialStartedAt: Long,
    val unlocked: Boolean = false,
    val unlockedAt: Long? = null,
)

@Dao
interface EntitlementDao {
    @Query("SELECT * FROM entitlement WHERE id = 1")
    suspend fun get(): EntitlementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: EntitlementEntity)
}

@Database(entities = [EntitlementEntity::class], version = 1, exportSchema = false)
abstract class EntitlementDb : RoomDatabase() {

    abstract fun dao(): EntitlementDao

    companion object {
        @Volatile
        private var instance: EntitlementDb? = null

        fun get(context: Context): EntitlementDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, EntitlementDb::class.java, "entitlement.db")
                .build()
                .also { instance = it }
        }
    }
}

class EntitlementRepository(context: Context) {

    enum class Feature(val displayName: String) {
        VOICE_LIVE("Live voice sessions"),
        AGENT_TOOLS("Builder agent tools"),
        CONNECTORS("Connectors"),
        MEMORY_EXPORT("Memory export & backup"),
    }

    data class State(
        val allowed: Boolean,
        val trialDaysLeft: Long,
        val unlocked: Boolean,
        val message: String,
    )

    private val dao = EntitlementDb.get(context).dao()

    private suspend fun entity(): EntitlementEntity = withContext(Dispatchers.IO) {
        dao.get() ?: EntitlementEntity(trialStartedAt = System.currentTimeMillis())
            .also { dao.put(it) }
    }

    suspend fun state(feature: Feature): State = withContext(Dispatchers.IO) {
        val current = entity()
        if (current.unlocked) {
            return@withContext State(allowed = true, trialDaysLeft = Long.MAX_VALUE, unlocked = true, message = "Unlocked — thank you!")
        }
        val elapsedDays = (System.currentTimeMillis() - current.trialStartedAt) / (24 * 60 * 60 * 1000L)
        val daysLeft = (TRIAL_DAYS - elapsedDays).coerceAtLeast(0)
        if (daysLeft > 0) {
            State(allowed = true, trialDaysLeft = daysLeft, unlocked = false, message = "Trial: $daysLeft of $TRIAL_DAYS days left")
        } else {
            State(allowed = false, trialDaysLeft = 0, unlocked = false, message = "Trial ended — unlock to keep using ${feature.displayName}")
        }
    }

    /** Unlocks the app with a locally-validated code (see [isValidUnlockCode]). */
    suspend fun unlock(code: String): Boolean = withContext(Dispatchers.IO) {
        val normalized = code.trim().uppercase().replace(" ", "").replace("-", "")
        if (!isValidUnlockCode(normalized)) return@withContext false
        val current = entity()
        dao.put(current.copy(unlocked = true, unlockedAt = System.currentTimeMillis()))
        true
    }

    /**
     * Original Shadow Core checksum: 16 characters from an unambiguous
     * alphabet; the last character is a weighted sum of the first fifteen.
     * Format-free and offline — no server, no third-party licence check.
     */
    fun isValidUnlockCode(code: String): Boolean {
        if (code.length != 16) return false
        var sum = 0
        code.dropLast(1).forEachIndexed { index, char ->
            val value = ALPHABET.indexOf(char)
            if (value < 0) return false
            sum += value * ((index % 4) + 1)
        }
        return code.last() == ALPHABET[sum % ALPHABET.length]
    }

    /** Generates a valid code locally — handy while testing the unlock flow. */
    fun generateCode(): String {
        val rng = Random(System.nanoTime())
        val base = buildString {
            repeat(15) { append(ALPHABET[rng.nextInt(ALPHABET.length)]) }
        }
        val sum = base.mapIndexed { index, char -> ALPHABET.indexOf(char) * ((index % 4) + 1) }.sum()
        return base + ALPHABET[sum % ALPHABET.length]
    }

    private companion object {
        const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}
