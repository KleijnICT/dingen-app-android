package app.dingen.android.ui

import app.dingen.core.Account
import app.dingen.core.Area
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.MoveTarget
import app.dingen.core.Project
import app.dingen.core.Task
import app.dingen.core.Views
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupingTest {
    private val now = "2026-11-26T10:00:00.000Z"
    private fun s(v: String?) = v?.let { JsonPrimitive(it) } ?: JsonNull

    @Test
    fun groupsInMenuOrderWithLooseTasksFirst() {
        val area = Area(Entities.new(EntityTypes.AREA, now, jsonObjectOf("title" to s("Home"), "order" to s("a0")), "A"))
        val loose = Project(Entities.new(EntityTypes.PROJECT, now, jsonObjectOf("title" to s("Loose"), "order" to s("a0")), "P1"))
        val inArea = Project(Entities.new(EntityTypes.PROJECT, now, jsonObjectOf("title" to s("Garden"), "order" to s("a1"), "areaId" to s("A")), "P2"))
        fun task(id: String, project: String? = null, areaId: String? = null) =
            Task(Entities.new(EntityTypes.TASK, now, jsonObjectOf("title" to s(id), "order" to s("a0"), "projectId" to s(project), "areaId" to s(areaId)), id))
        val tasks = listOf(task("1", project = "P2"), task("2", areaId = "A"), task("3"), task("4", project = "P1"), task("5", project = "gone"))
        val account = Account(areas = listOf(area), projects = listOf(loose, inArea), tasks = tasks)
        val groups = Grouping.byContainer(tasks, Views.containers(account))
        assertEquals(listOf("none", "project:P1", "area:A", "project:P2"), groups.map { it.key })
        assertEquals(listOf("3", "5"), groups[0].tasks.map { it.id })
        assertEquals("A", Grouping.areaOf(tasks[0], account))
    }

    @Test
    fun aDropOnAnotherProjectOrAreaAsksFirst() {
        fun task(id: String, project: String? = null, areaId: String? = null) =
            Task(Entities.new(EntityTypes.TASK, now, jsonObjectOf("title" to s(id), "order" to s("a0"), "projectId" to s(project), "areaId" to s(areaId)), id))
        val inGarden = task("1", project = "P2")
        val inHome = task("2", areaId = "A")
        val loose = task("3")
        // Within its own group (a heading of the same project counts as the same): only reorders.
        assertEquals(emptyList<Task>(), Grouping.leaving(listOf(inGarden), MoveTarget.ToProject("P2", "H")))
        assertEquals(emptyList<Task>(), Grouping.leaving(listOf(inHome), MoveTarget.ToArea("A")))
        assertEquals(emptyList<Task>(), Grouping.leaving(listOf(loose), MoveTarget.None))
        // No target (the same group, or Today's day and evening): nothing to ask.
        assertEquals(emptyList<Task>(), Grouping.leaving(listOf(inGarden), null))
        // Another project or area, or out of its project: asks.
        assertEquals(listOf("1"), Grouping.leaving(listOf(inGarden), MoveTarget.ToArea("A")).map { it.id })
        assertEquals(listOf("2"), Grouping.leaving(listOf(inHome), MoveTarget.ToProject("P2", null)).map { it.id })
        assertEquals(listOf("1"), Grouping.leaving(listOf(inGarden), MoveTarget.None).map { it.id })
        assertEquals(listOf("3"), Grouping.leaving(listOf(loose), MoveTarget.ToProject("P1", null)).map { it.id })
        // A selection: asks when one of them leaves its place.
        assertEquals(listOf("2"), Grouping.leaving(listOf(inGarden, inHome), MoveTarget.ToProject("P2", null)).map { it.id })
    }
}
