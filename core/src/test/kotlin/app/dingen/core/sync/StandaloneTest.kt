package app.dingen.core.sync

import app.dingen.core.Actions
import app.dingen.core.Backup
import app.dingen.core.Edits
import app.dingen.core.EntityTypes
import app.dingen.core.array
import app.dingen.core.obj
import app.dingen.core.string
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A replica without a server (standalone.md §2): local edits, no queue, no network. */
class StandaloneTest {
    private val space = "01M8BRCEGFPRFWE6C9JPDJGEM6"
    private val today = "2026-12-28"
    private val now = "2026-12-28T10:00:00.000Z"
    private var wall = 1_800_000_000_000L

    /** Any request is a failure: stand-alone never talks to a server. */
    private val noServer = object : HttpTransport {
        override fun send(request: HttpRequest): HttpResponse = error("stand-alone sent ${request.method} ${request.path}")
    }

    private val store = InMemoryReplicaStore()
    private fun engine(local: String? = space) = SyncEngine(store, DingenApi(noServer, null), "1.0.0-rc.5", { wall }, localSpaceId = local)

    @Test
    fun anEditIsAppliedWithItsTimestampsInTheLocalSpaceAndNotQueued() {
        val engine = engine()
        val create = Edits(engine.account(), today, now).newInboxTask("Buy milk")
        engine.apply(listOf(create))
        val stored = engine.storedRecords().single()
        assertEquals(space, stored.spaceId)
        assertEquals("Buy milk", stored.record.data.string("title"))
        assertNotNull(stored.record.fieldTs["title"])
        assertEquals(0, store.transaction { queueSize() })
        // No spaceId field in the entity itself.
        assertFalse("spaceId" in stored.record.data)
    }

    @Test
    fun syncDoesNothing() {
        val engine = engine()
        engine.apply(listOf(Edits(engine.account(), today, now).newInboxTask("A")))
        assertEquals(SyncOutcome.Synced, engine.sync())
    }

    @Test
    fun aDeletedTaskStaysAsATombstone() {
        val engine = engine()
        val create = Edits(engine.account(), today, now).newInboxTask("Gone")
        engine.apply(listOf(create))
        wall += 1000
        engine.apply(Actions(engine.account(), today, now).deleteTask(create.id))
        val stored = engine.storedRecords().single()
        assertEquals(JsonPrimitive(true), stored.record.data["deleted"])
    }

    @Test
    fun aReplicaWithAServerStillQueues() {
        val engine = engine(local = null)
        engine.apply(listOf(Edits(engine.account(), today, now).newInboxTask("Synced")))
        assertEquals(1, store.transaction { queueSize() })
        assertFalse(engine.standalone)
    }

    @Test
    fun theExportFileIsFormatThreeWithLiveRecordsSortedPerTypeInOneSpace() {
        val engine = engine()
        val ids = (1..3).map {
            wall += 1000
            Edits(engine.account(), today, now).newInboxTask("T$it").also { c -> engine.apply(listOf(c)) }.id
        }
        wall += 1000
        engine.apply(Actions(engine.account(), today, now).deleteTask(ids[1]))
        val file = Backup.exportFile(engine.storedRecords(), space, "1.0.0-rc.5", now)
        assertEquals("dingen-export", file.string("format"))
        assertEquals(JsonPrimitive(3), file["version"])
        assertEquals("1.0.0-rc.5", file.string("appVersion"))
        assertEquals(listOf(JsonObject(mapOf("id" to JsonPrimitive(space), "kind" to JsonPrimitive("personal")))), file.array("spaces"))
        val entities = file.obj("entities")!!
        assertEquals(Backup.TYPES, entities.keys.toList())
        val tasks = entities.array(EntityTypes.TASK)!!.map { it.jsonObject }
        assertEquals(listOf(ids[0], ids[2]).sorted(), tasks.map { it.string("id") })
        for (t in tasks) {
            assertEquals(space, t.string("spaceId"))
            assertEquals(t.string("id"), t.obj("data")!!.string("id"))
            assertFalse("id" in t.obj("fieldTs")!!)
            assertTrue("title" in t.obj("fieldTs")!!)
        }
        assertEquals("dingen-export-2026-12-28.json", Backup.fileName(today))
    }
}
