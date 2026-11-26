package app.dingen.core

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private val now = "2026-11-26T10:00:00.000Z"

    private fun task(id: String, title: String, notes: String = "", status: String = "open") = Task(
        Entities.new(EntityTypes.TASK, now, jsonObjectOf("title" to JsonPrimitive(title), "notes" to JsonPrimitive(notes), "status" to JsonPrimitive(status), "order" to JsonPrimitive("a0")), id),
    )

    private fun ids(hits: List<Search.Hit>) = hits.map {
        when (it) {
            is Search.Hit.OfArea -> "area:" + it.area.id
            is Search.Hit.OfProject -> "project:" + it.project.id
            is Search.Hit.OfTask -> it.task.id
        }
    }

    @Test
    fun everyWordIgnoringCaseAndAccentsTitleMatchesFirst() {
        val account = Account(
            areas = listOf(Area(Entities.new(EntityTypes.AREA, now, jsonObjectOf("title" to JsonPrimitive("Café plans"), "order" to JsonPrimitive("a0")), "A"))),
            tasks = listOf(
                task("1", "Call about the plans", notes = "café"),
                task("2", "CAFE PLANS for friday"),
                task("3", "Cafe plans", status = "completed"),
                task("4", "Unrelated"),
            ),
        )
        assertEquals(listOf("area:A", "2", "1"), ids(Search.search(account, "  cafe   Plans ")))
        assertEquals(emptyList<String>(), ids(Search.search(account, "   ")))
    }
}
