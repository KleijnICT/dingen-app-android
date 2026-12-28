package app.dingen.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Runs the conformance test set of the main repository (vendored in
 * spec/conformance) against this client's core. Every suite in the
 * manifest must pass in full.
 */
class ConformanceTest {
    private val dir = File(System.getProperty("dingen.conformance.dir") ?: "../spec/conformance")

    private val manifest: JsonObject by lazy { parseJson(File(dir, "manifest.json").readText()) as JsonObject }

    /** The version of the test set this client passes. README.md records the same number. */
    @Test
    fun manifestVersion() {
        assertEquals(SUPPORTED_VERSION, manifest["version"].asIntOrNull())
        assertEquals(Protocol.VERSION, manifest["syncProtocol"].asIntOrNull())
        val suites = manifest.array("suites")!!.map { (it as JsonObject).string("suite")!! }.toSet()
        assertEquals("a suite in the manifest has no test here", RUNNERS.keys, suites)
    }

    @Test fun hlc() = runSuite("hlc")
    @Test fun applyChange() = runSuite("apply-change")
    @Test fun order() = runSuite("order")
    @Test fun dates() = runSuite("dates")
    @Test fun repeat() = runSuite("repeat")
    @Test fun views() = runSuite("views")
    @Test fun dayparts() = runSuite("dayparts")
    @Test fun duration() = runSuite("duration")
    @Test fun tags() = runSuite("tags")
    @Test fun reminders() = runSuite("reminders")
    @Test fun protocol() = runSuite("protocol")
    @Test fun entities() = runSuite("entities")
    @Test fun actions() = runSuite("actions")
    @Test fun review() = runSuite("review")
    @Test fun today() = runSuite("today")
    @Test fun tagTree() = runSuite("tag-tree")
    @Test fun search() = runSuite("search")
    @Test fun backup() = runSuite("backup")

    private fun runSuite(name: String) {
        val entry = manifest.array("suites")!!.map { it as JsonObject }.first { it.string("suite") == name }
        val suite = parseJson(File(dir, entry.string("file")!!).readText()) as JsonObject
        val cases = suite.array("cases")!!.map { it as JsonObject }
        assertEquals("number of cases in $name", entry["cases"].asIntOrNull(), cases.size)
        val runner = RUNNERS.getValue(name)
        val failures = mutableListOf<String>()
        for (case in cases) {
            val caseName = case.string("name")!!
            val expected = case["expected"]
            try {
                val problem = runner(case.string("op")!!, case.obj("input")!!, expected)
                if (problem != null) failures += "$caseName: $problem"
            } catch (e: Exception) {
                failures += "$caseName: threw $e"
            }
        }
        println("conformance $name: ${cases.size - failures.size}/${cases.size} cases passed")
        if (failures.isNotEmpty()) fail("$name: ${failures.size} of ${cases.size} cases failed\n" + failures.joinToString("\n"))
        assertTrue(cases.isNotEmpty())
    }

