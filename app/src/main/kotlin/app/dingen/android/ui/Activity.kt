package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.Member
import app.dingen.android.data.Repository
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.Dates
import app.dingen.core.When
import app.dingen.core.array
import app.dingen.core.asIntOrNull
import app.dingen.core.asObjectOrNull
import app.dingen.core.asStringOrNull
import app.dingen.core.obj
import app.dingen.core.string
import app.dingen.core.sync.ApiResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId

/** One line of the activity log (api.md 4.3). */
data class ActivityLine(
    val seq: Long,
    val at: String,
    val actor: String,
    val kind: String,
    val entityType: String,
    val entityId: String,
    val title: String,
    val container: String?,
    val fields: List<Triple<String, JsonElement?, JsonElement?>>,
) {
    companion object {
        fun of(obj: JsonObject): ActivityLine? = ActivityLine(
            seq = obj["seq"]?.let { (it as? JsonPrimitive)?.content?.toLongOrNull() } ?: return null,
            at = obj.string("at") ?: "",
            actor = obj.string("actor") ?: "",
            kind = obj.string("kind") ?: "updated",
            entityType = obj.string("entityType") ?: "",
            entityId = obj.string("entityId") ?: "",
            title = obj.string("title") ?: "",
            container = obj.obj("container")?.string("title"),
            fields = obj.array("fields")?.mapNotNull { f ->
                val o = f.asObjectOrNull() ?: return@mapNotNull null
                Triple(o.string("field") ?: return@mapNotNull null, o["from"], o["to"])
            } ?: emptyList(),
        )
    }
}

/** The web app's activity filters: kind, who and period. */
object ActivityFilters {
    val KINDS = listOf("all", "added", "completed", "updated", "deleted")
    val PERIODS = listOf("all", "today", "week", "month")

    /** `updated` includes reopening and moving: changes to something that already existed. */
    fun kindsFor(kind: String): String? = when (kind) {
        "all" -> null
        "updated" -> "updated,reopened,moved"
        else -> kind
    }

    /** The start of the period: local midnight of its first day, as an instant. */
    fun sinceFor(period: String, today: String, zone: ZoneId = ZoneId.systemDefault()): String? {
        val days = when (period) {
            "today" -> 0L
            "week" -> 6L
            "month" -> 29L
            else -> return null
        }
        return LocalDate.parse(Dates.addDays(today, -days)).atStartOfDay(zone).toInstant().toString()
    }

    fun query(kind: String, actor: String?, period: String, today: String, before: Long?): String {
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
        val parts = mutableListOf("limit=50")
        kindsFor(kind)?.let { parts += "kinds=" + enc(it) }
        actor?.let { parts += "actor=" + enc(it) }
        sinceFor(period, today)?.let { parts += "since=" + enc(it) }
        before?.let { parts += "before=$it" }
        return "/api/activity?" + parts.joinToString("&")
    }
}

/** The loaded lines and the cursor for more, for the current filters. */
@Stable
class ActivityState {
    var lines: List<ActivityLine> by mutableStateOf(emptyList())
    var next: Long? by mutableStateOf(null)
    var loading: Boolean by mutableStateOf(false)
    var failed: Boolean by mutableStateOf(false)
    var loadedFor: String? by mutableStateOf(null)

    /** Loads a page; a narrow filter can give few lines, so it asks on until the page is full or there is nothing older. */
    suspend fun load(repository: Repository, kind: String, actor: String?, period: String, today: String, more: Boolean) {
        val key = "$kind|$actor|$period"
        if (!more) {
            lines = emptyList()
            next = null
        }
        loading = true
        failed = false
        var before = if (more) next else null
        val gathered = mutableListOf<ActivityLine>()
        try {
            while (true) {
                val result = repository.call("GET", ActivityFilters.query(kind, actor, period, today, before))
                if (result !is ApiResult.Ok) {
                    failed = true
                    break
                }
                gathered += result.value.array("items")?.mapNotNull { it.asObjectOrNull()?.let(ActivityLine::of) } ?: emptyList()
                before = (result.value["nextBefore"] as? JsonPrimitive)?.content?.toLongOrNull()
                if (before == null || gathered.size >= 50) break
            }
            lines = lines + gathered
            next = before
            loadedFor = key
        } finally {
            loading = false
        }
    }
}

