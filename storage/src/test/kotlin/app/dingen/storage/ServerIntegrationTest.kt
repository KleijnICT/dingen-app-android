package app.dingen.storage

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.dingen.core.Actions
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.MoveTarget
import app.dingen.core.Status
import app.dingen.core.Views
import app.dingen.core.Write
import app.dingen.core.jsonObjectOf
import app.dingen.core.string
import app.dingen.core.sync.ApiError
import app.dingen.core.sync.ApiResult
import app.dingen.core.sync.DingenApi
import app.dingen.core.sync.HttpRequest
import app.dingen.core.sync.HttpTransport
import app.dingen.core.sync.LoginResult
import app.dingen.core.sync.SyncEngine
import app.dingen.core.sync.SyncOutcome
import app.dingen.core.sync.UrlConnectionTransport
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * The sync client against a real Dingen server, with the SQLite replica.
 *
 * Opt-in: set DINGEN_TEST_SERVER (for example http://127.0.0.1:8181),
 * DINGEN_TEST_EMAIL and DINGEN_TEST_PASSWORD of an account on a server made
 * for testing. Never point this at a server with real data: the test writes.
 */
class ServerIntegrationTest {
    private val server = System.getenv("DINGEN_TEST_SERVER")
    private val email = System.getenv("DINGEN_TEST_EMAIL")
    private val password = System.getenv("DINGEN_TEST_PASSWORD")

    private val today = LocalDate.now().toString()
    private fun now() = Instant.now().toString()

    private class Device(val api: DingenApi, val engine: SyncEngine, val store: SqlReplicaStore)

    private fun device(transport: HttpTransport, version: String = "test"): Device {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlReplicaStore.Schema.create(driver)
        val store = SqlReplicaStore(driver)
        val api = DingenApi(transport)
        val signedIn = api.login(email, password)
        assertTrue("sign-in failed: $signedIn", signedIn is ApiResult.Ok && signedIn.value is LoginResult.SignedIn)
        return Device(api, SyncEngine(store, api, version), store)
    }

    private fun Device.act(block: Actions.() -> List<Write>) {
        engine.apply(Actions(engine.account(), today, now()).block())
    }

    private fun Device.create(type: String, vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>): String {
        val entity = Entities.new(type, now(), jsonObjectOf(*fields))
        engine.apply(listOf(Write.Create(type, entity)))
        return entity.string("id")!!
    }

    @Test
    fun `two devices converge through the server`() {
        assumeTrue("DINGEN_TEST_SERVER is not set", !server.isNullOrBlank() && !email.isNullOrBlank() && !password.isNullOrBlank())
        val transport = UrlConnectionTransport(server)

        // The server is a Dingen server that speaks protocol 4.
        val health = DingenApi(transport).health() as ApiResult.Ok
        assertEquals("Dingen", health.value.app)
        assertEquals(4, health.value.syncProtocol)

        // Without a session the sync endpoints answer 401.
        val anonymous = DingenApi(transport).pull(emptyMap()) as ApiResult.Failed
        assertEquals(401, (anonymous.error as ApiError.Http).status)
        // A wrong password is refused.
        val wrong = DingenApi(transport).login(email, "not the password") as ApiResult.Failed
        assertEquals("invalid_credentials", (wrong.error as ApiError.Http).code)

        val phone = device(transport)
        val tablet = device(transport)
        assertNotEquals(phone.engine.clientId, tablet.engine.clientId)
        assertEquals(email, (phone.api.me() as ApiResult.Ok).value.string("email"))

        // First sync: the personal space arrives.
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
        val personal = phone.engine.spaces().single { it.kind == "personal" }
        assertTrue(personal.canEdit)
        assertTrue(personal.id in phone.engine.cursor())

        // The phone makes an area, a project with a heading, a tag and tasks.
        val marker = "it-" + System.currentTimeMillis()
        val area = phone.create(EntityTypes.AREA, "title" to JsonPrimitive("Area $marker"))
        val project = phone.create(EntityTypes.PROJECT, "title" to JsonPrimitive("Project $marker"), "areaId" to JsonPrimitive(area))
        val heading = phone.create(EntityTypes.HEADING, "title" to JsonPrimitive("Later"), "projectId" to JsonPrimitive(project))
        val tag = phone.create(EntityTypes.TAG, "title" to JsonPrimitive("  Tag   $marker "))
        val task = phone.create(
            EntityTypes.TASK,
            "title" to JsonPrimitive("Task $marker"),
            "tagIds" to JsonArray(listOf(JsonPrimitive(tag))),
            "when" to jsonObjectOf("kind" to JsonPrimitive("date"), "date" to JsonPrimitive(today)),
        )
        val item = phone.create(EntityTypes.CHECKLIST_ITEM, "title" to JsonPrimitive("Step"), "taskId" to JsonPrimitive(task))
        phone.act { moveTask(task, MoveTarget.ToProject(project, heading)) }
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
        assertEquals(0, phone.engine.queueSize())
        // `placed` told the phone where everything landed.
        phone.store.transaction {
            for ((type, id) in listOf("area" to area, "project" to project, "heading" to heading, "tag" to tag, "task" to task, "checklistItem" to item)) {
                assertEquals("$type is placed", personal.id, record(type, id)!!.spaceId)
            }
        }

        // The tablet pulls and sees the same.
        assertEquals(SyncOutcome.Synced, tablet.engine.sync())
        val seen = tablet.engine.account()
        val tabletTask = seen.tasksById.getValue(task)
        assertEquals("Task $marker", tabletTask.title)
        assertEquals(project, tabletTask.projectId)
        assertEquals(heading, tabletTask.headingId)
        assertEquals("tag $marker", seen.tagsById.getValue(tag).title)
        assertTrue(Views.lists(seen, today).tasks.today.any { it.id == task })
        assertEquals(1, Views.containers(seen).checklistByTask.getValue(task).total)

        // Both edit different fields of the task while apart; both edits survive.
        phone.act { changeTask(task, jsonObjectOf("notes" to JsonPrimitive("from the phone"))) }
        tablet.act { changeTask(task, jsonObjectOf("duration" to JsonPrimitive(25))) }
        // Both edit the title; the later write wins everywhere.
        phone.act { changeTask(task, jsonObjectOf("title" to JsonPrimitive("Phone title $marker"))) }
        Thread.sleep(5)
        tablet.act { changeTask(task, jsonObjectOf("title" to JsonPrimitive("Tablet title $marker"))) }
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
        assertEquals(SyncOutcome.Synced, tablet.engine.sync())
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
        for (device in listOf(phone, tablet)) {
            val merged = device.engine.account().tasksById.getValue(task)
            assertEquals("Tablet title $marker", merged.title)
            assertEquals("from the phone", merged.notes)
            assertEquals(25, merged.duration)
        }
        assertEquals(
            phone.store.transaction { record("task", task) }!!.record,
            tablet.store.transaction { record("task", task) }!!.record,
        )

        // A lost answer: the push reaches the server, the answer does not.
        // The retry sends the same change and the server skips it.
        var dropNextPushAnswer = true
        val flaky = HttpTransport { request: HttpRequest ->
            val response = transport.send(request)
            if (dropNextPushAnswer && request.path == "/api/sync/push") {
                dropNextPushAnswer = false
                throw java.io.IOException("answer lost")
            }
            response
        }
        val flakyPhone = Device(DingenApi(flaky, phone.api.sessionToken), SyncEngine(phone.store, DingenApi(flaky, phone.api.sessionToken), "test"), phone.store)
        flakyPhone.act { toggleTask(task) }
        assertTrue(flakyPhone.engine.sync() is SyncOutcome.Offline)
        assertEquals(1, flakyPhone.engine.queueSize())
        assertEquals(SyncOutcome.Synced, flakyPhone.engine.sync())
        assertEquals(0, flakyPhone.engine.queueSize())
        assertEquals(SyncOutcome.Synced, tablet.engine.sync())
        assertEquals(Status.COMPLETED, tablet.engine.account().tasksById.getValue(task).status)
        assertTrue(Views.lists(tablet.engine.account(), today).tasks.logbook.any { it.id == task })

        // A change the server refuses leaves the queue; the next one is still sent.
        tablet.engine.apply(
            listOf(
                Write.Update(EntityTypes.TASK, task, jsonObjectOf("status" to JsonPrimitive("done"))),
                Write.Update(EntityTypes.TASK, task, jsonObjectOf("deadline" to JsonPrimitive(today))),
            ),
        )
        assertEquals(SyncOutcome.Synced, tablet.engine.sync())
        assertEquals(0, tablet.engine.queueSize())
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
        assertEquals(today, phone.engine.account().tasksById.getValue(task).deadline)

        // A new device takes the snapshot endpoint and ends up with the same live data.
        val fresh = device(transport)
        assertEquals(SyncOutcome.Synced, fresh.engine.syncFromSnapshot())
        assertEquals(phone.engine.cursor(), fresh.engine.cursor())
        val live = { d: Device -> d.engine.account().tasks.filter { !it.deleted }.map { it.data }.sortedBy { it.string("id") } }
        assertEquals(live(phone), live(fresh))

        // Deleting is a tombstone that reaches the other device.
        phone.act { deleteProject(project) + deleteArea(area) }
        phone.engine.apply(listOf(Write.Update(EntityTypes.TAG, tag, jsonObjectOf("deleted" to JsonPrimitive(true)))))
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
        assertEquals(SyncOutcome.Synced, tablet.engine.sync())
        val after = tablet.engine.account()
        assertTrue(after.tasksById.getValue(task).deleted)
        assertTrue(after.projectsById.getValue(project).deleted)
        assertTrue(after.areasById.getValue(area).deleted)
        assertNotNull(after.tagsById[tag])

        // An old protocol number is refused with 426; the engine stops until it is updated.
        val old = HttpTransport { request ->
            transport.send(request.copy(headers = request.headers + ("x-dingen-protocol" to "3")))
        }
        val outdated = SyncEngine(phone.store, DingenApi(old, phone.api.sessionToken), "old-build")
        assertTrue(outdated.sync() is SyncOutcome.ClientOutdated)
        assertTrue(outdated.isOutdated())

        // Signing out ends the session on the server: its token no longer
        // works and the next round asks to sign in again.
        val tabletToken = tablet.api.sessionToken
        assertEquals(ApiResult.Ok(Unit), tablet.api.logout())
        val signedOut = DingenApi(transport, tabletToken)
        assertEquals(401, ((signedOut.me() as ApiResult.Failed).error as ApiError.Http).status)
        assertEquals(SyncOutcome.SignedOut, SyncEngine(tablet.store, signedOut, "test").sync())
        // The phone's own session is not touched by that.
        assertEquals(SyncOutcome.Synced, phone.engine.sync())
    }
}
