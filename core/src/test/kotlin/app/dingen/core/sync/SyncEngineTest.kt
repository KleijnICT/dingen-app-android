package app.dingen.core.sync

import app.dingen.core.Change
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.Write
import app.dingen.core.array
import app.dingen.core.jsonObjectOf
import app.dingen.core.obj
import app.dingen.core.parseJson
import app.dingen.core.string
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.URLDecoder

/** The client algorithm of protocol.md section 8, against a scripted server. */
class SyncEngineTest {
    private val personal = "01M83XJ8801W82E44THBXM8WSS"
    private val shared = "01M83XJ978MX1TK4GVFPBPQJGQ"
    private val taskId = "01M83XJA6GPT2FAVXC6RP7S4X3"
    private val otherId = "01M83XJD4889FYE4A038EVRNFM"
    private val remoteTs = "001795428000000:00000:REMOTE"

    /** Answers requests from a script, in order, and remembers what was asked. */
    private class Script : HttpTransport {
        val requests = ArrayList<HttpRequest>()
        private val answers = ArrayDeque<(HttpRequest) -> HttpResponse>()

        /** [before] runs when the request arrives, before the answer goes back. */
        fun answer(status: Int, body: String, before: () -> Unit = {}) = apply {
            answers.addLast {
                before()
                HttpResponse(status, emptyMap(), body)
            }
        }
        fun fail() = apply { answers.addLast { throw IOException("unreachable") } }

        override fun send(request: HttpRequest): HttpResponse {
            requests += request
            val next = answers.removeFirstOrNull() ?: error("unexpected request: ${request.method} ${request.path}")
            return next(request)
        }

        fun done() = assertTrue("the script has unused answers", answers.isEmpty())
    }

    private var wall = 1_800_000_000_000L
    private val store = InMemoryReplicaStore()
    private val script = Script()

    private fun engine(version: String = "1") = SyncEngine(store, DingenApi(script, "token"), version) { wall }

    private fun taskData(id: String, title: String) =
        Entities.new(EntityTypes.TASK, "2026-11-23T10:00:00.000Z", jsonObjectOf("title" to JsonPrimitive(title)), id)

    private fun record(id: String, title: String, ts: String = remoteTs): String {
        val data = taskData(id, title)
        val fieldTs = JsonObject(data.filterKeys { it != "id" }.mapValues { JsonPrimitive(ts) })
        return """{"entityType":"task","id":"$id","data":$data,"fieldTs":$fieldTs}"""
    }

    private fun pull(spaces: String, cursor: String, removed: String = "[]", hasMore: Boolean = false) =
        """{"protocol":4,"spaces":[$spaces],"removed":$removed,"cursor":$cursor,"hasMore":$hasMore}"""

    private fun space(id: String, seq: Int, kind: String = "personal", extra: String = "\"changes\":[]") =
        """{"id":"$id","kind":"$kind","level":"manage","seq":$seq,$extra,"hasMore":false}"""