/** The filters above the activity. */
@Composable
fun ActivityFilterBar(kind: String, onKind: (String) -> Unit, actor: String?, onActor: (String?) -> Unit, period: String, onPeriod: (String) -> Unit, me: String?, members: List<Member>) {
    Column {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.rowX),
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            for (k in ActivityFilters.KINDS) {
                FilterChip(selected = kind == k, onClick = { onKind(k) }, label = { Text(kindLabel(k)) }, modifier = Modifier.testTag("activity-kind-$k"))
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.rowX),
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            FilterChip(selected = actor == null, onClick = { onActor(null) }, label = { Text(stringResource(R.string.activity_who_all)) })
            if (me != null) FilterChip(selected = actor == me, onClick = { onActor(me) }, label = { Text(stringResource(R.string.activity_you)) })
            for (m in members.filter { it.kind == "agent" }) {
                FilterChip(selected = actor == m.id, onClick = { onActor(m.id) }, label = { Text(m.name) })
            }
            for (p in ActivityFilters.PERIODS) {
                FilterChip(selected = period == p, onClick = { onPeriod(p) }, label = { Text(periodLabel(p)) })
            }
        }
    }
}

@Composable
private fun kindLabel(kind: String) = stringResource(
    when (kind) {
        "added" -> R.string.activity_kind_added
        "completed" -> R.string.activity_kind_completed
        "updated" -> R.string.activity_kind_updated
        "deleted" -> R.string.activity_kind_deleted
        else -> R.string.filter_all
    },
)

@Composable
private fun periodLabel(period: String) = stringResource(
    when (period) {
        "today" -> R.string.activity_period_today
        "week" -> R.string.activity_period_week
        "month" -> R.string.activity_period_month
        else -> R.string.activity_period_all
    },
)

/** The lines per local day, newest first, and a button for older ones. */
fun LazyListScope.activityLines(state: ActivityState, snapshot: Snapshot, me: String?, members: List<Member>, onOpen: (ActivityLine) -> Unit, onMore: () -> Unit, onRetry: () -> Unit, filtered: Boolean) {
    val byDay = state.lines.groupBy { localDateOf(it.at) ?: "" }
    for ((day, lines) in byDay) {
        item(key = "aday:$day", contentType = "heading") {
            SectionHeading(if (day.isEmpty()) "" else formatDayHeading(day, snapshot.today), strong = true)
        }
        items(lines.size, key = { "a:" + lines[it].seq }, contentType = { "activity" }) { i ->
            ActivityRow(lines[i], snapshot, me, members, onOpen)
        }
    }
    item(key = "afoot") {
        val colors = DingenTheme.colors
        when {
            state.loading -> Text(stringResource(R.string.activity_loading), style = Type.sm, color = colors.muted, modifier = Modifier.padding(Space.rowX))
            state.failed -> Row(Modifier.padding(horizontal = Space.rowX)) {
                Text(stringResource(R.string.activity_error), style = Type.sm, color = colors.red)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.activity_retry)) }
            }
            state.lines.isEmpty() -> EmptyState(
                stringResource(if (filtered) R.string.activity_empty_filtered else R.string.activity_empty),
                stringResource(if (filtered) R.string.activity_empty_filtered_hint else R.string.activity_empty_hint),
            )
            state.next != null -> TextButton(onClick = onMore, modifier = Modifier.padding(horizontal = Space.s2).testTag("activity-more")) { Text(stringResource(R.string.activity_more)) }
            else -> Text(stringResource(R.string.activity_end), style = Type.sm, color = colors.muted, modifier = Modifier.padding(Space.rowX))
        }
    }
}

@Composable
private fun ActivityRow(line: ActivityLine, snapshot: Snapshot, me: String?, members: List<Member>, onOpen: (ActivityLine) -> Unit) {
    val colors = DingenTheme.colors
    val name = when {
        line.actor == me -> stringResource(R.string.activity_you)
        line.actor == "system" -> stringResource(R.string.activity_system)
        else -> members.firstOrNull { it.id == line.actor }?.name ?: line.actor.substringAfter(':')
    }
    val time = runCatching { java.time.OffsetDateTime.parse(line.at).atZoneSameInstant(ZoneId.systemDefault()).toLocalTime().toString().take(5) }.getOrDefault("")
    Column(
        Modifier.fillMaxWidth().clickable { onOpen(line) }.heightIn(min = 48.dp).padding(horizontal = Space.rowX, vertical = Space.s2).testTag("activity-line"),
    ) {
        Text(line.title.ifBlank { stringResource(R.string.activity_untitled) }, style = Type.md, color = colors.fg, maxLines = 2)
        Text(
            listOfNotNull(describeLine(line, name, snapshot, members), line.container, time).joinToString(" · "),
            style = Type.xs,
            color = colors.muted,
        )
    }
}

