package app.dingen.core

import app.dingen.core.sync.StoredRecord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A back-up in a file without a server (standalone.md §4), the file that
 * links a stand-alone replica to an account (§5.3) and new ids for a copy
 * (§5.4). The file is the export format of api.md §5.9, so files go both
 * ways between apps and servers. The conformance suite `backup` pins it; the
 * reference is packages/core/src/backup.ts of the web app.
 */
object Backup {
    const val FORMAT = "dingen-export"
    const val VERSION = 3

    /** The entity types in the order of the file: containers first, then what is in them. */
    val TYPES = listOf(
        EntityTypes.AREA, EntityTypes.PROJECT, EntityTypes.HEADING,
        EntityTypes.TASK, EntityTypes.CHECKLIST_ITEM, EntityTypes.TAG,
    )

    /** A space in the file: `kind` is "personal" or "shared". */
    data class Space(val id: String, val kind: String) {
        fun toJson(): JsonObject = jsonObjectOf("id" to JsonPrimitive(id), "kind" to JsonPrimitive(kind))
    }

    /** The file name of an export made on [date] (`YYYY-MM-DD`). */
    fun fileName(date: String): String = "dingen-export-$date.json"

    // --- writing a file ------------------------------------------------------

    /**
     * The back-up file of a replica (§4.1): the live records of [spaces] (the
     * personal space first), per type in file order, each sorted by id.
     */
    fun exportFile(records: List<StoredRecord>, spaces: List<Space>, appVersion: String, exportedAt: String): JsonObject =
        write(records, spaces, appVersion, exportedAt, withTombstones = false)

    /**
     * The file that links a replica to an account (§5.3, step 4): as the
     * back-up, plus the tombstones when the profile was linked before (a copy,
     * §7). A replica that was always stand-alone leaves them out.
     */
    fun linkFile(records: List<StoredRecord>, spaces: List<Space>, appVersion: String, exportedAt: String, linked: Boolean): JsonObject =
        write(records, spaces, appVersion, exportedAt, withTombstones = linked)

    private fun write(records: List<StoredRecord>, spaces: List<Space>, appVersion: String, exportedAt: String, withTombstones: Boolean): JsonObject {
        val ordered = spaces.filter { it.kind == "personal" } + spaces.filter { it.kind != "personal" }
        val inFile = ordered.mapTo(HashSet()) { it.id }
        val entities = TYPES.associateWith { ArrayList<StoredRecord>() }
        for (stored in records) {
            val space = stored.spaceId ?: continue
            if (space !in inFile) continue
            if (stored.record.data.boolean("deleted") == true && !withTombstones) continue
            entities[stored.record.entityType]?.add(stored)
        }
        return jsonObjectOf(
            "format" to JsonPrimitive(FORMAT),
            "version" to JsonPrimitive(VERSION),
            "appVersion" to JsonPrimitive(appVersion),
            "exportedAt" to JsonPrimitive(exportedAt),
            "spaces" to JsonArray(ordered.map { it.toJson() }),
            "entities" to JsonObject(
                entities.mapValues { (_, list) ->
                    JsonArray(
                        list.sortedBy { it.record.id }.map { s ->
                            jsonObjectOf(
                                "id" to JsonPrimitive(s.record.id),
                                "spaceId" to JsonPrimitive(s.spaceId!!),
                                "data" to s.record.data,
                                "fieldTs" to s.record.fieldTs,
                            )
                        },
                    )
                },
            ),
        )
    }

    // --- reading a file ------------------------------------------------------

    data class Counts(val created: Int = 0, val updated: Int = 0, val unchanged: Int = 0, val skipped: Int = 0) {
        operator fun plus(o: Counts) = Counts(created + o.created, updated + o.updated, unchanged + o.unchanged, skipped + o.skipped)
        fun toJson(): JsonObject = jsonObjectOf(
            "created" to JsonPrimitive(created), "updated" to JsonPrimitive(updated),
            "unchanged" to JsonPrimitive(unchanged), "skipped" to JsonPrimitive(skipped),
        )
    }

    sealed interface ImportResult {
        /** [records]: the whole replica after the import, per type in file order, each by id. */
        data class Ok(val records: List<StoredRecord>, val counts: Map<String, Counts>, val total: Counts) : ImportResult
        /** The file is refused and nothing changes; [issues] say why. */
        data class Refused(val issues: List<String>, val oldFormat: Boolean = false) : ImportResult
    }