    private fun firstSync(engine: SyncEngine, vararg records: String) {
        script.answer(200, pull(space(personal, 10, extra = "\"changes\":[],\"entities\":[${records.joinToString(",")}]"), """{"$personal":10}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
    }

    private fun titles(engine: SyncEngine) = engine.account().tasks.map { it.title }.sorted()

    private fun rename(engine: SyncEngine, id: String, title: String): Change =
        engine.apply(listOf(Write.Update(EntityTypes.TASK, id, jsonObjectOf("title" to JsonPrimitive(title))))).single()

    @Test
    fun `owner from the pull is kept with the cursor, also for a new engine offline`() {
        val engine = engine()
        val mine = """{"id":"$personal","kind":"personal","level":"manage","owner":true,"seq":1,"changes":[],"entities":[],"hasMore":false}"""
        val theirs = """{"id":"$shared","kind":"shared","level":"manage","owner":false,"seq":1,"changes":[],"entities":[],"hasMore":false}"""
        script.answer(200, pull("$mine,$theirs", """{"$personal":1,"$shared":1}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        // A new engine on the same store, without a request: what a copy reads offline (standalone.md §7).
        val again = engine().spaces().associateBy { it.id }
        assertEquals(true, again.getValue(personal).owned)
        assertEquals(false, again.getValue(shared).owned)
    }

    @Test
    fun `without owner a space counts as owned when personal or managed`() {
        assertTrue(Space(personal, "personal", "edit").owned)
        assertTrue(Space(shared, "shared", "manage").owned)
        assertFalse(Space(shared, "shared", "edit").owned)
        assertFalse(Space(shared, "shared", "manage", owner = false).owned)
    }

    @Test
    fun `a first pull stores the snapshot, the cursor and the spaces`() {
        val engine = engine()
        val unknown = """{"entityType":"comment","id":"$otherId","data":{"id":"$otherId"},"fieldTs":{}}"""
        firstSync(engine, record(taskId, "Renew passport"), unknown)

        val request = script.requests.single()
        assertEquals("GET", request.method)
        assertEquals("/api/sync/pull?cursor={}", URLDecoder.decode(request.path, "UTF-8"))
        assertEquals("4", request.headers["x-dingen-protocol"])
        assertEquals("dingen_session=token", request.headers["cookie"])

        assertEquals(listOf("Renew passport"), titles(engine))
        assertEquals(mapOf(personal to 10L), engine.cursor())
        assertEquals(listOf(Space(personal, "personal", "manage")), engine.spaces())
        // An entity type this client does not know is ignored, not stored.
        assertEquals(1, store.transaction { records() }.size)
        assertNotNull(engine.lastSyncedAt())
    }

    @Test
    fun `a local edit is stored and queued, pushed once, and stamped after everything seen`() {
        val engine = engine()
        firstSync(engine, record(taskId, "Renew passport", ts = "00${wall + 60_000}:00007:REMOTE"))

        val change = rename(engine, taskId, "Renew passport and ID card")
        // The remote timestamp is ahead of this device's clock; the edit must still win.
        assertTrue(change.ts > "00${wall + 60_000}:00007:REMOTE")
        assertEquals(engine.clientId, change.clientId)
        assertTrue(change.ts.endsWith(":" + engine.clientId))
        assertEquals(listOf("Renew passport and ID card"), titles(engine))
        assertEquals(1, engine.queueSize())

        script.answer(200, """{"applied":1,"duplicates":0,"cursor":{"$personal":11}}""")
        script.answer(200, pull(space(personal, 11), """{"$personal":11}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())

        val push = parseJson(script.requests[1].body!!) as JsonObject
        assertEquals("/api/sync/push", script.requests[1].path)
        assertEquals(change.toJson(), push.array("changes")!!.single())
        assertEquals(JsonPrimitive(10), push.obj("cursor")!![personal])
        assertEquals(0, engine.queueSize())
        // The pull that follows starts from the cursor the push answered.
        assertTrue(URLDecoder.decode(script.requests[2].path, "UTF-8").endsWith("""{"$personal":11}"""))
        script.done()
    }

    @Test
    fun `a lost answer keeps the queue and the retry reuses the change id`() {
        val engine = engine()
        firstSync(engine, record(taskId, "Renew passport"))
        val change = rename(engine, taskId, "Renamed")

        script.fail()
        assertTrue(engine.sync() is SyncOutcome.Offline)
        assertEquals(1, engine.queueSize())

        script.answer(200, """{"applied":0,"duplicates":1,"cursor":{}}""")
        script.answer(200, pull(space(personal, 10), """{"$personal":10}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        val resent = (parseJson(script.requests.last { it.method == "POST" }.body!!) as JsonObject).array("changes")!!.single() as JsonObject
        assertEquals(change.id, resent.string("id"))
        assertEquals(0, engine.queueSize())
    }

    @Test
    fun `refused changes leave the queue and the rest is still pushed`() {
        val engine = engine()
        firstSync(engine, record(taskId, "One"), record(otherId, "Two"))
        val bad = rename(engine, taskId, "Bad")
        val good = rename(engine, otherId, "Good")

        script.answer(400, """{"error":"invalid_changes","problems":[{"changeId":"${bad.id}","issues":["title: nope"]}]}""")
        script.answer(200, """{"applied":1,"duplicates":0,"cursor":{}}""")
        script.answer(200, pull(space(personal, 10), """{"$personal":10}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        val second = (parseJson(script.requests[2].body!!) as JsonObject).array("changes")!!
        assertEquals(listOf(good.id), second.map { (it as JsonObject).string("id") })
        assertEquals(0, engine.queueSize())
        script.done()
    }

    @Test
    fun `invalid changes that name nothing in the batch do not loop`() {
        val engine = engine()
        firstSync(engine, record(taskId, "One"))
        rename(engine, taskId, "Bad")
        script.answer(400, """{"error":"invalid_changes","problems":[]}""")
        assertEquals(SyncOutcome.Refused(400, "invalid_changes"), engine.sync())
        assertEquals(1, engine.queueSize())
        script.done()
    }

    @Test
    fun `no access keeps the queue and stops the round`() {
        val engine = engine()
        firstSync(engine, record(taskId, "One"))
        rename(engine, taskId, "Mine")
        script.answer(403, """{"error":"space_access","message":"read only"}""")
        assertEquals(SyncOutcome.Refused(403, "space_access"), engine.sync())
        assertEquals(1, engine.queueSize())
        script.done()
    }

    @Test
    fun `a 401 stops the round and keeps queue and replica`() {
        val engine = engine()
        firstSync(engine, record(taskId, "One"))
        rename(engine, taskId, "Mine")
        script.answer(401, """{"error":"unauthorized"}""")
        assertEquals(SyncOutcome.SignedOut, engine.sync())
        assertEquals(1, engine.queueSize())
        assertEquals(listOf("Mine"), titles(engine))
    }

    @Test
    fun `a 426 stops syncing until the app is updated`() {
        val engine = engine("1")
        script.answer(426, """{"error":"client_outdated","protocol":5,"minProtocol":5,"message":"Update the app."}""")
        assertEquals(SyncOutcome.ClientOutdated("Update the app."), engine.sync())
        assertTrue(engine.isOutdated())
        // No request goes out any more, also not after a restart of the same build.
        assertEquals(SyncOutcome.ClientOutdated(null), engine.sync())
        assertEquals(SyncOutcome.ClientOutdated(null), engine("1").sync())
        assertEquals(1, script.requests.size)

        val updated = engine("2")
        assertFalse(updated.isOutdated())
        script.answer(200, pull(space(personal, 1), """{"$personal":1}"""))
        assertEquals(SyncOutcome.Synced, updated.sync())
    }

    @Test
    fun `a server error keeps everything for later`() {
        val engine = engine()
        script.answer(500, """{"error":"internal"}""")
        assertTrue(engine.sync() is SyncOutcome.Offline)
        assertNull(engine.lastSyncedAt())
    }

    @Test
    fun `changes apply last writer wins and never move a record`() {
        val engine = engine()
        firstSync(engine, record(taskId, "Old title"))
        val newer = "001795428300000:00000:OTHER"
        val older = "001795427000000:00000:OTHER"
        val changes = """
            {"id":"01M83XJJZRXEM76TP6F71MPEFH","entityType":"task","entityId":"$taskId","fields":{"title":"Stale","notes":"kept"},"ts":"$older","clientId":"OTHER"},
            {"id":"01M83XJJZRXEM76TP6F71MPEFJ","entityType":"task","entityId":"$taskId","fields":{"status":"completed"},"ts":"$newer","clientId":"server"},
            {"id":"01M83XJJZRXEM76TP6F71MPEFK","entityType":"reaction","entityId":"$otherId","fields":{"emoji":"x"},"ts":"$newer","clientId":"OTHER"}
        """
        // The change arrives in the entry of another space; the record stays where it is.
        script.answer(
            200,
            pull(space(personal, 10) + "," + space(shared, 20, "shared", "\"changes\":[$changes]"), """{"$personal":10,"$shared":20}"""),
        )
        assertEquals(SyncOutcome.Synced, engine.sync())
        val task = engine.account().tasks.single()
        assertEquals("Old title", task.title)
        assertEquals("completed", task.data.string("status"))
        assertEquals(personal, store.transaction { record("task", taskId) }!!.spaceId)
        // The cursor moves past the change of the unknown type too.
        assertEquals(mapOf(personal to 10L, shared to 20L), engine.cursor())
        assertEquals(1, store.transaction { records() }.size)
    }

    @Test
    fun `a change for an entity never received whole stays hidden`() {
        val engine = engine()
        val change = """{"id":"01M83XJJZRXEM76TP6F71MPEFH","entityType":"task","entityId":"$taskId","fields":{"title":"Half"},"ts":"$remoteTs","clientId":"OTHER"}"""
        script.answer(200, pull(space(personal, 5, extra = "\"changes\":[$change],\"entities\":[]"), """{"$personal":5}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        assertEquals(1, store.transaction { records() }.size)
        assertTrue(engine.account().tasks.isEmpty())
    }

    @Test
    fun `a resync drops the space, keeps records with unsent changes and re-applies them`() {
        val engine = engine()
        firstSync(engine, record(taskId, "Edited here"), record(otherId, "Gone on the server"))

        // Edits made while the pull is under way are still in the queue
        // when the answer brings the space whole.
        val resync = pull(
            space(personal, 99, extra = "\"changes\":[],\"resync\":true,\"entities\":[${record(taskId, "Server title")}]"),
            """{"$personal":99}""",
        )
        script.answer(200, resync) {
            rename(engine, taskId, "My unsent title")
            val made = Entities.new(EntityTypes.TASK, "2026-11-23T10:00:00.000Z", jsonObjectOf("title" to JsonPrimitive("Made offline")))
            engine.apply(listOf(Write.Create(EntityTypes.TASK, made)))
        }
        assertEquals(SyncOutcome.Synced, engine.sync())

        // The record that only the old replica had is gone; the new task
        // stays because it has a queued change; the queued rename lies on
        // top of the fresh record.
        assertEquals(listOf("Made offline", "My unsent title"), titles(engine))
        val task = store.transaction { record("task", taskId) }!!
        assertEquals(remoteTs, task.record.fieldTs.string("notes"))
        assertEquals(2, engine.queueSize())
        assertEquals(mapOf(personal to 99L), engine.cursor())
        script.done()
    }

    @Test
    fun `a snapshot sync replaces the replica and continues from its cursor`() {
        val engine = engine()
        firstSync(engine, record(taskId, "Old title"), record(otherId, "Gone on the server"))

        val spaced = record(taskId, "Server title").dropLast(1) + ""","spaceId":"$personal"}"""
        script.answer(
            200,
            """{"protocol":4,"entities":[$spaced],"spaces":[{"id":"$personal","kind":"personal","level":"manage"}],"cursor":{"$personal":50}}""",
        )
        script.answer(200, pull(space(personal, 50), """{"$personal":50}"""))
        assertEquals(SyncOutcome.Synced, engine.syncFromSnapshot())
        assertEquals("/api/sync/snapshot", script.requests[1].path)
        assertEquals(listOf("Server title"), titles(engine))
        assertEquals(personal, store.transaction { record("task", taskId) }!!.spaceId)
        assertEquals(mapOf(personal to 50L), engine.cursor())
        script.done()
    }

    @Test
    fun `spaces the user left are dropped, arrivals are put and departures removed`() {
        val engine = engine()
        script.answer(
            200,
            pull(
                space(personal, 10, extra = "\"changes\":[],\"entities\":[${record(taskId, "Mine")}]") + "," +
                    space(shared, 20, "shared", "\"changes\":[],\"entities\":[${record(otherId, "Ours")}]"),
                """{"$personal":10,"$shared":20}""",
            ),
        )
        assertEquals(SyncOutcome.Synced, engine.sync())
        assertEquals(listOf("Mine", "Ours"), titles(engine))

        // The task moves to the shared space and the other one leaves sight.
        val arrived = record(taskId, "Mine, moved")
        script.answer(
            200,
            pull(
                space(personal, 11) + "," +
                    space(shared, 21, "shared", "\"changes\":[],\"arrived\":[$arrived],\"left\":[{\"entityType\":\"task\",\"id\":\"$otherId\"}]"),
                """{"$personal":11,"$shared":21}""",
            ),
        )
        assertEquals(SyncOutcome.Synced, engine.sync())
        assertEquals(listOf("Mine, moved"), titles(engine))
        assertEquals(shared, store.transaction { record("task", taskId) }!!.spaceId)

        // No longer a member of the shared space: its data goes.
        script.answer(200, pull(space(personal, 11), """{"$personal":11}""", removed = """["$shared"]"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        assertTrue(titles(engine).isEmpty())
        assertEquals(mapOf(personal to 11L), engine.cursor())
    }

    @Test
    fun `a pull continues while the server has more`() {
        val engine = engine()
        script.answer(200, pull(space(personal, 5, extra = "\"changes\":[],\"entities\":[${record(taskId, "One")}]"), """{"$personal":5}""", hasMore = true))
        script.answer(200, pull(space(personal, 9), """{"$personal":9}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        assertEquals(2, script.requests.size)
        assertTrue(URLDecoder.decode(script.requests[1].path, "UTF-8").endsWith("""{"$personal":5}"""))
        assertEquals(mapOf(personal to 9L), engine.cursor())
    }

    @Test
    fun `placed sets the space of a new record and the push cursor is merged`() {
        val engine = engine()
        firstSync(engine)
        val task = taskData(taskId, "New")
        engine.apply(listOf(Write.Create(EntityTypes.TASK, task)))
        assertNull(store.transaction { record("task", taskId) }!!.spaceId)

        script.answer(
            200,
            """{"applied":1,"duplicates":0,"cursor":{"$personal":4},"placed":[{"entityType":"task","id":"$taskId","spaceId":"$shared"},{"entityType":"tag","id":"$otherId","spaceId":"$shared"}]}""",
        )
        script.answer(200, pull(space(personal, 10), """{"$personal":10}"""))
        assertEquals(SyncOutcome.Synced, engine.sync())
        assertEquals(shared, store.transaction { record("task", taskId) }!!.spaceId)
        // The create carried the whole entity, without `id` in the fields.
        val sent = ((parseJson(script.requests[1].body!!) as JsonObject).array("changes")!!.single() as JsonObject).obj("fields")!!
        assertEquals(task.keys - "id", sent.keys)
        // The lower cursor of the push answer did not move the local one back.
        assertTrue(URLDecoder.decode(script.requests[2].path, "UTF-8").endsWith("""{"$personal":10}"""))
    }

    @Test
    fun `tag titles are normalized before they are written`() {
        val engine = engine()
        val tag = Entities.new(EntityTypes.TAG, "2026-11-23T10:00:00.000Z", jsonObjectOf("title" to JsonPrimitive("x")), otherId)
        engine.apply(listOf(Write.Create(EntityTypes.TAG, tag)))
        val change = engine.apply(listOf(Write.Update(EntityTypes.TAG, otherId, jsonObjectOf("title" to JsonPrimitive("  Deep   WORK ")))))
        assertEquals("deep work", change.single().fields.string("title"))
        assertEquals("deep work", engine.account().tags.single().title)
    }

    @Test
    fun `the client id and the queue survive a restart`() {
        val first = engine()
        firstSync(first, record(taskId, "One"))
        val change = rename(first, taskId, "Two")
        val second = engine()
        assertEquals(first.clientId, second.clientId)
        assertEquals(1, second.queueSize())
        // The clock of the new engine is past everything in the replica.
        assertTrue(rename(second, taskId, "Three").ts > change.ts)
    }

    @Test
    fun `the session cookie is read from the answer`() {
        val response = HttpResponse(
            200,
            mapOf("set-cookie" to listOf("other=1; Path=/", "dingen_session=abc-DEF_123; Path=/; HttpOnly; SameSite=Lax")),
            "",
        )
        assertEquals("abc-DEF_123", DingenApi.sessionCookie(response))
        assertNull(DingenApi.sessionCookie(HttpResponse(200, emptyMap(), "")))
        // Signing out clears the cookie with an empty value.
        assertNull(DingenApi.sessionCookie(HttpResponse(200, mapOf("set-cookie" to listOf("dingen_session=; Max-Age=0")), "")))
    }

    @Test
    fun `signing in with a second step`() {
        val transport = Script()
            .answer(200, """{"twoStep":true,"challenge":"abc"}""")
            .answer(401, """{"error":"invalid_code"}""")
        val api = DingenApi(transport)
        assertEquals(ApiResult.Ok(LoginResult.TwoStep("abc")), api.login("ada@example.com", "correct horse battery"))
        val wrong = api.loginTwoStep("abc", "000000") as ApiResult.Failed
        assertEquals("invalid_code", (wrong.error as ApiError.Http).code)
        assertNull(api.sessionToken)
        assertEquals("""{"challenge":"abc","code":"000000"}""", transport.requests[1].body)
        assertEquals("/api/auth/login/two-step", transport.requests[1].path)
    }

    @Test
    fun editsGoIntoTheReplicaAndTheQueueTogether() {
        val engine = engine()
        val edits = app.dingen.core.Edits(engine.account(), "2026-11-26", "2026-11-26T10:00:00.000Z")
        val project = edits.newProject("Plan", null)
        val task = edits.newListTask("Step", projectId = project.id, areaId = null)
        engine.apply(listOf(project, task))
        val account = engine.account()
        assertEquals(listOf("Step"), account.tasks.map { it.title })
        assertEquals(project.id, account.tasks.single().projectId)
        assertEquals(2, engine.queueSize())
        // What the server receives must pass its own check of the records.
        for (stored in store.transaction { records() }) {
            assertTrue(app.dingen.core.Entities.isValid(stored.record.entityType, stored.record.data, strict = true))
        }
        val actions = app.dingen.core.Actions(account, "2026-11-26", "2026-11-26T10:05:00.000Z")
        engine.apply(actions.toggleTask(task.id))
        assertEquals(app.dingen.core.Status.COMPLETED, engine.account().tasks.single().status)
        assertEquals(3, engine.queueSize())
    }
}
