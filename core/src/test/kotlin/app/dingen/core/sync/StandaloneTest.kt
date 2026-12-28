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
    private fun engine(local: String? = space) = SyncEngine(store, DingenApi(noServer, null), "1.0.0-rc.5", localSpaceId = local) { wall }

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
        val file = Backup.exportFile(engine.storedRecords(), listOf(Backup.Space(space, "personal")), "1.0.0-rc.5", now)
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
            assertTrue("title" in t.obj("fieldTs")!!)
        }
        assertEquals("dingen-export-2026-12-28.json", Backup.fileName(today))
    }

    @Test
    fun anImportedFileIsMergedAndALaterEditWins() {
        val engine = engine()
        val create = Edits(engine.account(), today, now).newInboxTask("Mine")
        engine.apply(listOf(create))
        val file = Backup.exportFile(engine.storedRecords(), listOf(Backup.Space(space, "personal")), "x", now)
        // The same file again changes nothing.
        val again = engine.importFile(file) as Backup.ImportResult.Ok
        assertEquals(1, again.total.unchanged)
        // A file from far in the future: a later local edit still wins, as the clock moved past it.
        val future = "009999999999999:00000:FUTURE"
        val task = file.obj("entities")!!.array(EntityTypes.TASK)!!.single().jsonObject
        val ts = JsonObject(task.obj("fieldTs")!!.mapValues { JsonPrimitive(future) })
        val data = JsonObject(task.obj("data")!! + ("title" to JsonPrimitive("Theirs")))
        val newerTask = JsonObject(task + ("data" to data) + ("fieldTs" to ts))
        val entities = JsonObject(file.obj("entities")!! + (EntityTypes.TASK to kotlinx.serialization.json.JsonArray(listOf(newerTask))))
        val newer = JsonObject(file + ("entities" to entities))
        val result = engine.importFile(newer) as Backup.ImportResult.Ok
        assertEquals(1, result.total.updated)
        engine.apply(listOf(app.dingen.core.Write.Update(EntityTypes.TASK, create.id, JsonObject(mapOf("title" to JsonPrimitive("Mine again"))))))
        assertEquals("Mine again", engine.storedRecords().single().record.data.string("title"))
    }

    @Test
    fun newIdsOnlyInTheLinkFileTheSameOnARetry() {
        val engine = engine()
        val keep = Edits(engine.account(), today, now).newInboxTask("Keep").also { engine.apply(listOf(it)) }
        val gone = Edits(engine.account(), today, now).newInboxTask("Gone").also { engine.apply(listOf(it)) }
        engine.apply(Actions(engine.account(), today, now).deleteTask(gone.id))
        val ids = HashMap<String, String>()
        var n = 0
        val newId = { "0000000000000000000000NEW" + (++n) }
        val first = Backup.reIdForLink(engine.storedRecords(), ids, newId)
        assertEquals(1, first.size)
        assertEquals("Keep", first.single().record.data.string("title"))
        assertEquals(ids["task:${keep.id}"], first.single().record.id)
        // The replica keeps its own ids and its tombstone.
        assertEquals(setOf(keep.id, gone.id), engine.storedRecords().map { it.record.id }.toSet())
        // A retry with the same map names the same entity; a newer record gets an id of its own.
        val later = Edits(engine.account(), today, now).newInboxTask("Later").also { engine.apply(listOf(it)) }
        val second = Backup.reIdForLink(engine.storedRecords(), ids, newId)
        assertEquals(first.single().record.id, second.first { it.record.data.string("title") == "Keep" }.record.id)
        assertEquals(ids["task:${later.id}"], second.first { it.record.data.string("title") == "Later" }.record.id)
        assertEquals(2, ids.size)
        assertTrue(engine.hasLiveData())
    }

    @Test
    fun aRecordDeletedSinceAnEarlierAttemptGoesAsATombstoneUnderItsNewId() {
        val engine = engine()
        val project = Edits(engine.account(), today, now).newProject("Garden", null).also { engine.apply(listOf(it)) }
        val task = Edits(engine.account(), today, now).newInboxTask("Mow").also { engine.apply(listOf(it)) }
        engine.apply(Edits(engine.account(), today, now).change(EntityTypes.TASK, task.id, JsonObject(mapOf("projectId" to JsonPrimitive(project.id)))))
        val ids = HashMap<String, String>()
        var n = 0
        val newId = { "0000000000000000000000NEW" + (++n) }
        Backup.reIdForLink(engine.storedRecords(), ids, newId)
        val newProject = ids.getValue("project:${project.id}")
        val newTask = ids.getValue("task:${task.id}")
        // The project, with its task, is deleted locally after that attempt;
        // a record made since and deleted again was never sent and stays out.
        val never = Edits(engine.account(), today, now).newInboxTask("Never").also { engine.apply(listOf(it)) }
        engine.apply(Actions(engine.account(), today, now).deleteTask(never.id))
        engine.apply(Actions(engine.account(), today, now).deleteProject(project.id))
        val again = Backup.reIdForLink(engine.storedRecords(), ids, newId)
        assertEquals(2, again.size)
        val tombstone = again.single { it.record.entityType == EntityTypes.PROJECT }
        assertEquals(newProject, tombstone.record.id)
        assertEquals(newProject, tombstone.record.data.string("id"))
        assertEquals("true", (tombstone.record.data["deleted"] as JsonPrimitive).content)
        val taskTombstone = again.single { it.record.entityType == EntityTypes.TASK }
        assertEquals(newTask, taskTombstone.record.id)
        assertEquals(newProject, taskTombstone.record.data.string("projectId"))
        // §6: the file names every id of the map, not the local ids.
        val named = Backup.idsInLinkFile(engine.storedRecords(), ids, withTombstones = true)
        assertTrue("project:$newProject" in named && "task:$newTask" in named)
        assertFalse("task:${task.id}" in named)
        // Without a map: the live local ids, and the tombstones only when asked.
        assertFalse("project:${project.id}" in Backup.idsInLinkFile(engine.storedRecords(), null, withTombstones = false))
        assertTrue("project:${project.id}" in Backup.idsInLinkFile(engine.storedRecords(), null, withTombstones = true))
    }
}