private val DESCRIBED = setOf("title", "when", "deadline", "evening", "time", "daypart", "tagIds", "projectId", "areaId", "headingId", "assigneeId", "duration")

/** "Ada added", or "You changed When from Today to Friday" (the web app's `describeLine`). */
@Composable
fun describeLine(line: ActivityLine, name: String, snapshot: Snapshot, members: List<Member>): String = when (line.kind) {
    "added" -> stringResource(R.string.activity_line_added, name)
    "deleted" -> stringResource(R.string.activity_line_deleted, name)
    "reopened" -> stringResource(R.string.activity_line_reopened, name)
    "moved" -> stringResource(
        if (line.fields.any { it.first == "space" && it.third.asStringOrNull() == "personal" }) R.string.activity_line_moved_personal else R.string.activity_line_moved_shared,
        name,
    )
    "completed" -> stringResource(
        if (line.fields.any { it.first == "status" && it.third.asStringOrNull() == "canceled" }) R.string.activity_line_canceled else R.string.activity_line_completed,
        name,
    )
    else -> if (line.fields.any { it.first == "deleted" && (it.third as? JsonPrimitive)?.content == "false" }) {
        stringResource(R.string.activity_line_restored, name)
    } else {
        val parts = line.fields.map { (field, from, to) ->
            val label = fieldLabel(field)
            if (field !in DESCRIBED) label else stringResource(R.string.activity_change_from_to, label, valueText(field, from, snapshot, members), valueText(field, to, snapshot, members))
        }
        val joined = when (parts.size) {
            0 -> ""
            1 -> parts[0]
            else -> stringResource(R.string.activity_and, parts.dropLast(1).joinToString(", "), parts.last())
        }
        stringResource(R.string.activity_line_changed, name, joined)
    }
}

@Composable
private fun fieldLabel(field: String): String = stringResource(
    when (field) {
        "title" -> R.string.activity_field_title
        "notes" -> R.string.activity_field_notes
        "when" -> R.string.activity_field_when
        "daypart" -> R.string.activity_field_daypart
        "reminder" -> R.string.activity_field_reminder
        "deadline" -> R.string.activity_field_deadline
        "tagIds" -> R.string.activity_field_tags
        "projectId" -> R.string.activity_field_project
        "areaId" -> R.string.activity_field_area
        "headingId" -> R.string.activity_field_heading
        "assigneeId" -> R.string.activity_field_assignee
        "duration" -> R.string.activity_field_duration
        "repeat" -> R.string.activity_field_repeat
        "icon" -> R.string.activity_field_icon
        "color" -> R.string.activity_field_color
        "reviewedAt" -> R.string.activity_field_reviewed
        "order" -> R.string.activity_field_order
        "todayOrder" -> R.string.activity_field_today_order
        "checklist" -> R.string.activity_field_checklist
        else -> R.string.activity_field_other
    },
)

@Composable
private fun valueText(field: String, value: JsonElement?, snapshot: Snapshot, members: List<Member>): String {
    val none = stringResource(R.string.activity_none)
    if (value == null || value is JsonNull || (value as? JsonPrimitive)?.content == "") return none
    val account = snapshot.account
    val text = (value as? JsonPrimitive)?.content
    return when (field) {
        "title" -> "“$text”"
        "when" -> when (val w = When.of(value.asObjectOrNull(), When.Inbox)) {
            When.Inbox -> stringResource(R.string.list_inbox)
            When.Anytime -> stringResource(R.string.list_anytime)
            When.Someday -> stringResource(R.string.list_someday)
            is When.OnDate -> formatDate(w.date, snapshot.today)
        }
        "deadline" -> text?.let { formatDate(it, snapshot.today) } ?: none
        "daypart" -> text?.let { daypartName(it).lowercase(currentLocale()) } ?: none
        "projectId" -> account.projectsById[text]?.title?.ifBlank { null } ?: stringResource(R.string.activity_untitled)
        "areaId" -> account.areasById[text]?.title?.ifBlank { null } ?: stringResource(R.string.activity_untitled)
        "headingId" -> account.headingsById[text]?.title?.ifBlank { null } ?: stringResource(R.string.activity_untitled)
        "tagIds" -> (value as? JsonArray)?.takeIf { it.isNotEmpty() }?.joinToString(", ") { account.tagsById[it.asStringOrNull()]?.title ?: "?" } ?: none
        "assigneeId" -> members.firstOrNull { it.id == text }?.name ?: none
        "duration" -> value.asIntOrNull()?.let { formatDuration(it) } ?: none
        "evening" -> stringResource(if (text == "true") R.string.activity_yes else R.string.activity_no)
        else -> text ?: value.toString()
    }
}
