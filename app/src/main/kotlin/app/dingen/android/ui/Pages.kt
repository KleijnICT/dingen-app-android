package app.dingen.android.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenColors
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.Area
import app.dingen.core.Project
import app.dingen.core.Status
import app.dingen.core.Task

/** The six lists every account has. */
enum class ListKind(val key: String, val title: Int, val icon: ImageVector, val emptyTitle: Int, val emptyHint: Int) {
    INBOX("inbox", R.string.list_inbox, Icons.Outlined.Inbox, R.string.empty_inbox_title, R.string.empty_inbox_hint),
    TODAY("today", R.string.list_today, Icons.Outlined.Star, R.string.empty_today_title, R.string.empty_today_hint),
    UPCOMING("upcoming", R.string.list_upcoming, Icons.Outlined.CalendarMonth, R.string.empty_upcoming_title, R.string.empty_upcoming_hint),
    ANYTIME("anytime", R.string.list_anytime, Icons.Outlined.Layers, R.string.empty_anytime_title, R.string.empty_anytime_hint),
    SOMEDAY("someday", R.string.list_someday, Icons.Outlined.Inventory2, R.string.empty_someday_title, R.string.empty_someday_hint),
    LOGBOOK("logbook", R.string.list_logbook, Icons.Outlined.TaskAlt, R.string.empty_logbook_title, R.string.empty_logbook_hint),
    ;

    fun color(colors: DingenColors): Color = when (this) {
        INBOX -> colors.inbox
        TODAY -> colors.today
        UPCOMING -> colors.upcoming
        ANYTIME -> colors.accent
        SOMEDAY -> colors.someday
        LOGBOOK -> colors.logbook
    }

    companion object {
        fun of(key: String): ListKind? = entries.firstOrNull { it.key == key }
    }
}

/** What the pages can open. */
class PageActions(
    val openTask: (String) -> Unit,
    val openProject: (String) -> Unit,
)

private val BottomRoom = PaddingValues(bottom = 96.dp)

private fun LazyListScope.tasks(tasks: List<Task>, snapshot: Snapshot, options: RowOptions, actions: PageActions, keyPrefix: String = "") {
    items(tasks.size, key = { keyPrefix + "t:" + tasks[it].id }, contentType = { "task" }) { index ->
        val task = tasks[index]
        TaskRow(task, snapshot, options, onClick = { actions.openTask(task.id) })
    }
}

private fun LazyListScope.projects(projects: List<Project>, snapshot: Snapshot, showArea: Boolean, actions: PageActions, keyPrefix: String = "") {
    items(projects.size, key = { keyPrefix + "p:" + projects[it].id }, contentType = { "project" }) { index ->
        val project = projects[index]
        ProjectRow(project, snapshot, showArea, onClick = { actions.openProject(project.id) })
    }
}

