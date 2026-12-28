package app.dingen.core

import app.dingen.core.sync.StoredRecord
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A back-up in a file (standalone.md §4): the export format of api.md §5.9,
 * written from a replica without a server.
 */
object Backup {
    const val FORMAT = "dingen-export"
    const val VERSION = 3

    /** The entity types in the order of the file. */
    val TYPES = listOf(
        EntityTypes.AREA, EntityTypes.PROJECT, EntityTypes.HEADING,
        EntityTypes.TASK, EntityTypes.CHECKLIST_ITEM, EntityTypes.TAG,
    )

    /**
     * The export file of a stand-alone replica: one personal space
     * ([spaceId]), and per type the live (not deleted) records sorted by id,
     * each `{id, spaceId, data, fieldTs}` with `fieldTs` for every field
     * except `id`. Records of another space are written in [spaceId]: stand-
     * alone there is only one space.
     */
    fun exportFile(records: List<StoredRecord>, spaceId: String, appVersion: String, exportedAt: String): JsonObject {
        val byType = records.map { it.record }
            .filter { it.entityType in TYPES && it.data.boolean("deleted") != true && Entities.isComplete(it.entityType, it.data) }
            .groupBy { it.entityType }
        val entities = JsonObject(
            TYPES.associateWith { type ->
                JsonArray(
                    byType[type].orEmpty().sortedBy { it.id }.map { r ->
                        jsonObjectOf(
                            "id" to JsonPrimitive(r.id),
                            "spaceId" to JsonPrimitive(spaceId),
                            "data" to JsonObject(r.data + ("id" to JsonPrimitive(r.id))),
                            "fieldTs" to JsonObject(r.fieldTs.filterKeys { it != "id" }),
                        )
                    },
                )
            },
        )
        return jsonObjectOf(
            "format" to JsonPrimitive(FORMAT),
            "version" to JsonPrimitive(VERSION),
            "appVersion" to JsonPrimitive(appVersion),
            "exportedAt" to JsonPrimitive(exportedAt),
            "spaces" to JsonArray(listOf(jsonObjectOf("id" to JsonPrimitive(spaceId), "kind" to JsonPrimitive("personal")))),
            "entities" to entities,
        )
    }

    /** The file name of an export made on [date] (`YYYY-MM-DD`). */
    fun fileName(date: String): String = "dingen-export-$date.json"
}
