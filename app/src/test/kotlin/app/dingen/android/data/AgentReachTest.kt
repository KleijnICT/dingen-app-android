package app.dingen.android.data

import app.dingen.core.Account
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.Project
import app.dingen.core.Task
import app.dingen.core.jsonObjectOf
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentReachTest {
    private val now = "2026-11-26T10:00:00.000Z"
    private fun s(v: String?) = v?.let { JsonPrimitive(it) } ?: JsonNull
    private val project = Project(Entities.new(EntityTypes.PROJECT, now, jsonObjectOf("title" to s("P"), "order" to s("a0"), "areaId" to s("A")), "P"))
    private fun task(projectId: String? = null, areaId: String? = null) =
        Task(Entities.new(EntityTypes.TASK, now, jsonObjectOf("title" to s("t"), "order" to s("a0"), "projectId" to s(projectId), "areaId" to s(areaId)), "T"))
    private val account = Account(projects = listOf(project))

    @Test
    fun grantsReachTheirPlaces() {
        val inbox = task()
        val inProject = task(projectId = "P")
        val inArea = task(areaId = "A")
        assertEquals("read", AgentReach.levelFor(listOf(Grant("inbox", null, "read")), inbox, account))
        assertEquals(null, AgentReach.levelFor(listOf(Grant("inbox", null, "read")), inArea, account))
        // An area grant reaches the area's projects too.
        assertEquals("edit", AgentReach.levelFor(listOf(Grant("area", "A", "edit")), inProject, account))
        assertEquals(null, AgentReach.levelFor(listOf(Grant("project", "Q", "edit")), inProject, account))
        assertEquals("manage", AgentReach.levelFor(listOf(Grant("all", null, "read"), Grant("project", "P", "manage")), inProject, account))
        // The last grant of a scope counts.
        assertEquals("read", AgentReach.levelFor(listOf(Grant("all", null, "manage"), Grant("all", null, "read")), inbox, account))
    }
}