/** One of the six lists, in the order conformance/views.json pins. */
@Composable
fun ListPage(kind: ListKind, snapshot: Snapshot, actions: PageActions) {
    val lists = snapshot.lists
    val color = kind.color(DingenTheme.colors)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = BottomRoom) {
        item(key = "title") {
            val total = if (kind == ListKind.TODAY) TodayGroups.openMinutes(lists.tasks.today) else 0
            PageTitle(
                stringResource(kind.title),
                icon = { Icon(kind.icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp)) },
                trailing = if (total > 0) formatDuration(total) else null,
                trailingDescription = if (total > 0) stringResource(R.string.today_total, formatDuration(total)) else null,
            )
        }
        var empty = false
        when (kind) {
            ListKind.INBOX -> {
                empty = lists.tasks.inbox.isEmpty()
                tasks(lists.tasks.inbox, snapshot, RowOptions(showPlace = false), actions)
            }
            ListKind.TODAY -> {
                empty = lists.tasks.today.isEmpty() && lists.projects.today.isEmpty()
                projects(lists.projects.today, snapshot, showArea = true, actions)
                // First the tasks without a daypart, then Morning, Afternoon and
                // Evening, each with the estimated time of its open tasks.
                val groups = TodayGroups.of(lists.tasks.today)
                for (slot in TodayGroups.SLOTS) {
                    val group = groups.getValue(slot)
                    if (group.isEmpty()) continue
                    if (slot != TodayGroups.NONE) {
                        item(key = "daypart:$slot", contentType = "heading") {
                            DaypartHeading(slot, TodayGroups.openMinutes(group))
                        }
                    }
                    // Earlier dates are shown, today's own date is not.
                    items(group.size, key = { "t:" + group[it].id }, contentType = { "task" }) { index ->
                        val task = group[index]
                        TaskRow(task, snapshot, RowOptions(showDate = task.whenDate != snapshot.today, showDaypart = false), onClick = { actions.openTask(task.id) })
                    }
                }
            }
            ListKind.UPCOMING -> {
                empty = lists.tasks.upcoming.isEmpty() && lists.projects.upcoming.isEmpty()
                val days = (lists.tasks.upcoming.map { it.date } + lists.projects.upcoming.map { it.date }).distinct().sorted()
                for (day in days) {
                    item(key = "day:$day", contentType = "heading") { SectionHeading(formatDayHeading(day, snapshot.today), strong = true) }
                    projects(lists.projects.upcoming.filter { it.date == day }.map { it.item }, snapshot, showArea = true, actions, keyPrefix = day)
                    // A task shown on its deadline's day keeps its own date in the row.
                    val dayTasks = lists.tasks.upcoming.filter { it.date == day }.map { it.item }
                    items(dayTasks.size, key = { day + "t:" + dayTasks[it].id }, contentType = { "task" }) { index ->
                        val task = dayTasks[index]
                        TaskRow(task, snapshot, RowOptions(showDate = task.whenDate != day), onClick = { actions.openTask(task.id) })
                    }
                }
            }
            ListKind.ANYTIME -> {
                empty = lists.tasks.anytime.isEmpty()
                tasks(lists.tasks.anytime, snapshot, RowOptions(), actions)
            }
            ListKind.SOMEDAY -> {
                empty = lists.tasks.someday.isEmpty() && lists.projects.someday.isEmpty()
                projects(lists.projects.someday, snapshot, showArea = true, actions)
                tasks(lists.tasks.someday, snapshot, RowOptions(), actions)
            }
            ListKind.LOGBOOK -> {
                empty = lists.tasks.logbook.isEmpty() && lists.projects.logbook.isEmpty()
                if (lists.projects.logbook.isNotEmpty()) {
                    item(key = "projects", contentType = "heading") { SectionHeading(stringResource(R.string.section_projects)) }
                    projects(lists.projects.logbook, snapshot, showArea = true, actions)
                    item(key = "gap", contentType = "heading") { SectionHeading("") }
                }
                tasks(lists.tasks.logbook, snapshot, RowOptions(showDate = false), actions)
            }
        }
        if (empty) item(key = "empty") { EmptyState(stringResource(kind.emptyTitle), stringResource(kind.emptyHint)) }
    }
}

/** A quiet button that shows or hides the completed tasks of a page. */
private fun LazyListScope.completedToggle(count: Int, shown: Boolean, onToggle: () -> Unit) {
    if (count == 0) return
    item(key = "completed-toggle") {
        TextButton(onClick = onToggle, modifier = Modifier.padding(horizontal = Space.s1, vertical = Space.s2)) {
            Text(
                if (shown) stringResource(R.string.hide_completed) else stringResource(R.string.show_completed, count),
                style = Type.sm,
                color = DingenTheme.colors.muted,
            )
        }
    }
}

/** An area: its projects, then the tasks that sit directly in it. */
@Composable
fun AreaPage(area: Area, snapshot: Snapshot, actions: PageActions) {
    val containers = snapshot.containers
    val projects = containers.projectsByArea[area.id] ?: emptyList()
    val all = containers.tasksByArea[area.id] ?: emptyList()
    val open = all.filter { it.status == Status.OPEN }
    val closed = all.filter { it.status != Status.OPEN }
    var showClosed by rememberSaveable(area.id) { mutableStateOf(false) }
    val color = DingenTheme.colors.area[area.color] ?: DingenTheme.colors.muted
    LazyColumn(Modifier.fillMaxSize(), contentPadding = BottomRoom) {
        item(key = "title") {
            PageTitle(area.title.ifBlank { stringResource(R.string.untitled) }, icon = { AreaMark(area, color, 26.dp) })
        }
        projects(projects, snapshot, showArea = false, actions)
        if (projects.isNotEmpty() && open.isNotEmpty()) item(key = "gap") { SectionHeading("") }
        tasks(open, snapshot, RowOptions(showPlace = false), actions)
        if (projects.isEmpty() && all.isEmpty()) {
            item(key = "empty") { EmptyState(stringResource(R.string.empty_area_title), stringResource(R.string.empty_area_hint)) }
        }
        completedToggle(closed.size, showClosed) { showClosed = !showClosed }
        if (showClosed) tasks(closed, snapshot, RowOptions(showPlace = false), actions, keyPrefix = "closed")
    }
}

