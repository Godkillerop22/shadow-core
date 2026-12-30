package ai.shadowcore.core.memory

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class InMemoryMemoryStoreTest {

    @Test
    fun storesAndRecallsMatchingEntries() = runBlocking {
        val store = InMemoryMemoryStore()
        store.put(MemoryEntry(id = "1", text = "user prefers dark themes", createdAt = 100))
        store.put(MemoryEntry(id = "2", text = "wake word is Shadow", createdAt = 200))

        val hits = store.recall("dark")

        assertEquals(listOf("1"), hits.map { it.id })
    }

    @Test
    fun recallRespectsLimitAndSortsNewestFirst() = runBlocking {
        val store = InMemoryMemoryStore()
        repeat(10) { index ->
            store.put(MemoryEntry(id = "$index", text = "note $index", createdAt = index.toLong()))
        }

        val hits = store.recall("note", limit = 3)

        assertEquals(listOf("9", "8", "7"), hits.map { it.id })
    }
}
