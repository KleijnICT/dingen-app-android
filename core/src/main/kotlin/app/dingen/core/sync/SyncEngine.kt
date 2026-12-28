package app.dingen.core.sync

import app.dingen.core.Account
import app.dingen.core.Area
import app.dingen.core.Change
import app.dingen.core.Changes
import app.dingen.core.ChecklistItem
import app.dingen.core.Cursor
import app.dingen.core.Cursors
import app.dingen.core.Entities
import app.dingen.core.EntityTypes
import app.dingen.core.Heading
import app.dingen.core.HlcClock
import app.dingen.core.Ids
import app.dingen.core.Project
import app.dingen.core.Protocol
import app.dingen.core.Record
import app.dingen.core.Tag
import app.dingen.core.Tags
import app.dingen.core.Task
import app.dingen.core.Write
import app.dingen.core.array
import app.dingen.core.asLongOrNull
import app.dingen.core.asObjectOrNull
import app.dingen.core.asStringOrNull
import app.dingen.core.boolean
import app.dingen.core.jsonObjectOf
import app.dingen.core.obj
import app.dingen.core.parseJsonOrNull
import app.dingen.core.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.locks.ReentrantLock

/** How a sync round ended. */
sealed interface SyncOutcome {
    /** Pushed and pulled; the replica is up to date. */
    data object Synced : SyncOutcome

    /** Another round was running; it will run once more to pick up this request. */
    data object AlreadyRunning : SyncOutcome

    /** 401: the session ended. Sync stops until the user signs in again; queue and replica are kept. */
    data object SignedOut : SyncOutcome

    /** 426: this client speaks a protocol the server no longer accepts. Sync stops until the app is updated. */
    data class ClientOutdated(val message: String?) : SyncOutcome

    /** The server could not be reached or answered 5xx. Everything is kept; try again later. */
    data class Offline(val detail: String) : SyncOutcome

    /** The server refused the push (403, or a malformed batch). The queue is kept. */
    data class Refused(val status: Int, val code: String?) : SyncOutcome

    /** An answer this client cannot read. Nothing of it was applied. */
    data class Failed(val detail: String) : SyncOutcome
}

/** A space the user is a member of (protocol.md section 6). */
data class Space(val id: String, val kind: String, val level: String) {
    val canEdit: Boolean get() = level == "edit" || level == "manage"
}

/**
 * The client algorithm of protocol.md section 8 over a [ReplicaStore] and a
 * [DingenApi]: local edits go into the replica and the queue in one
 * transaction; a sync round pushes the queue and pulls what is new.
 *
 * All methods block; call them off the main thread.
 *
 * [clientVersion] identifies this build. After a 426 the engine does not
 * sync again until it runs with another version.
 */