    private const val MAX_ISSUES = 20
    private val TIMESTAMP = Regex("^\\d{15}:\\d{5}:[0-9A-Z]+$")

    private class Parsed(val type: String, val id: String, val data: JsonObject, val fieldTs: JsonObject)

    /** Checks a whole file as the server does (api.md §5.10); format 3 only. */
    private fun parse(input: JsonElement?): Pair<List<Parsed>?, ImportResult.Refused?> {
        val file = input as? JsonObject ?: return null to ImportResult.Refused(listOf("(root): not an object"))
        val shape = ArrayList<String>()
        if (file["format"] != JsonPrimitive(FORMAT)) shape += "format: not $FORMAT"
        val version = (file["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()
        if (version == null) shape += "version: not a number"
        for (k in listOf("appVersion", "exportedAt")) {
            val v = file[k]
            if (v != null && !(v is JsonPrimitive && v.isString)) shape += "$k: not a string"
        }
        val spaces = file["spaces"] as? JsonArray
        if (spaces == null) shape += "spaces: not a list"
        spaces?.forEachIndexed { i, s ->
            val o = s as? JsonObject
            val id = (o?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content
            val kind = (o?.get("kind") as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (id.isNullOrEmpty()) shape += "spaces.$i.id: invalid"
            if (kind != "personal" && kind != "shared") shape += "spaces.$i.kind: invalid"
        }
        val entities = file["entities"] as? JsonObject
        if (entities == null) shape += "entities: not an object"
        val lists = HashMap<String, List<JsonObject>>()
        if (entities != null) {
            for (type in TYPES) {
                val list = entities[type] ?: run { lists[type] = emptyList(); null } ?: continue
                val array = list as? JsonArray
                if (array == null) {
                    shape += "entities.$type: not a list"
                    continue
                }
                lists[type] = array.mapIndexedNotNull { i, rec ->
                    val o = rec as? JsonObject
                    val where = "entities.$type.$i"
                    val okId = (o?.get("id") as? JsonPrimitive)?.isString == true
                    val space = o?.get("spaceId")
                    val okSpace = space == null || ((space as? JsonPrimitive)?.isString == true && space.content.isNotEmpty())
                    val okData = o?.get("data") is JsonObject
                    val ts = o?.get("fieldTs") as? JsonObject
                    val okTs = ts != null && ts.values.all { (it as? JsonPrimitive)?.isString == true && TIMESTAMP.matches(it.content) }
                    if (!okId) shape += "$where.id: invalid"
                    if (!okSpace) shape += "$where.spaceId: invalid"
                    if (!okData) shape += "$where.data: invalid"
                    if (!okTs) shape += "$where.fieldTs: invalid"
                    o.takeIf { okId && okSpace && okData && okTs }
                }
            }
            entities["review"]?.let { if (it !is JsonArray) shape += "entities.review: not a list" }
        }
        if (shape.isNotEmpty()) return null to ImportResult.Refused(shape.take(MAX_ISSUES))
        if (version != VERSION.toDouble()) {
            return null to ImportResult.Refused(listOf("version: format ${file["version"]} is read by a server, not by the app"), oldFormat = true)
        }

        val issues = ArrayList<String>()
        val spaceIds = HashSet<String>()
        var personal = 0
        spaces!!.forEachIndexed { i, s ->
            val o = s as JsonObject
            val id = o.string("id")!!
            if (!spaceIds.add(id)) issues += "spaces[$i]: id $id twice"
            if (o.string("kind") == "personal") personal++
        }
        if (personal > 1) issues += "spaces: more than one personal space"
        val out = ArrayList<Parsed>()
        val seen = HashSet<String>()
        for (type in TYPES) {
            lists[type].orEmpty().forEachIndexed { i, rec ->
                val where = "$type[$i]"
                val id = rec.string("id")!!
                rec.string("spaceId")?.let { if (it !in spaceIds) issues += "$where: unknown space $it" }
                if (!seen.add("$type:$id")) issues += "$where: id $id twice"
                val data = rec.obj("data")!!
                val fieldTs = rec.obj("fieldTs")!!
                if (data.string("id") != id || (data["id"] as? JsonPrimitive)?.isString != true) issues += "$where: data.id differs from id"
                if (!Entities.isValid(type, data, strict = true)) issues += "$where: not a valid $type"
                for (field in data.keys) if (field != "id" && fieldTs[field] == null) issues += "$where: no timestamp for $field"
                val title = data.string("title")
                val normalized = if (type == EntityTypes.TAG && title != null) JsonObject(data + ("title" to JsonPrimitive(Tags.normalize(title)))) else data
                out += Parsed(type, id, normalized, fieldTs)
            }
        }
        if (issues.isNotEmpty()) return null to ImportResult.Refused(issues.take(MAX_ISSUES))
        return out to null
    }

    private fun key(type: String, id: String) = "$type:$id"
    private fun rank(type: String) = TYPES.indexOf(type)
    private val fileOrder = compareBy<StoredRecord>({ rank(it.record.entityType) }, { it.record.id })

    /**
     * Reads [file] into a replica (§4.2): every field merged with "last
     * writer wins" on its own timestamp; every new record goes to [spaceId].
     * Then tags with the same name under the same parent become one; those
     * edits are stamped by [stamp] after [receive] has seen every timestamp.
     * A file with a problem changes nothing.
     */
    fun importFile(
        records: List<StoredRecord>,
        file: JsonElement?,
        spaceId: String,
        receive: (String) -> Unit,
        stamp: () -> String,
    ): ImportResult {
        val (parsed, refused) = parse(file)
        if (refused != null) return refused
        val replica = LinkedHashMap<String, StoredRecord>()
        for (r in records) replica[key(r.record.entityType, r.record.id)] = r
        val counts = TYPES.associateWithTo(LinkedHashMap<String, Counts>()) { Counts() }

        for (incoming in parsed!!) {
            val k = key(incoming.type, incoming.id)
            val existing = replica[k]
            val data = LinkedHashMap<String, JsonElement>(existing?.record?.data ?: jsonObjectOf("id" to JsonPrimitive(incoming.id)))
            val fieldTs = LinkedHashMap<String, JsonElement>(existing?.record?.fieldTs ?: emptyMap())
            var changed = false
            for ((field, value) in incoming.data) {
                if (field == "id") continue
                val ts = incoming.fieldTs.string(field)!!
                val current = fieldTs[field].asStringOrNull()
                if (current == null || ts > current) {
                    data[field] = value
                    fieldTs[field] = JsonPrimitive(ts)
                    changed = true
                }
            }
            val c = counts.getValue(incoming.type)
            counts[incoming.type] = when {
                existing == null -> c.copy(created = c.created + 1)
                changed -> c.copy(updated = c.updated + 1)
                else -> c.copy(unchanged = c.unchanged + 1)
            }
            if (changed || existing == null) {
                replica[k] = StoredRecord(Record(incoming.type, incoming.id, JsonObject(data), JsonObject(fieldTs)), existing?.spaceId ?: spaceId)
            }
        }

        mergeTags(replica, receive, stamp)
        val total = counts.values.fold(Counts()) { a, b -> a + b }
        return ImportResult.Ok(replica.values.sortedWith(fileOrder), counts, total)
    }

    /** Tags with the same name under the same parent become one: the oldest stays. */
    private fun mergeTags(replica: LinkedHashMap<String, StoredRecord>, receive: (String) -> Unit, stamp: () -> String) {
        fun live(type: String) = replica.values.sortedWith(fileOrder).filter { it.record.entityType == type && it.record.data.boolean("deleted") != true }
        val tags = live(EntityTypes.TAG)
        val plan = TagCleanup.plan(
            tags.map { r ->
                val d = r.record.data
                TagCleanup.Row(r.record.id, d.string("title") ?: "", d.string("parentId"), d.string("createdAt") ?: "")
            },
        )
        if (plan.updates.isEmpty() && plan.merged.isEmpty()) return
        val writes = ArrayList<Pair<StoredRecord, JsonObject>>()
        for (tag in tags) plan.updates[tag.record.id]?.let { writes += tag to it }
        for (rec in live(EntityTypes.PROJECT) + live(EntityTypes.TASK)) {
            val tagIds = (rec.record.data["tagIds"] as? JsonArray)?.mapNotNull { it.asStringOrNull() } ?: emptyList()
            if (tagIds.none { it in plan.merged }) continue
            writes += rec to jsonObjectOf("tagIds" to JsonArray(tagIds.map { plan.merged[it] ?: it }.distinct().map { JsonPrimitive(it) }))
        }
        for (tag in tags) if (tag.record.id in plan.merged) writes += tag to jsonObjectOf("deleted" to JsonPrimitive(true))

        for (rec in replica.values) for (ts in rec.record.fieldTs.values) ts.asStringOrNull()?.let(receive)
        for ((rec, fields) in writes) {
            val k = key(rec.record.entityType, rec.record.id)
            val current = replica.getValue(k)
            val change = Change(rec.record.id, rec.record.entityType, rec.record.id, fields, stamp(), "")
            replica[k] = StoredRecord(Changes.apply(current.record, change), current.spaceId)
        }
    }

    // --- new ids for a copy --------------------------------------------------

    private val REFERENCES = mapOf(
        EntityTypes.AREA to emptyList(),
        EntityTypes.PROJECT to listOf("areaId"),
        EntityTypes.HEADING to listOf("projectId"),
        EntityTypes.TASK to listOf("projectId", "headingId", "areaId", "templateId"),
        EntityTypes.CHECKLIST_ITEM to listOf("taskId"),
        EntityTypes.TAG to listOf("parentId"),
    )
    private val TARGET = mapOf(
        "areaId" to EntityTypes.AREA, "projectId" to EntityTypes.PROJECT, "headingId" to EntityTypes.HEADING,
        "templateId" to EntityTypes.TASK, "taskId" to EntityTypes.TASK, "parentId" to EntityTypes.TAG,
    )

    /**
     * Every live entity gets a new id and every reference follows (§5.4),
     * before a copy is linked to another account on the same server. [ids]
     * are taken in file order (per type, each by old id). Tombstones are left
     * out; a reference to an entity not in the replica stays; timestamps stay.
     */
    fun reId(records: List<StoredRecord>, ids: List<String>): List<StoredRecord> {
        val live = records.filter { it.record.entityType in TYPES }.sortedWith(fileOrder).filter { it.record.data.boolean("deleted") != true }
        require(ids.size >= live.size) { "reId: ${live.size} ids needed" }
        val map = HashMap<String, String>()
        live.forEachIndexed { i, r -> map[key(r.record.entityType, r.record.id)] = ids[i] }
        return live.map { r ->
            val id = map.getValue(key(r.record.entityType, r.record.id))
            val data = LinkedHashMap<String, JsonElement>(r.record.data)
            data["id"] = JsonPrimitive(id)
            for (field in REFERENCES[r.record.entityType].orEmpty()) {
                val ref = (data[field] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
                data[field] = JsonPrimitive(map[key(TARGET.getValue(field), ref)] ?: ref)
            }
            (data["tagIds"] as? JsonArray)?.let { list ->
                data["tagIds"] = JsonArray(list.map { t -> t.asStringOrNull()?.let { JsonPrimitive(map[key(EntityTypes.TAG, it)] ?: it) } ?: t })
            }
            r.copy(record = Record(r.record.entityType, id, JsonObject(data), r.record.fieldTs))
        }.sortedWith(fileOrder)
    }

    /**
     * The records of a link file with new ids (§5.4): [ids] is the copy's map
     * for one account, `<entityType>:<old id>` to the new id, kept in the
     * profile for every later link to that account. A live record not in it
     * yet gets one from [newId], added to the map; the ids go to [reId] in
     * file order. A record in the map that is deleted locally since goes as
     * its tombstone under the new id, so an entity that reached the account
     * in an earlier attempt is deleted there too; other tombstones stay out.
     * References follow the whole map. The replica itself keeps its ids.
     * Send the result with tombstones ([linkFile] with `linked = true`).
     */
    fun reIdForLink(records: List<StoredRecord>, ids: MutableMap<String, String>, newId: () -> String): List<StoredRecord> {
        val ours = records.filter { it.record.entityType in TYPES }.sortedWith(fileOrder)
        val live = ours.filter { it.record.data.boolean("deleted") != true }
        val inOrder = live.map { r -> ids.getOrPut(key(r.record.entityType, r.record.id)) { newId() } }
        val renamed = reId(records, inOrder).map { renamedRefs(it, ids) }
        val tombstones = ours.filter { it.record.data.boolean("deleted") == true }.mapNotNull { r ->
            ids[key(r.record.entityType, r.record.id)]?.let { id -> renamedRefs(r.copy(record = r.record.copy(id = id, data = JsonObject(r.record.data + ("id" to JsonPrimitive(id))))), ids) }
        }
        return (renamed + tombstones).sortedWith(fileOrder)
    }

    /** [r] with every reference that is in [ids] changed to its new id. */
    private fun renamedRefs(r: StoredRecord, ids: Map<String, String>): StoredRecord {
        val data = LinkedHashMap<String, JsonElement>(r.record.data)
        for (field in REFERENCES[r.record.entityType].orEmpty()) {
            val ref = (data[field] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
            ids[key(TARGET.getValue(field), ref)]?.let { data[field] = JsonPrimitive(it) }
        }
        (data["tagIds"] as? JsonArray)?.let { list ->
            data["tagIds"] = JsonArray(list.map { t -> t.asStringOrNull()?.let { old -> ids[key(EntityTypes.TAG, old)]?.let { JsonPrimitive(it) } } ?: t })
        }
        return r.copy(record = r.record.copy(data = JsonObject(data)))
    }

    /**
     * The ids a link file of [records] names, as `<entityType>:<id>` (§6):
     * with a map ([ids], a copy linked to another account) every new id in
     * it plus one for each live record, else the live records' ids and, when
     * [withTombstones], the deleted ones'.
     */
    fun idsInLinkFile(records: List<StoredRecord>, ids: Map<String, String>?, withTombstones: Boolean): Set<String> {
        val ours = records.filter { it.record.entityType in TYPES }
        if (ids != null) return ids.map { (k, v) -> k.substringBefore(':') + ":" + v }.toHashSet()
        return ours.filter { withTombstones || it.record.data.boolean("deleted") != true }.mapTo(HashSet()) { key(it.record.entityType, it.record.id) }
    }

    /** A replica record as the conformance cases write it: `{entityType, id, spaceId, data, fieldTs}`. */
    fun recordJson(r: StoredRecord): JsonObject = jsonObjectOf(
        "entityType" to JsonPrimitive(r.record.entityType),
        "id" to JsonPrimitive(r.record.id),
        "spaceId" to (r.spaceId?.let { JsonPrimitive(it) } ?: JsonNull),
        "data" to r.record.data,
        "fieldTs" to r.record.fieldTs,
    )

    fun recordFromJson(json: JsonElement?): StoredRecord? {
        val o = json as? JsonObject ?: return null
        val record = Record.fromJson(o) ?: return null
        return StoredRecord(record, o.string("spaceId"))
    }
}

/**
 * Tags with the same name become one (standalone.md §4.2): the oldest
 * (`createdAt`, then id) stays. Merging two parents can make their children
 * equal too, so it repeats until stable. Port of tagCleanup.ts.
 */
object TagCleanup {
    data class Row(val id: String, val title: String, val parentId: String?, val createdAt: String)

    /** [updates]: tags that stay but change (title, parentId); [merged]: removed tag id to the tag that stays. */
    data class Plan(val updates: Map<String, JsonObject>, val merged: Map<String, String>)

    fun plan(tags: List<Row>): Plan {
        val merged = LinkedHashMap<String, String>()
        fun keeperOf(id: String): String {
            var current = id
            while (true) current = merged[current] ?: return current
        }
        val ordered = tags.sortedWith(compareBy<Row>({ it.createdAt }, { it.id }))
        var changed = true
        while (changed) {
            changed = false
            val seen = HashMap<String, String>()
            for (tag in ordered) {
                if (tag.id in merged) continue
                val title = Tags.normalize(tag.title)
                if (title.isEmpty()) continue
                val k = (tag.parentId?.let(::keeperOf) ?: "") + "\u0000" + title
                val keeper = seen[k]
                if (keeper != null) {
                    merged[tag.id] = keeper
                    changed = true
                } else {
                    seen[k] = tag.id
                }
            }
        }
        val updates = LinkedHashMap<String, JsonObject>()
        for (tag in tags) {
            if (tag.id in merged) continue
            val fields = LinkedHashMap<String, JsonElement>()
            val title = Tags.normalize(tag.title)
            if (title.isNotEmpty() && title != tag.title) fields["title"] = JsonPrimitive(title)
            if (tag.parentId != null && tag.parentId in merged) {
                val parent = keeperOf(tag.parentId)
                fields["parentId"] = if (parent == tag.id) JsonNull else JsonPrimitive(parent)
            }
            if (fields.isNotEmpty()) updates[tag.id] = JsonObject(fields)
        }
        for (id in merged.keys.toList()) merged[id] = keeperOf(id)
        return Plan(updates, merged)
    }
}
