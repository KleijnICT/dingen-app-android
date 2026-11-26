package app.dingen.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.CalendarDays
import app.dingen.android.data.CalendarInfo
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.CalendarEvent
import app.dingen.core.TodayRules

/**
 * The events of the calendars that Today's area filter lets through: with
 * an area chosen, events of calendars that belong to another (existing)
 * area are hidden; calendars without an area always show (the web app's
 * `filterEventsByArea`).
 */
fun eventsForArea(days: CalendarDays, areaId: String?, areaExists: (String) -> Boolean): List<CalendarEvent> {
    if (areaId == null) return days.events
    val other = days.calendars.filter { it.areaId != null && it.areaId != areaId && areaExists(it.areaId) }.map { it.id }.toSet()
    return if (other.isEmpty()) days.events else days.events.filter { it.calendarId !in other }
}

/** One appointment: the time (or "all day"), the title and the place, with the calendar's colour. */
@Composable
fun EventRow(event: CalendarEvent, date: String, calendar: CalendarInfo?) {
    val colors = DingenTheme.colors
    val span = TodayRules.eventSpan(event, date)
    val time = when (span) {
        "allDay", "middle" -> stringResource(R.string.calendar_all_day)
        "last" -> "– " + (event.endTime ?: "")
        else -> event.startTime ?: ""
    }
    val title = event.title.ifBlank { stringResource(R.string.calendar_untitled) }
    val spoken = listOfNotNull(time, title, event.location, calendar?.name).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(horizontal = Space.rowX, vertical = Space.s1)
            .clearAndSetSemantics { contentDescription = spoken }
            .testTag("event"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.area[calendar?.color] ?: colors.muted),
        )
        Spacer(Modifier.width(Space.rowGap))
        Text(time, style = Type.sm, color = colors.muted, modifier = Modifier.width(64.dp), maxLines = 1)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.md, color = colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            event.location?.let { Text(it, style = Type.xs, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