class SyncEngine(
    private val store: ReplicaStore,
    private val api: DingenApi,
    private val clientVersion: String,
    /**
     * A stand-alone replica (standalone.md §2): the local personal space of
     * every record. Edits are applied with their timestamps as with a
     * server, but nothing is queued or sent, and [sync] does nothing.
     */
    val localSpaceId: String? = null,
    private val wallClock: () -> Long = System::currentTimeMillis,
) {
    /** Whether this replica works without a server. */
    val standalone: Boolean get() = localSpaceId != null

    val clientId: String
    private val clock: HlcClock
    private val roundLock = ReentrantLock()

    @Volatile
    private var followUp = false

    init {
        // Start-up (8.2): load or make the client id, drop what this client
        // cannot send, and bring the clock past everything in the replica.
        clientId = store.transaction {
            meta(META_CLIENT_ID)?.takeIf { Ids.isClientId(it) } ?: Ids.clientId().also { setMeta(META_CLIENT_ID, it) }
        }
        clock = HlcClock(clientId, wallClock)
        store.transaction {
            for (stored in records()) {
                if (!EntityTypes.isKnown(stored.record.entityType)) {
                    removeRecord(stored.record.entityType, stored.record.id)
                } else {
                    receiveAll(stored.record)
                }
            }
            val unknown = queue().filter { !EntityTypes.isKnown(it.entityType) }.map { it.id }
            if (unknown.isNotEmpty()) removeQueued(unknown)
            // An updated app may sync again after a 426.
            if (meta(META_OUTDATED) != null && meta(META_OUTDATED) != clientVersion) setMeta(META_OUTDATED, null)
        }
    }

    private fun receiveAll(record: Record) {
        for (ts in record.fieldTs.values) ts.asStringOrNull()?.let { clock.receive(it) }
    }

    // --- Reading -----------------------------------------------------------

    /** Every record with its space, tombstones included (for a back-up file). */
    fun storedRecords(): List<StoredRecord> = store.transaction { records() }

    /** Whether the replica holds any live entity (standalone.md §5.3, step 2). */
    fun hasLiveData(): Boolean = store.transaction {
        records().any { it.record.entityType in app.dingen.core.Backup.TYPES && it.record.data.boolean("deleted") != true }
    }

    /**
     * New ids for a stand-alone copy (standalone.md §5.4): every live entity
     * gets one, every reference follows, tombstones go. One transaction.
     */
    fun reIdLocal(newId: () -> String = { Ids.ulid(wallClock()) }) {
        val space = checkNotNull(localSpaceId)
        store.transaction {
            val all = records()
            val live = all.count { it.record.entityType in app.dingen.core.Backup.TYPES && it.record.data.boolean("deleted") != true }
            val out = app.dingen.core.Backup.reId(all, List(live) { newId() })
            for (r in all) removeRecord(r.record.entityType, r.record.id)
            for (r in out) putRecord(StoredRecord(r.record, space))
        }
    }

    /**
     * Reads an export file into a stand-alone replica (standalone.md §4.2),
     * in one transaction: a refused file changes nothing. Afterwards the
     * clock is past every timestamp of the replica, so a later edit wins.
     */
    fun importFile(file: kotlinx.serialization.json.JsonElement?): app.dingen.core.Backup.ImportResult {
        val space = checkNotNull(localSpaceId) { "import into a replica with a server goes through the server" }
        return store.transaction {
            val result = app.dingen.core.Backup.importFile(records(), file, space, clock::receive, clock::now)
            if (result is app.dingen.core.Backup.ImportResult.Ok) {
                for (stored in result.records) {
                    receiveAll(stored.record)
                    putRecord(stored)
                }
            }
            result
        }
    }

    /**
     * The replica as the views and actions need it. Records that do not
     * carry every required field of their type are left out: they are
     * fragments (changes to an entity this replica never received whole).
     */
    fun account(): Account {
        val records = store.transaction { records() }
        val areas = ArrayList<Area>()
        val projects = ArrayList<Project>()
        val headings = ArrayList<Heading>()
        val tasks = ArrayList<Task>()
        val checklist = ArrayList<ChecklistItem>()
        val tags = ArrayList<Tag>()
        for (stored in records) {
            val type = stored.record.entityType
            val data = stored.record.data
            if (!Entities.isComplete(type, data)) continue
            when (type) {
                EntityTypes.AREA -> areas += Area(data)
                EntityTypes.PROJECT -> projects += Project(data)
                EntityTypes.HEADING -> headings += Heading(data)
                EntityTypes.TASK -> tasks += Task(data)
                EntityTypes.CHECKLIST_ITEM -> checklist += ChecklistItem(data)
                EntityTypes.TAG -> tags += Tag(data)
            }
        }
        return Account(areas, projects, headings, tasks, checklist, tags)
    }

    /**
     * The wall time (milliseconds since the epoch) of the last change of
     * [field] per entity of [entityType], from the per-field timestamps
     * (protocol.md §3). "New in Today" needs it for `when`.
     */
    fun fieldWallTimes(entityType: String, field: String): Map<String, Long> =
        store.transaction { records() }
            .filter { it.record.entityType == entityType }
            .mapNotNull { stored ->
                val ts = stored.record.fieldTs[field].asStringOrNull() ?: return@mapNotNull null
                val wall = app.dingen.core.Hlc.parse(ts)?.wall ?: return@mapNotNull null
                stored.record.id to wall
            }
            .toMap()

    fun cursor(): Cursor = store.transaction { loadCursor() }

    fun spaces(): List<Space> = store.transaction { loadSpaces() }

    fun queueSize(): Int = store.transaction { queueSize() }

    /** The moment of the last successful round, in milliseconds since the epoch, or null. */
    fun lastSyncedAt(): Long? = store.transaction { meta(META_LAST_SYNC)?.toLongOrNull() }

    /** True after a 426 with this build: the app must be updated before it syncs again. */
    fun isOutdated(): Boolean = store.transaction { meta(META_OUTDATED) == clientVersion }

    private fun ReplicaTransaction.loadCursor(): Cursor =
        meta(META_CURSOR)?.let { Cursors.parse(it) } ?: emptyMap()

    private fun ReplicaTransaction.loadSpaces(): List<Space> =
        (meta(META_SPACES)?.let { parseJsonOrNull(it) } as? JsonArray)?.mapNotNull { parseSpace(it) } ?: emptyList()

    private fun parseSpace(json: JsonElement): Space? {
        val obj = json.asObjectOrNull() ?: return null
        return Space(obj.string("id") ?: return null, obj.string("kind") ?: "shared", obj.string("level") ?: "read")
    }

    // --- Local edits (8.3) -------------------------------------------------

    /**
     * The `fieldTs` of a record (protocol.md 4.3), for the rule that reads
     * it: reopening an instance of a repeating task (entities.md 9.2).
     */
    fun fieldTs(entityType: String, id: String): JsonObject? =
        store.transaction { record(entityType, id)?.record?.fieldTs }

    /**
     * Applies the writes of an action to the replica and queues them, in one
     * transaction. A new entity goes to [spaceId] when given; otherwise the
     * server places it with its container or in the personal space.
     */
    fun apply(writes: List<Write>, spaceId: String? = null): List<Change> {
        if (writes.isEmpty()) return emptyList()
        return store.transaction {
            writes.map { write ->
                val (entityId, fields) = when (write) {
                    is Write.Create -> write.id to JsonObject(write.entity.filterKeys { it != "id" })
                    is Write.Update -> write.entityId to write.fields
                }
                require(EntityTypes.isKnown(write.entityType)) { "unknown entity type: ${write.entityType}" }
                var sent = normalize(write.entityType, fields)
                if (localSpaceId != null) {
                    // Stand-alone: the full state is the source, not a queue (standalone.md §2.3).
                    val change = Change(Ids.ulid(wallClock()), write.entityType, entityId, sent, clock.now(), clientId)
                    val existing = record(write.entityType, entityId)
                    putRecord(StoredRecord(Changes.apply(existing?.record, change), existing?.spaceId ?: localSpaceId))
                    return@map change
                }
                if (write is Write.Create && spaceId != null) {
                    sent = JsonObject(sent + ("spaceId" to JsonPrimitive(spaceId)))
                }
                val change = Change(Ids.ulid(wallClock()), write.entityType, entityId, sent, clock.now(), clientId)
                val existing = record(write.entityType, entityId)
                val record = Changes.apply(existing?.record, change)
                // A new record has no space until the server says where it
                // went (`placed`); until then it counts as the space asked for.
                putRecord(StoredRecord(record, existing?.spaceId ?: spaceId))
                enqueue(change)
                change
            }
        }
    }

    /** The server stores tag titles normalized under the client's timestamp, so the client must do the same (9.2). */
    private fun normalize(entityType: String, fields: JsonObject): JsonObject {
        if (entityType != EntityTypes.TAG) return fields
        val title = fields.string("title") ?: return fields
        return JsonObject(fields + ("title" to JsonPrimitive(Tags.normalize(title))))
    }

    // --- A sync round (8.4) ------------------------------------------------

    /**
     * Pushes the queue, then pulls. At most one round runs at a time; a
     * request while one runs makes that round run once more.
     */
    fun sync(): SyncOutcome {
        // Stand-alone there is no server: nothing to send or fetch.
        if (localSpaceId != null) return SyncOutcome.Synced
        if (!roundLock.tryLock()) {
            followUp = true
            return SyncOutcome.AlreadyRunning
        }
        try {
            var outcome: SyncOutcome
            do {
                followUp = false
                outcome = round()
            } while (followUp && outcome == SyncOutcome.Synced)
            return outcome
        } finally {
            roundLock.unlock()
        }
    }

    private fun round(): SyncOutcome {
        if (isOutdated()) return SyncOutcome.ClientOutdated(null)
        push()?.let { return it }
        pull()?.let { return it }
        store.transaction { setMeta(META_LAST_SYNC, wallClock().toString()) }
        return SyncOutcome.Synced
    }

    private fun failure(error: ApiError): SyncOutcome = when (error) {
        is ApiError.Network -> SyncOutcome.Offline(error.cause.message ?: error.cause.javaClass.simpleName)
        is ApiError.Malformed -> SyncOutcome.Failed(error.detail)
        is ApiError.Http -> when {
            error.status == 401 -> SyncOutcome.SignedOut
            error.status == 426 -> {
                // Stop syncing until the app is updated; the queue is kept.
                store.transaction { setMeta(META_OUTDATED, clientVersion) }
                SyncOutcome.ClientOutdated(error.body?.string("message"))
            }
            error.status >= 500 -> SyncOutcome.Offline("the server answered ${error.status}")
            else -> SyncOutcome.Refused(error.status, error.code)
        }
    }

    /** Push (8.5). Null when the queue is empty or was sent. */
    private fun push(): SyncOutcome? {
        while (true) {
            val (batch, cursor) = store.transaction { queue(Protocol.MAX_PUSH_CHANGES) to loadCursor() }
            if (batch.isEmpty()) return null
            when (val result = api.push(batch, cursor)) {
                is ApiResult.Ok -> store.transaction {
                    removeQueued(batch.map { it.id })
                    for (placed in result.value.array("placed") ?: emptyList()) {
                        val obj = placed.asObjectOrNull() ?: continue
                        val type = obj.string("entityType") ?: continue
                        val id = obj.string("id") ?: continue
                        val space = obj.string("spaceId") ?: continue
                        // Entries for records not known locally arrive with the pull.
                        record(type, id)?.let { putRecord(it.copy(spaceId = space)) }
                    }
                    Cursors.fromJson(result.value["cursor"])?.let { saveCursor(Cursors.merge(loadCursor(), it)) }
                }
                is ApiResult.Failed -> {
                    val error = result.error
                    if (error is ApiError.Http && error.status == 400 && error.code == "invalid_changes") {
                        // The listed changes will never be accepted. Leaving
                        // one at the head of the queue would block it for good.
                        val sent = batch.map { it.id }.toSet()
                        val refused = (error.body?.array("problems") ?: emptyList())
                            .mapNotNull { it.asObjectOrNull()?.string("changeId") }
                            .filter { it in sent }
                        if (refused.isEmpty()) return SyncOutcome.Refused(error.status, error.code)
                        store.transaction { removeQueued(refused) }
                        continue
                    }
                    return failure(error)
                }
            }
        }
    }

    private fun ReplicaTransaction.saveCursor(cursor: Cursor) {
        setMeta(META_CURSOR, Cursors.toJson(cursor).toString())
    }

    /** Pull (8.6): page by page, each page and its cursor stored in one transaction. */
    private fun pull(): SyncOutcome? {
        var cursor = cursor()
        while (true) {
            val answer = when (val result = api.pull(cursor)) {
                is ApiResult.Ok -> result.value
                is ApiResult.Failed -> return failure(result.error)
            }
            val next = Cursors.fromJson(answer["cursor"]) ?: return SyncOutcome.Failed("the pull answer has no cursor")
            val spaces = answer.array("spaces")?.map { it.asObjectOrNull() ?: return SyncOutcome.Failed("a space is not an object") }
                ?: return SyncOutcome.Failed("the pull answer has no spaces")
            val removed = answer.array("removed")?.mapNotNull { it.asStringOrNull() } ?: emptyList()
            store.transaction {
                applyPull(spaces, removed)
                // The returned cursor replaces the local one.
                saveCursor(next)
            }
            cursor = next
            if (answer.boolean("hasMore") != true) return null
        }
    }

    /** Applying a pull answer (8.7), in the order the protocol gives. */
    private fun ReplicaTransaction.applyPull(spaces: List<JsonObject>, removed: List<String>) {
        val personal = spaces.firstOrNull { it.string("kind") == "personal" }?.string("id")
            ?: loadSpaces().firstOrNull { it.kind == "personal" }?.id

        // 1. Spaces to drop: the removed ones, and every space that comes whole.
        val snapshots = spaces.filter { it["entities"] is JsonArray }
        val dropped = removed.toSet() + snapshots.mapNotNull { it.string("id") }
        val replaced = replaceSpaces(dropped, personal) { put ->
            for (space in snapshots) {
                val spaceId = space.string("id") ?: continue
                for (entity in space.array("entities") ?: emptyList()) put(entity, spaceId)
            }
        }
        reapplyQueued(replaced)

        // 5. Changes. A change never moves a record: an existing record
        // keeps its space, a new one gets the space of this entry.
        for (space in spaces) {
            val spaceId = space.string("id") ?: continue
            for (json in space.array("changes") ?: emptyList()) {
                val change = Change.fromJson(json) ?: continue
                clock.receive(change.ts)
                if (!EntityTypes.isKnown(change.entityType)) continue
                val existing = record(change.entityType, change.entityId)
                putRecord(StoredRecord(Changes.apply(existing?.record, change), existing?.spaceId ?: spaceId))
            }
        }
        // 6. Arrivals: the whole record as it is now, wherever it lived.
        for (space in spaces) {
            val spaceId = space.string("id") ?: continue
            for (json in space.array("arrived") ?: emptyList()) {
                val record = Record.fromJson(json) ?: continue
                if (!EntityTypes.isKnown(record.entityType)) continue
                receiveAll(record)
                putRecord(StoredRecord(record, spaceId))
            }
        }
        // 7. Departures.
        for (space in spaces) {
            for (json in space.array("left") ?: emptyList()) {
                val key = json.asObjectOrNull() ?: continue
                removeRecord(key.string("entityType") ?: continue, key.string("id") ?: continue)
            }
        }

        val known = spaces.mapNotNull { space ->
            val id = space.string("id") ?: return@mapNotNull null
            jsonObjectOf(
                "id" to JsonPrimitive(id),
                "kind" to JsonPrimitive(space.string("kind") ?: "shared"),
                "level" to JsonPrimitive(space.string("level") ?: "read"),
            )
        }
        setMeta(META_SPACES, JsonArray(known).toString())
    }

    /**
     * Steps 2 and 3 of 8.7: empties the [dropped] spaces, except records
     * with unsent changes, then lets [fill] put the records that come whole.
     * Returns the keys of the records that were put.
     */
    private fun ReplicaTransaction.replaceSpaces(
        dropped: Set<String>,
        personal: String?,
        fill: (put: (JsonElement, String) -> Unit) -> Unit,
    ): Set<Pair<String, String>> {
        if (dropped.isNotEmpty()) {
            val queued = queue().mapTo(HashSet()) { it.entityType to it.entityId }
            for (stored in records()) {
                // A record without a space counts as living in the personal space.
                val space = stored.spaceId ?: personal
                val key = stored.record.entityType to stored.record.id
                if (space in dropped && key !in queued) removeRecord(key.first, key.second)
            }
        }
        val replaced = HashSet<Pair<String, String>>()
        fill { json, spaceId ->
            val record = Record.fromJson(json)
            // Entity types this client does not know are ignored (1.3).
            if (record != null && EntityTypes.isKnown(record.entityType)) {
                receiveAll(record)
                putRecord(StoredRecord(record, spaceId))
                replaced += record.entityType to record.id
            }
        }
        return replaced
    }

    /** Step 4 of 8.7: unsent changes go on top of records that were just replaced, so local edits stay visible. */
    private fun ReplicaTransaction.reapplyQueued(replaced: Set<Pair<String, String>>) {
        if (replaced.isEmpty()) return
        for (change in queue()) {
            if ((change.entityType to change.entityId) !in replaced) continue
            val existing = record(change.entityType, change.entityId) ?: continue
            putRecord(existing.copy(record = Changes.apply(existing.record, change)))
        }
    }

    /**
     * Replaces the replica with `GET /api/sync/snapshot` (7.4) and continues
     * from its cursor. The queue is pushed first and survives, as in a pull
     * that brings whole spaces.
     */
    fun syncFromSnapshot(): SyncOutcome {
        roundLock.lock()
        try {
            if (isOutdated()) return SyncOutcome.ClientOutdated(null)
            push()?.let { return it }
            val answer = when (val result = api.snapshot()) {
                is ApiResult.Ok -> result.value
                is ApiResult.Failed -> return failure(result.error)
            }
            val cursor = Cursors.fromJson(answer["cursor"]) ?: return SyncOutcome.Failed("the snapshot has no cursor")
            val spaces = answer.array("spaces")?.mapNotNull { parseSpace(it) } ?: return SyncOutcome.Failed("the snapshot has no spaces")
            val entities = answer.array("entities") ?: return SyncOutcome.Failed("the snapshot has no entities")
            store.transaction {
                val personal = spaces.firstOrNull { it.kind == "personal" }?.id
                // Spaces of the old cursor that are not in the snapshot are gone as well.
                val dropped = spaces.mapTo(HashSet()) { it.id } + loadCursor().keys
                val replaced = replaceSpaces(dropped, personal) { put ->
                    for (entity in entities) {
                        val spaceId = entity.asObjectOrNull()?.string("spaceId") ?: continue
                        put(entity, spaceId)
                    }
                }
                reapplyQueued(replaced)
                setMeta(
                    META_SPACES,
                    JsonArray(
                        spaces.map {
                            jsonObjectOf("id" to JsonPrimitive(it.id), "kind" to JsonPrimitive(it.kind), "level" to JsonPrimitive(it.level))
                        },
                    ).toString(),
                )
                saveCursor(cursor)
            }
            // Changes made while the snapshot was taken come with a pull.
            pull()?.let { return it }
            store.transaction { setMeta(META_LAST_SYNC, wallClock().toString()) }
            return SyncOutcome.Synced
        } finally {
            roundLock.unlock()
        }
    }

    companion object {
        const val META_CLIENT_ID = "clientId"
        const val META_CURSOR = "cursor"
        const val META_SPACES = "spaces"
        const val META_OUTDATED = "outdated"
        const val META_LAST_SYNC = "lastSyncedAt"
    }
}