/** A project: its notes, the tasks without a heading, then each heading with its tasks. */
@Composable
fun ProjectPage(project: Project, snapshot: Snapshot, actions: PageActions) {
    val colors = DingenTheme.colors
    val containers = snapshot.containers
    val all = containers.tasksByProject[project.id] ?: emptyList()
    val headings = containers.headingsByProject[project.id] ?: emptyList()
    val headingIds = headings.map { it.id }.toSet()
    val open = all.filter { it.status == Status.OPEN }
    val closed = all.filter { it.status != Status.OPEN }
    // A task whose heading is gone shows with the tasks without a heading.
    val loose = open.filter { it.headingId == null || it.headingId !in headingIds }
    var showClosed by rememberSaveable(project.id) { mutableStateOf(false) }
    val area = project.areaId?.let { snapshot.account.areasById[it] }?.takeIf { !it.deleted }
    val color = colors.area[area?.color] ?: colors.accent
    val options = RowOptions(showPlace = false)
    val completed = all.count { it.status == Status.COMPLETED }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = BottomRoom) {
        item(key = "title") {
            PageTitle(
                project.title.ifBlank { stringResource(R.string.untitled) },
                icon = {
                    if (project.status == Status.OPEN) {
                        ProgressRing(containers.progressByProject[project.id] ?: 0.0, color, size = 24.dp)
                    } else {
                        CheckCircle(project.status, someday = false, modifier = Modifier.size(24.dp))
                    }
                },
            )
        }
        item(key = "meta") {
            val today = snapshot.today
            val parts = buildList {
                area?.title?.takeIf { it.isNotBlank() }?.let { add(it) }
                project.whenDate?.let { add(formatDate(it, today)) }
                if (project.whenValue == app.dingen.core.When.Someday) add(stringResource(R.string.list_someday))
                project.deadline?.let { add(stringResource(R.string.meta_deadline, formatDate(it, today))) }
                if (open.size + completed > 0) add(stringResource(R.string.project_progress, completed, open.size + completed))
            }
            if (parts.isNotEmpty()) {
                Text(
                    parts.joinToString(" · "),
                    style = Type.sm,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s3),
                )
            }
        }
        if (project.notes.isNotBlank()) {
            item(key = "notes") {
                SelectionContainer {
                    Text(
                        project.notes,
                        style = Type.md,
                        color = colors.fg,
                        modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s3),
                    )
                }
            }
        }
        tasks(loose, snapshot, options, actions)
        for (heading in headings) {
            item(key = "h:" + heading.id, contentType = "heading") {
                SectionHeading(heading.title.ifBlank { stringResource(R.string.untitled) }, strong = true)
                Hairline()
            }
            tasks(open.filter { it.headingId == heading.id }, snapshot, options, actions)
        }
        if (all.isEmpty() && headings.isEmpty()) {
            item(key = "empty") { EmptyState(stringResource(R.string.empty_project_title), stringResource(R.string.empty_project_hint)) }
        }
        completedToggle(closed.size, showClosed) { showClosed = !showClosed }
        if (showClosed) tasks(closed, snapshot, options, actions, keyPrefix = "closed")
    }
}

/** The mark of an area: its icon in its colour, or its first letter when it has the default look. */
@Composable
fun AreaMark(area: Area, color: Color, size: androidx.compose.ui.unit.Dp) {
    val icon = areaIcon(area.icon)
    if (icon != null) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size))
    } else {
        androidx.compose.foundation.layout.Box(Modifier.size(size), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(
                area.title.trim().take(1).uppercase().ifEmpty { "•" },
                style = Type.md.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = Type.md.fontSize.times(size.value / 20f)),
                color = color,
            )
        }
    }
}

/** The title of a daypart group in Today, with the estimated time of its open tasks. */
@Composable
private fun DaypartHeading(daypart: String, minutes: Int) {
    val colors = DingenTheme.colors
    val total = if (minutes > 0) formatDuration(minutes) else null
    val spoken = daypartName(daypart) + (total?.let { ", " + stringResource(R.string.today_daypart_total, it) } ?: "")
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = Space.rowX, end = Space.rowX, top = Space.s5, bottom = Space.s2)
            .semantics(mergeDescendants = true) { heading(); contentDescription = spoken },
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            daypartName(daypart),
            style = Type.section,
            color = if (daypart == app.dingen.core.Dayparts.EVENING) colors.evening else colors.fg,
            modifier = Modifier.weight(1f),
        )
        if (total != null) Text(total, style = Type.sm, color = colors.muted)
    }
    Hairline()
}
