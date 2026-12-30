package ai.shadowcore.core.memory

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One remembered fact about the user or the world. */
data class MemoryEntry(
    val id: String,
    val text: String,
    val createdAt: Long,
)

/** Read and write access to Shadow Core's long-term memory. */
interface MemoryStore {
    suspend fun put(entry: MemoryEntry)

    /** Returns up to [limit] entries whose text matches [query], newest first. */
    suspend fun recall(query: String, limit: Int = 5): List<MemoryEntry>

    suspend fun clear()
}

/** First implementation: keeps everything in RAM; persistent stores plug in later. */
class InMemoryMemoryStore : MemoryStore {

    private val mutex = Mutex()
    private val entries = mutableMapOf<String, MemoryEntry>()

    override suspend fun put(entry: MemoryEntry) {
        mutex.withLock { entries[entry.id] = entry }
    }

    override suspend fun recall(query: String, limit: Int): List<MemoryEntry> =
        mutex.withLock {
            entries.values
                .filter { it.text.contains(query, ignoreCase = true) }
                .sortedByDescending { it.createdAt }
                .take(limit)
        }

    override suspend fun clear() {
        mutex.withLock { entries.clear() }
    }
}