    companion object {
        const val SUPPORTED_VERSION = 9

        /** Returns null when the case passes, else what went wrong. */
        private typealias Runner = (op: String, input: JsonObject, expected: JsonElement?) -> String?

        private fun check(actual: JsonElement?, expected: JsonElement?): String? =
            if (jsonEquals(actual, expected)) null else "expected $expected but got $actual"

        private fun str(value: String?): JsonElement = jsonString(value)
        private fun strings(values: Iterable<String>): JsonArray = JsonArray(values.map { JsonPrimitive(it) })
        private fun ids(values: Iterable<Entity>): JsonArray = strings(values.map { it.id })
        private fun rule(input: JsonObject): RepeatRule = RepeatRule.fromJson(input["rule"])!!

        private fun account(input: JsonObject): Account {
            fun <T> list(key: String, make: (JsonObject) -> T): List<T> =
                input.array(key)?.map { make(it as JsonObject) } ?: emptyList()
            return Account(
                areas = list("areas", ::Area),
                projects = list("projects", ::Project),
                headings = list("headings", ::Heading),
                tasks = list("tasks", ::Task),
                checklist = list("checklist", ::ChecklistItem),
                tags = list("tags", ::Tag),
            )
        }

        private val RUNNERS: Map<String, Runner> = mapOf(
            "hlc" to { op, input, expected ->
                when (op) {
                    "format" -> check(
                        JsonPrimitive(Hlc.format(input["wall"].asLongOrNull()!!, input["counter"].asIntOrNull()!!, input.string("clientId")!!)),
                        expected,
                    )
                    "parse" -> {
                        val parts = Hlc.parse(input.string("ts")!!)!!
                        check(
                            jsonObjectOf(
                                "wall" to JsonPrimitive(parts.wall),
                                "counter" to JsonPrimitive(parts.counter),
                                "clientId" to JsonPrimitive(parts.clientId),
                            ),
                            expected,
                        )
                    }
                    "compare" -> check(JsonPrimitive(Hlc.compare(input.string("a")!!, input.string("b")!!)), expected)
                    "clock" -> {
                        var wall = 0L
                        val clock = HlcClock(input.string("clientId")!!) { wall }
                        val results = input.array("steps")!!.map { step ->
                            step as JsonObject
                            wall = step["wall"].asLongOrNull()!!
                            when (step.string("do")) {
                                "now" -> JsonPrimitive(clock.now())
                                "receive" -> {
                                    clock.receive(step.string("remote")!!)
                                    JsonNull
                                }
                                else -> error("unknown step")
                            }
                        }
                        check(JsonArray(results), expected)
                    }
                    else -> "unknown op $op"
                }
            },
            "apply-change" to { op, input, expected ->
                when (op) {
                    "apply" -> {
                        var record = Record.fromJson(input["existing"])
                        for (change in input.array("changes")!!) record = Changes.apply(record, Change.fromJson(change)!!)
                        check(record?.toJson(), expected)
                    }
                    else -> "unknown op $op"
                }
            },
            "order" to { op, input, expected ->
                when (op) {
                    "between" -> check(JsonPrimitive(OrderKeys.between(input.string("before"), input.string("after"))), expected)
                    "nBetween" -> check(
                        strings(OrderKeys.nBetween(input.string("before"), input.string("after"), input["n"].asIntOrNull()!!)),
                        expected,
                    )
                    "place" -> {
                        val siblings = input.array("siblings")!!.map {
                            it as JsonObject
                            OrderKeys.Sibling(it.string("id")!!, it.string("order")!!)
                        }
                        val placement = OrderKeys.place(siblings, input["index"].asIntOrNull()!!, input["count"].asIntOrNull()!!)
                        check(
                            jsonObjectOf(
                                "orders" to strings(placement.orders),
                                "renumber" to JsonObject(placement.renumber.mapValues { JsonPrimitive(it.value) }),
                            ),
                            expected,
                        )
                    }
                    "sort" -> {
                        val items = input.array("items")!!.map { it as JsonObject }
                        check(
                            strings(OrderKeys.sorted(items, { it.string("order")!! }, { it.string("id")!! }).map { it.string("id")!! }),
                            expected,
                        )
                    }
                    else -> "unknown op $op"
                }
            },
            "dates" to { op, input, expected ->
                val dayOfMonth = input["dayOfMonth"].asIntOrNull()
                when (op) {
                    "addDays" -> check(JsonPrimitive(Dates.addDays(input.string("date")!!, input["days"].asLongOrNull()!!)), expected)
                    "addMonths" -> check(JsonPrimitive(Dates.addMonths(input.string("date")!!, input["months"].asLongOrNull()!!, dayOfMonth)), expected)
                    "addYears" -> check(JsonPrimitive(Dates.addYears(input.string("date")!!, input["years"].asLongOrNull()!!, dayOfMonth)), expected)
                    "weekday" -> check(JsonPrimitive(Dates.weekday(input.string("date")!!)), expected)
                    "dayOfMonth" -> check(JsonPrimitive(Dates.dayOfMonth(input.string("date")!!)), expected)
                    "daysBetween" -> check(JsonPrimitive(Dates.daysBetween(input.string("from")!!, input.string("to")!!)), expected)
                    else -> "unknown op $op"
                }
            },
            "repeat" to { op, input, expected ->
                when (op) {
                    "matches" -> check(
                        strings(input.array("dates")!!.map { it.asStringOrNull()!! }.filter { Repeat.matches(rule(input), it) }),
                        expected,
                    )
                    "next" -> check(str(Repeat.next(rule(input), input.string("after")!!, input.string("notBefore")!!)), expected)
                    "first" -> check(str(Repeat.first(rule(input), input.string("today")!!)), expected)
                    "addInterval" -> check(str(Repeat.addInterval(rule(input), input.string("date")!!)), expected)
                    "checklistMirror" -> {
                        fun lines(key: String) = OrderKeys.sorted(
                            input.array(key)!!.map { ChecklistItem(it as JsonObject) }.filter { !it.deleted },
                            { it.order },
                            { it.id },
                        ).map { Repeat.ChecklistLine(it.id, it.title, it.order) }
                        val mirror = Repeat.checklistMirror(lines("templateItems"), lines("instanceItems"))
                        check(
                            jsonObjectOf(
                                "update" to JsonArray(mirror.update.map { jsonObjectOf("id" to JsonPrimitive(it.first), "fields" to it.second) }),
                                "create" to JsonArray(
                                    mirror.create.map { jsonObjectOf("title" to JsonPrimitive(it.first), "order" to JsonPrimitive(it.second)) },
                                ),
                                "remove" to strings(mirror.remove),
                            ),
                            expected,
                        )
                    }
                    else -> "unknown op $op"
                }
            },
            "views" to { op, input, expected ->
                when (op) {
                    "lists" -> {
                        val lists = Views.lists(account(input), input.string("today")!!)
                        fun <T : Entity> dated(items: List<Views.Dated<T>>) = JsonArray(
                            items.map { jsonObjectOf("id" to JsonPrimitive(it.item.id), "date" to JsonPrimitive(it.date)) },
                        )
                        check(
                            jsonObjectOf(
                                "tasks" to jsonObjectOf(
                                    "inbox" to ids(lists.tasks.inbox),
                                    "today" to ids(lists.tasks.today),
                                    "upcoming" to dated(lists.tasks.upcoming),
                                    "anytime" to ids(lists.tasks.anytime),
                                    "someday" to ids(lists.tasks.someday),
                                    "logbook" to ids(lists.tasks.logbook),
                                ),
                                "projects" to jsonObjectOf(
                                    "today" to ids(lists.projects.today),
                                    "upcoming" to dated(lists.projects.upcoming),
                                    "someday" to ids(lists.projects.someday),
                                    "logbook" to ids(lists.projects.logbook),
                                ),
                            ),
                            expected,
                        )
                    }
                    "containers" -> {
                        val c = Views.containers(account(input))
                        fun <T : Entity> byId(map: Map<String, List<T>>) = JsonObject(map.mapValues { ids(it.value) })
                        check(
                            jsonObjectOf(
                                "areas" to ids(c.areas),
                                "looseProjects" to ids(c.looseProjects),
                                "projectsByArea" to byId(c.projectsByArea),
                                "tasksByArea" to byId(c.tasksByArea),
                                "tasksByProject" to byId(c.tasksByProject),
                                "headingsByProject" to byId(c.headingsByProject),
                                "progressByProject" to JsonObject(c.progressByProject.mapValues { JsonPrimitive(it.value) }),
                                "checklistByTask" to JsonObject(
                                    c.checklistByTask.mapValues {
                                        jsonObjectOf(
                                            "items" to ids(it.value.items),
                                            "done" to JsonPrimitive(it.value.done),
                                            "total" to JsonPrimitive(it.value.total),
                                        )
                                    },
                                ),
                            ),
                            expected,
                        )
                    }
                    else -> "unknown op $op"
                }
            },
            "dayparts" to { op, input, expected ->
                when (op) {
                    "eveningOnly" -> check(Dayparts.eveningOnly(input.string("daypart"))?.let { JsonPrimitive(it) } ?: JsonNull, expected)
                    "daypartOf" -> check(Dayparts.daypartOf(input.string("time")!!)?.let { JsonPrimitive(it) } ?: JsonNull, expected)
                    "startTime" -> check(JsonPrimitive(Dayparts.startTime(input.string("daypart"))), expected)
                    else -> "unknown op $op"
                }
            },
            "duration" to { op, input, expected ->
                when (op) {
                    "format" -> check(JsonPrimitive(Durations.format(input["minutes"].asIntOrNull()!!, input.string("hourUnit")!!)), expected)
                    "total" -> check(JsonPrimitive(Durations.total(input.array("durations")!!.map { it.asIntOrNull() })), expected)
                    "fits" -> check(JsonPrimitive(Durations.fits(input["duration"].asIntOrNull(), input["max"].asIntOrNull())), expected)
                    "parse" -> check(Durations.parse(input.string("input")!!)?.let { JsonPrimitive(it) } ?: JsonNull, expected)
                    else -> "unknown op $op"
                }
            },
            "tags" to { op, input, expected ->
                when (op) {
                    "normalize" -> check(JsonPrimitive(Tags.normalize(input.string("title")!!)), expected)
                    "same" -> check(JsonPrimitive(Tags.same(input.string("a")!!, input.string("b")!!)), expected)
                    else -> "unknown op $op"
                }
            },
            "reminders" to { op, input, expected ->
                val task = Task(input.obj("task")!!)
                when (op) {
                    "moment" -> check(
                        Reminders.moment(task)?.let { jsonObjectOf("date" to JsonPrimitive(it.date), "time" to JsonPrimitive(it.time)) },
                        expected,
                    )
                    "fields" -> check(Reminders.fields(task, input["reminder"]), expected)
                    else -> "unknown op $op"
                }
            },
            "protocol" to { op, input, expected ->
                when (op) {
                    "mergeCursor" -> check(
                        Cursors.toJson(Cursors.merge(Cursors.fromJson(input["base"])!!, Cursors.fromJson(input["update"]))),
                        expected,
                    )
                    "parseCursor" -> check(Cursors.parse(input.string("raw")!!)?.let { Cursors.toJson(it) }, expected)
                    "requestProtocol" -> check(JsonPrimitive(Protocol.requestProtocol(input.string("header"))), expected)
                    else -> "unknown op $op"
                }
            },
            "entities" to { op, input, expected ->
                when (op) {
                    "parse" -> {
                        val entity = Entities.parse(input.string("entityType")!!, input.obj("data")!!)
                        val actual = if (entity == null) {
                            jsonObjectOf("ok" to JsonPrimitive(false))
                        } else {
                            jsonObjectOf("ok" to JsonPrimitive(true), "entity" to entity)
                        }
                        check(actual, expected)
                    }
                    "validateChange" -> {
                        val change = Change.fromJson(input["change"])!!
                        val ok = Entities.validateChange(change.entityType, change.entityId, change.fields, input.obj("existing"))
                        check(jsonObjectOf("ok" to JsonPrimitive(ok)), expected)
                    }
                    "new" -> {
                        val entity = Entities.new(input.string("entityType")!!, input.string("now")!!, input.obj("fields")!!)
                        if (!Ids.isUlid(entity.string("id")!!)) "the new id is not a ULID" else check(entity.with("id" to JsonPrimitive("$1")), expected)
                    }
                    else -> "unknown op $op"
                }
            },
            "actions" to { op, input, expected -> runAction(input, expected) },
            "backup" to { op, input, expected ->
                val records = input.array("records")!!.map { Backup.recordFromJson(it)!! }
                fun spaces() = input.array("spaces")!!.map { val o = it as JsonObject; Backup.Space(o.string("id")!!, o.string("kind")!!) }
                when (op) {
                    "exportFile" -> check(Backup.exportFile(records, spaces(), input.string("appVersion")!!, input.string("exportedAt")!!), expected)
                    "linkFile" -> check(
                        Backup.linkFile(records, spaces(), input.string("appVersion")!!, input.string("exportedAt")!!, input["linked"].asBooleanOrNull() == true),
                        expected,
                    )
                    "importFile" -> {
                        val stamps = ArrayDeque(input.array("stamps")?.map { it.asStringOrNull()!! } ?: emptyList())
                        val result = Backup.importFile(records, input["file"], input.string("spaceId")!!, receive = {}, stamp = { stamps.removeFirst() })
                        val actual = when (result) {
                            is Backup.ImportResult.Refused -> jsonObjectOf("ok" to JsonPrimitive(false))
                            is Backup.ImportResult.Ok -> jsonObjectOf(
                                "ok" to JsonPrimitive(true),
                                "records" to JsonArray(result.records.map(Backup::recordJson)),
                                "counts" to JsonObject(result.counts.mapValues { it.value.toJson() }),
                                "total" to result.total.toJson(),
                            )
                        }
                        check(actual, expected)
                    }
                    "reId" -> check(JsonArray(Backup.reId(records, input.array("ids")!!.map { it.asStringOrNull()!! }).map(Backup::recordJson)), expected)
                    else -> "unknown op $op"
                }
            },
            "review" to { op, input, expected ->
                // The cases use instants at 12:00 UTC; any zone from UTC-11 to UTC+11 gives the same dates.
                val zone = java.time.ZoneOffset.UTC
                val today = input.string("today") ?: ""
                fun isProject(obj: JsonObject) = obj.containsKey("status")
                when (op) {
                    "nextReviewOn" -> {
                        val item = input.obj("item")!!
                        check(JsonPrimitive(if (isProject(item)) Review.nextReviewOn(Project(item), today, zone) else Review.nextReviewOn(Area(item), today, zone)), expected)
                    }
                    "isDue" -> {
                        val item = input.obj("item")!!
                        check(JsonPrimitive(if (isProject(item)) Review.isDue(Project(item), today, zone) else Review.isDue(Area(item), today, zone)), expected)
                    }
                    "queue" -> {
                        val a = account(input)
                        check(
                            JsonArray(
                                Review.queue(a.areas, a.projects, today, zone).map {
                                    jsonObjectOf("kind" to JsonPrimitive(it.kind.key), "id" to JsonPrimitive(it.id), "nextReviewOn" to JsonPrimitive(it.nextReviewOn))
                                },
                            ),
                            expected,
                        )
                    }
                    "selectAfter" -> check(str(Review.selectAfter(input.array("queue")!!.map { it.asStringOrNull()!! }, input.string("id")!!)), expected)
                    "age" -> check(
                        Review.age(input.string("reviewedAt"), today, zone)?.let { jsonObjectOf("n" to JsonPrimitive(it.n), "unit" to JsonPrimitive(it.unit)) } ?: JsonNull,
                        expected,
                    )
                    "openCount" -> {
                        val entry = input.obj("entry")!!
                        val kind = if (entry.string("kind") == "project") Review.Kind.PROJECT else Review.Kind.AREA
                        check(JsonPrimitive(Review.openCount(kind, entry.string("id")!!, account(input).tasks)), expected)
                    }
                    else -> "unknown op $op"
                }
            },
            "today" to { op, input, expected ->
                fun events() = input.array("events")!!.mapNotNull { CalendarEvent.of(it as JsonObject) }
                fun groups(map: Map<String, List<String>>) = JsonObject(map.mapValues { strings(it.value) })
                when (op) {
                    "nextWeek" -> check(JsonPrimitive(TodayRules.nextWeek(input.string("today")!!)), expected)
                    "todaySections" -> {
                        val tasks = input.array("tasks")!!.map { it as JsonObject }
                        val sections = TodayRules.todaySections(tasks) { it.string("daypart") }
                        check(groups(mapOf("day" to sections.day.map { it.string("id")!! }, "evening" to sections.evening.map { it.string("id")!! })), expected)
                    }
                    "eventSpan" -> check(JsonPrimitive(TodayRules.eventSpan(CalendarEvent.of(input.obj("event")!!)!!, input.string("date")!!)), expected)
                    "eventsOnDay" -> check(strings(TodayRules.eventsOnDay(events(), input.string("date")!!).map { it.id }), expected)
                    "newInToday" -> {
                        val setOn = input.obj("setOn") ?: JsonObject(emptyMap())
                        check(
                            ids(TodayRules.newInToday(account(input).tasks, { setOn.string(it) }, input.string("today")!!, input.string("seen"))),
                            expected,
                        )
                    }
                    else -> "unknown op $op"
                }
            },
            "tag-tree" to { op, input, expected ->
                val a = account(input)
                val spaces = input.obj("spaces")
                val spaceOf: (String) -> String? = { spaces?.string(it) }
                fun nodes(list: List<TagTree.Node>) = JsonArray(list.map { jsonObjectOf("id" to JsonPrimitive(it.tag.id), "depth" to JsonPrimitive(it.depth)) })
                when (op) {
                    "tree" -> check(nodes(TagTree.tree(a.tags)), expected)
                    "validParents" -> check(nodes(TagTree.validParents(a.tags, input.string("tagId")!!, spaceOf)), expected)
                    "nameIssue" -> check(str(TagTree.nameIssue(a.tags, input.string("tagId"), input.string("typed")!!, spaceOf)), expected)
                    "openTaskCounts" -> check(JsonObject(TagTree.openTaskCounts(a.tasks).mapValues { JsonPrimitive(it.value) }), expected)
                    "deleteTag" -> check(writesJson(Edits(a, "2026-01-01", "2026-01-01T00:00:00.000Z").deleteTag(input.string("tagId")!!)), expected)
                    else -> "unknown op $op"
                }
            },
            "search" to { op, input, expected ->
                val a = account(input)
                val limit = input["limit"].asIntOrNull() ?: 30
                check(
                    JsonArray(
                        Search.search(a, input.string("query")!!, limit).map {
                            when (it) {
                                is Search.Hit.OfArea -> jsonObjectOf("kind" to JsonPrimitive("area"), "id" to JsonPrimitive(it.area.id))
                                is Search.Hit.OfProject -> jsonObjectOf("kind" to JsonPrimitive("project"), "id" to JsonPrimitive(it.project.id))
                                is Search.Hit.OfTask -> jsonObjectOf("kind" to JsonPrimitive("task"), "id" to JsonPrimitive(it.task.id))
                            }
                        },
                    ),
                    expected,
                )
            },
        )

        private fun writesJson(writes: List<Write>): JsonArray = JsonArray(
            writes.map { write ->
                when (write) {
                    is Write.Create -> jsonObjectOf(
                        "write" to JsonPrimitive("create"),
                        "entityType" to JsonPrimitive(write.entityType),
                        "entity" to write.entity,
                    )
                    is Write.Update -> jsonObjectOf(
                        "write" to JsonPrimitive("change"),
                        "entityType" to JsonPrimitive(write.entityType),
                        "entityId" to JsonPrimitive(write.entityId),
                        "fields" to write.fields,
                    )
                }
            },
        )

        private fun runAction(input: JsonObject, expected: JsonElement?): String? {
            // New ids are named $1, $2, ... in the order the entities are created.
            var created = 0
            val stamps = input.obj("fieldTs")
            val actions = Actions(account(input), input.string("today")!!, input.string("now")!!, { "$" + (++created) }) { _, id -> stamps?.obj(id) }
            val action = input.obj("action")!!
            val taskId = action.string("taskId") ?: ""
            fun taskIds() = action.array("taskIds")!!.map { it.asStringOrNull()!! }
            val writes: List<Write> = when (action.string("kind")) {
                "toggleTask" -> actions.toggleTask(taskId)
                "deleteTask" -> actions.deleteTask(taskId)
                "toggleTasks" -> actions.toggleTasks(taskIds())
                "cancelTask" -> actions.cancelTask(taskId)
                "cancelTasks" -> actions.cancelTasks(taskIds())
                "deleteTasks" -> actions.deleteTasks(taskIds())
                "changeTask" -> actions.changeTask(taskId, action.obj("fields")!!)
                "moveTask" -> {
                    val target = action.obj("target")!!
                    actions.moveTask(
                        taskId,
                        when (target.string("kind")) {
                            "when" -> MoveTarget.ToWhen(target.obj("when")!!, target.string("daypart"), keepDaypart = !target.containsKey("daypart"))
                            "project" -> MoveTarget.ToProject(target.string("projectId")!!, target.string("headingId"))
                            "area" -> MoveTarget.ToArea(target.string("areaId")!!)
                            "none" -> MoveTarget.None
                            else -> error("unknown target")
                        },
                    )
                }
                "setRepeat" -> actions.setRepeat(taskId, action.obj("rule")!!)
                "stopRepeat" -> actions.stopRepeat(taskId)
                "duplicateTask" -> actions.duplicateTask(taskId)
                "convertTaskToProject" -> actions.convertTaskToProject(taskId)
                "changeChecklist" -> actions.changeChecklist(taskId, action.array("items")!!.map { ChecklistItem(it as JsonObject) })
                "toggleProject" -> actions.toggleProject(action.string("projectId")!!)
                "deleteProject" -> actions.deleteProject(action.string("projectId")!!)
                "deleteArea" -> actions.deleteArea(action.string("areaId")!!)
                else -> return "unknown action ${action.string("kind")}"
            }
            val actual = writesJson(writes).map { it as JsonObject }
            // An entity must be created before anything refers to it.
            val seen = HashSet<String>()
            for (write in actual) {
                val text = write.toString()
                Regex("\\$\\d+").findAll(text).map { it.value }.forEach { ref ->
                    val ownId = write.obj("entity")?.string("id")
                    if (ref != ownId && ref !in seen) return "$ref is used before it is created"
                }
                write.obj("entity")?.string("id")?.let { seen += it }
            }
            // The order of the writes is free otherwise: compare as a multiset.
            val wanted = (expected as JsonArray).toMutableList()
            if (wanted.size != actual.size) return "expected ${wanted.size} writes but got ${actual.size}:\n  expected $expected\n  actual   ${JsonArray(actual)}"
            for (write in actual) {
                val index = wanted.indexOfFirst { jsonEquals(it, write) }
                if (index < 0) return "unexpected write $write\n  expected $expected"
                wanted.removeAt(index)
            }
            return null
        }
    }
}
