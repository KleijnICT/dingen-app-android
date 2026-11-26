package app.dingen.storage

import app.cash.sqldelight.db.SqlDriver
import app.dingen.core.Change
import app.dingen.core.Record
import app.dingen.core.parseJsonOrNull
import app.dingen.core.sync.ReplicaStore
import app.dingen.core.sync.ReplicaTransaction
import app.dingen.core.sync.StoredRecord
import app.dingen.storage.db.ReplicaDatabase
import kotlinx.serialization.json.JsonObject

/**
 * The replica in SQLite, through SQLDelight. The driver decides where the
 * database lives: a file on Android, a file or memory on the JVM.
 *
 * Records, the queue and the cursor are written inside one SQLite
 * transaction per [transaction] call, so a crash never leaves an edit that
 * is visible but not queued, or the reverse (protocol.md 8.1).
 */
class SqlReplicaStore(driver: SqlDriver) : ReplicaStore {
    private val database = ReplicaDatabase(driver)
    private val queries = database.replicaQueries

    @Synchronized
    override fun <T> transaction(block: ReplicaTransaction.() -> T): T =
        database.transactionWithResult { tx.block() }

    private val tx = object : ReplicaTransaction {
        override fun meta(key: String): String? = queries.selectMeta(key).executeAsOneOrNull()

        override fun setMeta(key: String, value: String?) {
            if (value == null) queries.deleteMeta(key) else queries.upsertMeta(key, value)
        }

        override fun records(): List<StoredRecord> =
            queries.selectRecords().executeAsList().mapNotNull { stored(it.entityType, it.id, it.spaceId, it.data_, it.fieldTs) }

        override fun record(entityType: String, id: String): StoredRecord? =
            queries.selectRecord(entityType, id).executeAsOneOrNull()
                ?.let { stored(it.entityType, it.id, it.spaceId, it.data_, it.fieldTs) }

        override fun putRecord(record: StoredRecord) {
            val r = record.record
            queries.upsertRecord(r.entityType, r.id, record.spaceId, r.data.toString(), r.fieldTs.toString())
        }

        override fun removeRecord(entityType: String, id: String) {
            queries.deleteRecord(entityType, id)
        }

        override fun queue(limit: Int): List<Change> =
            queries.selectQueue(limit.toLong()).executeAsList().mapNotNull { Change.fromJson(parseJsonOrNull(it)) }

        override fun queueSize(): Int = queries.countQueue().executeAsOne().toInt()

        override fun enqueue(change: Change) {
            queries.insertQueued(change.id, change.entityType, change.entityId, change.toJson().toString())
        }

        override fun removeQueued(changeIds: Collection<String>) {
            for (id in changeIds) queries.deleteQueued(id)
        }
    }

    private fun stored(entityType: String, id: String, spaceId: String?, data: String, fieldTs: String): StoredRecord? {
        val dataJson = parseJsonOrNull(data) as? JsonObject ?: return null
        val tsJson = parseJsonOrNull(fieldTs) as? JsonObject ?: return null
        return StoredRecord(Record(entityType, id, dataJson, tsJson), spaceId)
    }

    companion object {
        /** The schema, for the driver to create or migrate the database with. */
        val Schema get() = ReplicaDatabase.Schema
    }
}
