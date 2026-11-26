package app.dingen.core.sync

import app.dingen.core.Change
import app.dingen.core.Record

/** A record with the space it lives in. A null [spaceId] counts as the personal space. */
data class StoredRecord(val record: Record, val spaceId: String?)

/**
 * The durable state of one replica (protocol.md 8.1): the records, the
 * queue of unsent changes in the order they were made, and small values
 * such as the client id and the cursor.
 *
 * A replica belongs to one user on one server.
 */
interface ReplicaStore {
    /** Runs [block] in one local transaction: all of it is stored, or none. */
    fun <T> transaction(block: ReplicaTransaction.() -> T): T
}

interface ReplicaTransaction {
    fun meta(key: String): String?
    fun setMeta(key: String, value: String?)

    fun records(): List<StoredRecord>
    fun record(entityType: String, id: String): StoredRecord?
    fun putRecord(record: StoredRecord)
    fun removeRecord(entityType: String, id: String)

    /** The first [limit] queued changes, oldest first. */
    fun queue(limit: Int = Int.MAX_VALUE): List<Change>
    fun queueSize(): Int
    fun enqueue(change: Change)
    fun removeQueued(changeIds: Collection<String>)
}

/** A replica that lives in memory, for tests. */
class InMemoryReplicaStore : ReplicaStore {
    private var meta = LinkedHashMap<String, String>()
    private var records = LinkedHashMap<Pair<String, String>, StoredRecord>()
    private var queue = ArrayList<Change>()

    @Synchronized
    override fun <T> transaction(block: ReplicaTransaction.() -> T): T {
        val metaBefore = LinkedHashMap(meta)
        val recordsBefore = LinkedHashMap(records)
        val queueBefore = ArrayList(queue)
        try {
            return tx.block()
        } catch (e: Throwable) {
            meta = metaBefore
            records = recordsBefore
            queue = queueBefore
            throw e
        }
    }

    private val tx = object : ReplicaTransaction {
        override fun meta(key: String): String? = meta[key]

        override fun setMeta(key: String, value: String?) {
            if (value == null) meta.remove(key) else meta[key] = value
        }

        override fun records(): List<StoredRecord> = records.values.toList()

        override fun record(entityType: String, id: String): StoredRecord? = records[entityType to id]

        override fun putRecord(record: StoredRecord) {
            records[record.record.entityType to record.record.id] = record
        }

        override fun removeRecord(entityType: String, id: String) {
            records.remove(entityType to id)
        }

        override fun queue(limit: Int): List<Change> = queue.take(limit)

        override fun queueSize(): Int = queue.size

        override fun enqueue(change: Change) {
            queue.add(change)
        }

        override fun removeQueued(changeIds: Collection<String>) {
            val ids = changeIds.toSet()
            queue.removeAll { it.id in ids }
        }
    }
}
