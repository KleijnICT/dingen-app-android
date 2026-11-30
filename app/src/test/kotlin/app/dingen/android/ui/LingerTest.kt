package app.dingen.android.ui

import app.dingen.core.Task
import app.dingen.core.jsonObjectOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class LingerTest {
    private fun task(id: String, status: String = "open", completedAt: String? = null) = Task(
        jsonObjectOf(
            "id" to JsonPrimitive(id),
            "status" to JsonPrimitive(status),
            "completedAt" to (completedAt?.let { JsonPrimitive(it) } ?: JsonNull),
        ),
    )

    private fun keep(previous: List<Task>, current: List<Task>, lingering: Set<String>, all: List<Task>, pin: Boolean = false) =
        Linger.keep(previous, current, lingering, pin, { it.id }) { old -> all.firstOrNull { it.id == old.id } }

    /** The same value on every client (entities.md 11). */
    @Test
    fun lingersFourSeconds() {
        assertEquals(4000L, CHECKED_LINGER_MS)
    }

    @Test
    fun aCheckedOffTaskStaysInItsPlaceShownAsDone() {
        val before = listOf(task("a"), task("b"), task("c"))
        val done = task("b", "completed", "2026-11-30T10:00:00Z")
        val shown = keep(before, listOf(task("a"), task("c")), setOf("b"), listOf(task("a"), done, task("c")))
        assertEquals(listOf("a", "b", "c"), shown.map { it.id })
        assertEquals("completed", shown[1].data["status"]!!.let { (it as JsonPrimitive).content })
    }

    @Test
    fun withoutLingeringTheListIsAsItIs() {
        val before = listOf(task("a"), task("b"))
        assertEquals(listOf("a"), keep(before, listOf(task("a")), emptySet(), before).map { it.id })
    }

    @Test
    fun aSecondTaskCheckedOffMeanwhileStaysToo() {
        val all = listOf(task("a", "completed"), task("b"), task("c", "completed"))
        val first = keep(listOf(task("a"), task("b"), task("c")), listOf(task("b"), task("c")), setOf("a"), all)
        assertEquals(listOf("a", "b", "c"), first.map { it.id })
        val second = keep(first, listOf(task("b")), setOf("a", "c"), all)
        assertEquals(listOf("a", "b", "c"), second.map { it.id })
        // The first one's time is over, the second one's is not.
        assertEquals(listOf("b", "c"), keep(second, listOf(task("b")), setOf("c"), all).map { it.id })
    }

    @Test
    fun aTaskPutBackIsWhereTheListHasIt() {
        val all = listOf(task("a"), task("b"))
        // Reopened within the time: it is in the list again, once.
        assertEquals(listOf("a", "b"), keep(all, all, setOf("a"), all).map { it.id })
    }

    @Test
    fun aDeletedTaskDoesNotLinger() {
        val before = listOf(task("a"), task("b"))
        assertEquals(listOf("b"), keep(before, listOf(task("b")), setOf("a"), listOf(task("b"))).map { it.id })
    }

    @Test
    fun aTaskReopenedInTheLogbookStaysWhereItStood() {
        val a = task("a", "completed", "2026-11-30T10:00:00Z")
        val b = task("b", "completed", "2026-11-29T10:00:00Z")
        val c = task("c", "completed", "2026-11-28T10:00:00Z")
        val reopened = task("b")
        val shown = keep(listOf(a, b, c), listOf(a, c), setOf("b"), listOf(a, reopened, c), pin = true)
        assertEquals(listOf("a", "b", "c"), shown.map { it.id })
        // Completed again within the time: the Logbook has it on top (newest), it stays in its place.
        val again = task("b", "completed", "2026-11-30T12:00:00Z")
        val then = keep(shown, listOf(again, a, c), setOf("b"), listOf(a, again, c), pin = true)
        assertEquals(listOf("a", "b", "c"), then.map { it.id })
        // After the time it is where the Logbook has it.
        assertEquals(listOf("b", "a", "c"), keep(then, listOf(again, a, c), emptySet(), listOf(a, again, c), pin = true).map { it.id })
    }

    @Test
    fun aLingeringTaskKeepsItsDayInTheLogbook() {
        val dayOf = { t: Task -> t.completedAt?.take(10) ?: "" }
        val a = task("a", "completed", "2026-11-29T10:00:00Z")
        val first = Linger.days(emptyMap(), listOf(a), emptySet(), dayOf)
        assertEquals(mapOf("a" to "2026-11-29"), first)
        val reopened = Linger.days(first, listOf(task("a")), setOf("a"), dayOf)
        assertEquals(mapOf("a" to "2026-11-29"), reopened)
        val again = Linger.days(reopened, listOf(task("a", "completed", "2026-11-30T09:00:00Z")), setOf("a"), dayOf)
        assertEquals(mapOf("a" to "2026-11-29"), again)
        assertEquals(mapOf("a" to "2026-11-30"), Linger.days(again, listOf(task("a", "completed", "2026-11-30T09:00:00Z")), emptySet(), dayOf))
    }

    @Test
    fun everyClickStartsThatTasksTimeAnewAndEveryTaskHasItsOwn() = runBlocking {
        val linger = Lingering(this, ms = 400)
        linger.hold("a")
        delay(250)
        linger.hold("b")
        linger.hold("a")
        assertEquals(setOf("a", "b"), linger.ids)
        // Past a's first 400 ms: the second click holds it.
        delay(250)
        assertEquals(setOf("a", "b"), linger.ids)
        delay(600)
        assertEquals(emptySet<String>(), linger.ids)
    }
}
