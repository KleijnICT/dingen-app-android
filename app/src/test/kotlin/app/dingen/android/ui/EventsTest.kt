package app.dingen.android.ui

import app.dingen.android.data.CalendarDays
import app.dingen.core.parseJson
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class EventsTest {
    // The example answer of api.md 2.2, with a second calendar in another area.
    private val answer = parseJson(
        """
        {"timezone":"Europe/Amsterdam",
         "calendars":[{"id":"C1","name":"Office","color":null,"areaId":"WORK"},{"id":"C2","name":"Home","color":"green","areaId":null},{"id":"C3","name":"Gone","color":null,"areaId":"DELETED"}],
         "events":[
          {"id":"C1:standup:x","calendarId":"C1","title":"Stand-up","location":"Room 1","allDay":false,"startDate":"2026-11-12","endDate":"2026-11-12","startTime":"09:00","endTime":"10:00","start":"2026-11-12T08:00:00.000Z","end":"2026-11-12T09:00:00.000Z"},
          {"id":"C2:trip:y","calendarId":"C2","title":"Trip","location":null,"allDay":true,"startDate":"2026-11-13","endDate":"2026-11-15","startTime":null,"endTime":null,"start":"2026-11-13T00:00:00.000Z","end":"2026-11-16T00:00:00.000Z"},
          {"id":"C3:z","calendarId":"C3","title":"Old","location":null,"allDay":true,"startDate":"2026-11-13","endDate":"2026-11-13","startTime":null,"endTime":null,"start":"2026-11-13T00:00:00.000Z","end":"2026-11-14T00:00:00.000Z"}
         ],
         "failed":[]}
        """,
    ) as JsonObject

    @Test
    fun parsesTheAnswer() {
        val days = CalendarDays.parse(answer, "2026-11-12", "2026-11-26")
        assertEquals("Europe/Amsterdam", days.timezone)
        assertEquals(3, days.events.size)
        assertEquals("Room 1", days.events[0].location)
        assertEquals("2026-11-15", days.events[1].endDate)
        assertEquals("WORK", days.calendars[0].areaId)
    }

    @Test
    fun areaFilterHidesCalendarsOfOtherExistingAreas() {
        val days = CalendarDays.parse(answer, "", "")
        val exists = { id: String -> id != "DELETED" }
        assertEquals(listOf("C1:standup:x", "C2:trip:y", "C3:z"), eventsForArea(days, null, exists).map { it.id })
        assertEquals(listOf("C1:standup:x", "C2:trip:y", "C3:z"), eventsForArea(days, "WORK", exists).map { it.id })
        assertEquals(listOf("C2:trip:y", "C3:z"), eventsForArea(days, "HOME", exists).map { it.id })
    }
}
