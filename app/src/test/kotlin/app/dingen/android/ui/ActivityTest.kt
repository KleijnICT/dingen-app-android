package app.dingen.android.ui

import app.dingen.core.parseJson
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class ActivityTest {
    @Test
    fun queriesFollowTheFilters() {
        assertEquals("/api/activity?limit=50", ActivityFilters.query("all", null, "all", "2026-11-26", null))
        assertEquals(
            "/api/activity?limit=50&kinds=updated%2Creopened%2Cmoved&actor=agent%3AX&before=812",
            ActivityFilters.query("updated", "agent:X", "all", "2026-11-26", 812),
        )
        assertEquals("2026-11-20T00:00:00Z", ActivityFilters.sinceFor("week", "2026-11-26", ZoneOffset.UTC))
        assertEquals("2026-11-26T00:00:00Z", ActivityFilters.sinceFor("today", "2026-11-26", ZoneOffset.UTC))
    }

    @Test
    fun readsALine() {
        val line = ActivityLine.of(
            parseJson(
                """{"seq":3,"at":"2026-11-26T11:03:23.370Z","actor":"agent:A","kind":"updated","entityType":"task","entityId":"T",
                "title":"Write the API spec","container":{"type":"area","id":"W","title":"Work"},
                "fields":[{"field":"title","from":"Write the spec","to":"Write the API spec"},{"field":"notes","from":null,"to":null}]}""",
            ) as JsonObject,
        )!!
        assertEquals(3L, line.seq)
        assertEquals("Work", line.container)
        assertEquals(listOf("title", "notes"), line.fields.map { it.first })
    }
}
