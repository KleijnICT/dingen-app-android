package app.dingen.storage

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.dingen.core.Change
import app.dingen.core.Record
import app.dingen.core.jsonObjectOf
import app.dingen.core.sync.StoredRecord
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class SqlReplicaStoreTest {
    private fun memoryStore(): SqlReplicaStore {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlReplicaStore.Schema.create(driver)
        return SqlReplicaStore(driver)
    }

    private fun task(id: String, title: String) = Record(
        "task",
        id,
        // A field this client does not know must survive storage.
        jsonObjectOf("id" to JsonPrimitive(id), "title" to JsonPrimitive(title), "fromTheFuture" to jsonObjectOf("x" to JsonPrimitive(1))),
        jsonObjectOf("title" to JsonPrimitive("001795428000000:00000:A")),
    )

    private fun change(id: String, entityId: String) =
        Change(id, "task", entityId, jsonObjectOf("title" to JsonPrimitive("t")), "001795428000000:00000:A", "A")

    @Test
    fun `records keep their data, timestamps and space`() {
        val store = memoryStore()
        store.transaction {
            putRecord(StoredRecord(task("T1", "One"), null))
            putRecord(StoredRecord(task("T2", "Two"), "space"))
        }
        store.transaction {
            assertEquals(StoredRecord(task("T1", "One"), null), record("task", "T1"))
            assertEquals("space", record("task", "T2")!!.spaceId)
            assertEquals(2, records().size)
            putRecord(StoredRecord(task("T1", "Renamed"), "space"))
            removeRecord("task", "T2")
        }
        store.transaction {
            assertEquals(listOf(StoredRecord(task("T1", "Renamed"), "space")), records())
            assertNull(record("task", "T2"))
            assertNull(record("project", "T1"))
        }
    }

    @Test
    fun `the queue keeps the order the changes were made in`() {
        val store = memoryStore()
        store.transaction {
            enqueue(change("C3", "T1"))
            enqueue(change("C1", "T2"))
            enqueue(change("C2", "T1"))
        }
        store.transaction {
            assertEquals(listOf("C3", "C1", "C2"), queue().map { it.id })
            assertEquals(listOf("C3", "C1"), queue(2).map { it.id })
            assertEquals(3, queueSize())
            assertEquals(change("C1", "T2"), queue()[1])
            removeQueued(listOf("C3", "C2", "unknown"))
        }
        store.transaction {
            assertEquals(listOf("C1"), queue().map { it.id })
            enqueue(change("C4", "T1"))
            assertEquals(listOf("C1", "C4"), queue().map { it.id })
        }
    }

    @Test
    fun `meta values can be set, replaced and cleared`() {
        val store = memoryStore()
        store.transaction {
            assertNull(meta("cursor"))
            setMeta("cursor", "{}")
            setMeta("cursor", """{"s":1}""")
        }
        assertEquals("""{"s":1}""", store.transaction { meta("cursor") })
        store.transaction { setMeta("cursor", null) }
        assertNull(store.transaction { meta("cursor") })
    }

    @Test
    fun `a failed transaction stores nothing`() {
        val store = memoryStore()
        try {
            store.transaction {
                putRecord(StoredRecord(task("T1", "One"), null))
                enqueue(change("C1", "T1"))
                setMeta("cursor", "{}")
                error("crash")
            }
            fail("the transaction should have thrown")
        } catch (e: IllegalStateException) {
            assertEquals("crash", e.message)
        }
        store.transaction {
            assertTrue(records().isEmpty())
            assertEquals(0, queueSize())
            assertNull(meta("cursor"))
        }
    }

    @Test
    fun `the replica survives closing and opening the file`() {
        val file = File.createTempFile("replica", ".db").also { it.delete() }
        try {
            val url = "jdbc:sqlite:${file.absolutePath}"
            JdbcSqliteDriver(url).use { driver ->
                SqlReplicaStore.Schema.create(driver)
                SqlReplicaStore(driver).transaction {
                    putRecord(StoredRecord(task("T1", "One"), "space"))
                    enqueue(change("C1", "T1"))
                    setMeta("clientId", "ABCDEFGH")
                }
            }
            JdbcSqliteDriver(url).use { driver ->
                SqlReplicaStore(driver).transaction {
                    assertEquals(listOf(StoredRecord(task("T1", "One"), "space")), records())
                    assertEquals(listOf(change("C1", "T1")), queue())
                    assertEquals("ABCDEFGH", meta("clientId"))
                }
            }
        } finally {
            file.delete()
        }
    }
}
