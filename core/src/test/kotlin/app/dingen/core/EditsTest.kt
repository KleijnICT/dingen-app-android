package app.dingen.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditsTest {
    private val now = "2026-11-26T10:00:00.000Z"
    private val today = "2026-11-26"
    private var counter = 0
    private fun id(): String = "01M8BQBA9TE7AVBA0ZYP8Q7" + (counter++).toString().padStart(3, '0')

    private fun obj(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(
        pairs.associate { (k, v) ->
            k to when (v) {
                null -> JsonNull
                is String -> JsonPrimitive(v)
                is Boolean -> JsonPrimitive(v)
                is Int -> JsonPrimitive(v)
                is JsonElement -> v
                is List<*> -> JsonArray(v.map { JsonPrimitive(it as String) })
                else -> error("unsupported $v")
            }
        },
    )

    private fun task(id: String, order: String, vararg fields: Pair<String, Any?>) =
        Task(Entities.new(EntityTypes.TASK, now, obj("title" to id, "order" to order, *fields), id))

    private fun inbox() = obj("kind" to "inbox")
    private fun anytime() = obj("kind" to "anytime")

    private fun edits(account: Account) = Edits(account, today, now, ::id)

    private fun Write.fields(): JsonObject = when (this) {
        is Write.Create -> entity
        is Write.Update -> fields
    }

    @Test
    fun aNewTaskWithRealIdsPassesTheServersCheck() {
        val e = Edits(Account(), today, now).newInboxTask("Real")
        assertTrue(Entities.isValid(EntityTypes.TASK, e.entity, strict = true))
    }

    @Test
    fun newInboxTaskGoesAfterTheLastInboxTask() {
        val account = Account(
            tasks = listOf(
                task("A", "a1"),
                task("B", "a5"),
                task("C", "a9", "projectId" to "P", "when" to anytime()),
                task("D", "b0", "status" to "completed"),
            ),
        )
        val write = edits(account).newInboxTask("New", listOf("T"))
        val e = write.entity
        assertEquals("New", e.string("title"))
        assertEquals("inbox", e.obj("when")?.string("kind"))
        assertTrue(e.string("order")!! > "a5")
        assertTrue(e.string("order")!! < "a9")
        assertEquals(listOf("T"), e.array("tagIds")!!.map { it.asStringOrNull() })
        assertTrue(Entities.isComplete(EntityTypes.TASK, e))
    }

    @Test
    fun newListTaskIsAnytimeAfterTheLastOpenTaskWithoutHeading() {
        val account = Account(
            tasks = listOf(
                task("A", "a1", "projectId" to "P", "when" to anytime()),
                task("B", "a7", "projectId" to "P", "headingId" to "H", "when" to anytime()),
                task("C", "a3", "projectId" to "P", "when" to anytime()),
            ),
        )
        val e = edits(account).newListTask("New", projectId = "P", areaId = null).entity
        assertEquals("anytime", e.obj("when")?.string("kind"))
        assertEquals("P", e.string("projectId"))
        assertNull(e.string("areaId"))
        assertTrue(e.string("order")!! > "a3")
        assertTrue(e.string("order")!! < "a7")
        val inArea = edits(account).newListTask("Other", projectId = null, areaId = "R").entity
        assertEquals("R", inArea.string("areaId"))
        assertTrue(Entities.isComplete(EntityTypes.TASK, inArea))
    }

    @Test
    fun newProjectAreaAndHeadingGoLast() {
        val project = Project(Entities.new(EntityTypes.PROJECT, now, obj("title" to "P", "order" to "a4", "areaId" to "R"), "P"))
        val area = Area(Entities.new(EntityTypes.AREA, now, obj("title" to "R", "order" to "a2"), "R"))
        val heading = Heading(Entities.new(EntityTypes.HEADING, now, obj("title" to "H", "order" to "a3", "projectId" to "P"), "H"))
        val e = edits(Account(areas = listOf(area), projects = listOf(project), headings = listOf(heading)))
        val newProject = e.newProject("", "R").entity
        assertTrue(newProject.string("order")!! > "a4")
        assertEquals("R", newProject.string("areaId"))
        assertTrue(Entities.isComplete(EntityTypes.PROJECT, newProject))
        assertTrue(e.newArea("").entity.string("order")!! > "a2")
        val newHeading = e.newHeading("P", "Next").entity
        assertTrue(newHeading.string("order")!! > "a3")
        assertTrue(Entities.isComplete(EntityTypes.HEADING, newHeading))
    }

    @Test
    fun tagForFindsAnExistingTagOrMakesANormalizedOne() {
        val tag = Tag(Entities.new(EntityTypes.TAG, now, obj("title" to "deep work", "order" to "a0"), "T"))
        val e = edits(Account(tags = listOf(tag)))
        assertEquals(Edits.TagChoice("T", null), e.tagFor("  Deep   Work "))
        val made = e.tagFor("Calls")!!
        assertNotNull(made.create)
        assertEquals("calls", made.create!!.entity.string("title"))
        assertTrue(made.create!!.entity.string("order")!! > "a0")
        assertNull(e.tagFor("   "))
    }

    @Test
    fun placeTasksBetweenNeighbours() {
        val row = listOf(task("A", "a0"), task("B", "a1"), task("C", "a2"))
        // Drag C to the top.
        val writes = edits(Account(tasks = row)).placeTasks(row, listOf("C"), 0, Edits.OrderField.ORDER)
        assertEquals(1, writes.size)
        val update = writes[0] as Write.Update
        assertEquals("C", update.entityId)
        assertTrue(update.fields.string("order")!! < "a0")
    }

    @Test
    fun placeTasksInTodayWritesTodayOrder() {
        val row = listOf(task("A", "a0"), task("B", "a1", "todayOrder" to "a5"), task("C", "a2"))
        // Today sorts by todayKey: A (a0), C (a2), B (a5). Move A between C and B.
        val sorted = listOf(row[0], row[2], row[1])
        val writes = edits(Account(tasks = row)).placeTasks(sorted, listOf("A"), 2, Edits.OrderField.TODAY)
        val update = writes.single() as Write.Update
        assertEquals("A", update.entityId)
        val key = update.fields.string("todayOrder")!!
        assertTrue(key > "a2" && key < "a5")
        assertNull(update.fields["order"])
    }

    @Test
    fun placeTasksRenumbersWhenNeighboursShareAKey() {
        val row = listOf(task("A", "a0"), task("B", "a0"), task("C", "a1"))
        val writes = edits(Account(tasks = row)).placeTasks(row, listOf("C"), 1, Edits.OrderField.ORDER)
        val orders = writes.filterIsInstance<Write.Update>().associate { it.entityId to it.fields.string("order")!! }
        val a = orders["A"] ?: "a0"
        val b = orders["B"] ?: "a0"
        assertTrue(a < orders.getValue("C"))
        assertTrue(orders.getValue("C") < b)
    }

    @Test
    fun moveTasksKeepsTheirOrderAmongThemselves() {
        val tasks = listOf(task("A", "a0", "when" to inbox()), task("B", "a1", "when" to inbox()), task("Z", "a5", "projectId" to "P", "when" to anytime()))
        val writes = edits(Account(tasks = tasks)).moveTasks(listOf("A", "B"), MoveTarget.ToProject("P", null))
        val orders = writes.filterIsInstance<Write.Update>().map { it.entityId to it.fields.string("order")!! }
        assertEquals(listOf("A", "B"), orders.map { it.first })
        assertTrue(orders[0].second > "a5")
        assertTrue(orders[1].second > orders[0].second)
        // Out of the Inbox into a project: Anytime.
        assertEquals("anytime", (writes[0] as Write.Update).fields.obj("when")?.string("kind"))
    }

    @Test
    fun checklistItemsAreAddedAtTheEnd() {
        val item = ChecklistItem(Entities.new(EntityTypes.CHECKLIST_ITEM, now, obj("title" to "one", "taskId" to "A", "order" to "a3"), "I"))
        val writes = edits(Account(tasks = listOf(task("A", "a0")), checklist = listOf(item))).addChecklistItem("A", "two")
        val create = writes.single() as Write.Create
        assertTrue(create.entity.string("order")!! > "a3")
        assertTrue(Entities.isComplete(EntityTypes.CHECKLIST_ITEM, create.entity))
    }

    @Test
    fun checklistOfAnInstanceIsMirroredToItsTemplate() {
        val rule = obj("every" to 1, "unit" to "day", "basis" to "schedule", "start" to today)
        val template = task("T", "a0", "repeat" to rule, "when" to anytime())
        val instance = task("A", "a0", "templateId" to "T", "when" to obj("kind" to "date", "date" to today))
        val writes = edits(Account(tasks = listOf(template, instance))).addChecklistItem("A", "step")
        val creates = writes.filterIsInstance<Write.Create>()
        assertEquals(setOf("A", "T"), creates.map { it.entity.string("taskId") }.toSet())
    }

    @Test
    fun deletingAHeadingKeepsItsTasks() {
        val tasks = listOf(task("A", "a0", "projectId" to "P", "headingId" to "H", "when" to anytime()))
        val writes = edits(Account(tasks = tasks)).deleteHeading("H")
        assertEquals(JsonNull, (writes[0] as Write.Update).fields["headingId"])
        assertEquals(JsonPrimitive(true), (writes[1] as Write.Update).fields["deleted"])
    }

    @Test
    fun deletingATagRemovesItFromTasksAndLiftsItsChildren() {
        val parent = Tag(Entities.new(EntityTypes.TAG, now, obj("title" to "a", "order" to "a0"), "T"))
        val child = Tag(Entities.new(EntityTypes.TAG, now, obj("title" to "b", "order" to "a1", "parentId" to "T"), "U"))
        val tasks = listOf(task("A", "a0", "tagIds" to listOf("T", "U")))
        val writes = edits(Account(tasks = tasks, tags = listOf(parent, child))).deleteTag("T")
        val byId = writes.filterIsInstance<Write.Update>().associateBy { it.entityId }
        assertEquals(listOf("U"), byId.getValue("A").fields.array("tagIds")!!.map { it.asStringOrNull() })
        assertEquals(JsonNull, byId.getValue("U").fields["parentId"])
        assertEquals(JsonPrimitive(true), byId.getValue("T").fields["deleted"])
    }

    @Test
    fun movingAProjectPutsItLastInItsNewArea() {
        val p1 = Project(Entities.new(EntityTypes.PROJECT, now, obj("title" to "1", "order" to "a7", "areaId" to "R"), "P1"))
        val p2 = Project(Entities.new(EntityTypes.PROJECT, now, obj("title" to "2", "order" to "a0"), "P2"))
        val write = edits(Account(projects = listOf(p1, p2))).moveProject("P2", "R").single() as Write.Update
        assertEquals("R", write.fields.string("areaId"))
        assertTrue(write.fields.string("order")!! > "a7")
    }

    @Test
    fun projectsAndAreasAreDroppedInTheMenu() {
        fun project(id: String, order: String, area: String?) =
            Project(Entities.new(EntityTypes.PROJECT, now, obj("title" to id, "order" to order, "areaId" to area), id))
        fun area(id: String, order: String) = Area(Entities.new(EntityTypes.AREA, now, obj("title" to id, "order" to order), id))
        val account = Account(
            areas = listOf(area("A", "a0"), area("B", "a1"), area("C", "a2")),
            projects = listOf(project("P1", "a0", "A"), project("P2", "a1", "A"), project("Q1", "a0", null)),
        )
        val e = edits(account)
        // Q1 (no area) below P1: into area A, between P1 and P2.
        val onProject = e.dropProjectOnProject("Q1", "P1", below = true).single() as Write.Update
        assertEquals("A", onProject.fields.string("areaId"))
        assertTrue(onProject.fields.string("order")!! > "a0" && onProject.fields.string("order")!! < "a1")
        // Dropped on an area: last in it.
        val onArea = e.dropProjectOnArea("Q1", "B").single() as Write.Update
        assertEquals("B", onArea.fields.string("areaId"))
        // Area C above A: first.
        val areaDrop = e.dropArea("C", "A", below = false).single() as Write.Update
        assertTrue(areaDrop.fields.string("order")!! < "a0")
        assertEquals(emptyList<Write>(), e.dropArea("A", "A", below = true))
    }
}
