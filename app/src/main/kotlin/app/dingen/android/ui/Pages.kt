package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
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
import app.dingen.core.Edits
import app.dingen.core.EntityTypes
import app.dingen.core.Heading
import app.dingen.core.MoveTarget
import app.dingen.core.Project
import app.dingen.core.Status
import app.dingen.core.Task
import app.dingen.core.When
import kotlinx.serialization.json.JsonPrimitive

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

/** What the pages can open and change, and the selection of tasks. */
class PageActions(
    val openTask: (String) -> Unit,
    val openProject: (String) -> Unit,
    val openArea: (String) -> Unit,
    val editor: Editor,
    val selection: Selection,
    val goBack: () -> Unit,
)

private val BottomRoom = PaddingValues(bottom = 112.dp)

/** Rows of tasks; with a [group] they can be dragged within it (and into other groups that accept them). */
private fun LazyListScope.tasks(
    tasks: List<Task>,
    snapshot: Snapshot,
    options: RowOptions,
    actions: PageActions,
    drag: DragState?,
    haptics: HapticFeedback,
    group: DropGroup?,
    keyPrefix: String = "",
) {
    items(tasks.size, key = { keyPrefix + "t:" + tasks[it].id }, contentType = { "task" }) { index ->
        val task = tasks[index]
        val key = keyPrefix + "t:" + task.id
        val selection = actions.selection
        if (group != null) drag?.register(key, group, index)
        TaskRow(
            task,
            snapshot,
            options,
            onClick = {
                if (group != null && drag?.swallowClick() == true) Unit
                else if (selection.active) selection.toggle(task.id)
                else actions.openTask(task.id)
            },
            selected = selection.contains(task.id),
            onToggle = { actions.editor.toggleTask(task.id) },
            modifier = Modifier
                .dragged(if (group != null) drag else null, key)
                .longPressDrag(
                    if (group != null) drag else null,
                    key,
                    haptics,
                    onLongPress = { selection.toggle(task.id) },
                    onDrop = { drop ->
                        // A selected task drags the selected ones of its group along.
                        val moving = if (selection.contains(task.id)) group!!.row.filter { selection.contains(it.id) }.map { it.id } else listOf(task.id)
                        val other = drop.group.key != group!!.key
                        actions.editor.place(
                            drop.group.row, moving, drop.index, drop.group.field,
                            daypart = drop.group.daypart, today = drop.group.today,
                            target = if (other) drop.group.target else null,
                        )
                    },
                )
            ,
            // Without drag, a long press still selects.
            onLongClick = if (group == null || drag == null) ({ selection.toggle(task.id) }) else null,
        )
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
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val drag = remember(listState) { DragState(listState, scope) }
    val haptics = LocalHapticFeedback.current
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = BottomRoom) {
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
                val group = DropGroup("inbox", lists.tasks.inbox, Edits.OrderField.ORDER)
                tasks(lists.tasks.inbox, snapshot, RowOptions(showPlace = false), actions, drag, haptics, group)
            }
            ListKind.TODAY -> {
                empty = lists.tasks.today.isEmpty() && lists.projects.today.isEmpty()
                projects(lists.projects.today, snapshot, showArea = true, actions)
                // First the tasks without a daypart, then Morning, Afternoon and
                // Evening, each with the estimated time of its open tasks. A drag
                // into another daypart plans the task for today in that daypart.
                val groups = TodayGroups.of(lists.tasks.today)
                val dragging = drag.draggingKey != null
                for (slot in TodayGroups.SLOTS) {
                    val group = groups.getValue(slot)
                    // While dragging, an empty daypart shows its heading as a place to drop.
                    if (group.isEmpty() && !(dragging && slot != TodayGroups.NONE)) continue
                    val daypart = slot.takeIf { it != TodayGroups.NONE }
                    val dropGroup = DropGroup("today:$slot", group, Edits.OrderField.TODAY, today = true, daypart = daypart)
                    if (slot != TodayGroups.NONE) {
                        item(key = "daypart:$slot", contentType = "heading") {
                            // The heading is a drop place too: the top of its group.
                            drag.register("daypart:$slot", dropGroup, -1)
                            DaypartHeading(slot, TodayGroups.openMinutes(group))
                        }
                    }
                    // Earlier dates are shown, today's own date is not.
                    tasks(group, snapshot, RowOptions(showDaypart = false, hideDate = snapshot.today), actions, drag, haptics, dropGroup)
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
                    tasks(dayTasks, snapshot, RowOptions(hideDate = day), actions, null, haptics, null, keyPrefix = day)
                }
            }
            ListKind.ANYTIME -> {
                empty = lists.tasks.anytime.isEmpty()
                tasks(lists.tasks.anytime, snapshot, RowOptions(), actions, drag, haptics, DropGroup("anytime", lists.tasks.anytime, Edits.OrderField.ORDER))
            }
            ListKind.SOMEDAY -> {
                empty = lists.tasks.someday.isEmpty() && lists.projects.someday.isEmpty()
                projects(lists.projects.someday, snapshot, showArea = true, actions)
                tasks(lists.tasks.someday, snapshot, RowOptions(), actions, drag, haptics, DropGroup("someday", lists.tasks.someday, Edits.OrderField.ORDER))
            }
            ListKind.LOGBOOK -> {
                empty = lists.tasks.logbook.isEmpty() && lists.projects.logbook.isEmpty()
                if (lists.projects.logbook.isNotEmpty()) {
                    item(key = "projects", contentType = "heading") { SectionHeading(stringResource(R.string.section_projects)) }
                    projects(lists.projects.logbook, snapshot, showArea = true, actions)
                    item(key = "gap", contentType = "heading") { SectionHeading("") }
                }
                tasks(lists.tasks.logbook, snapshot, RowOptions(showDate = false), actions, null, haptics, null)
            }
        }
        if (empty) item(key = "empty") { EmptyState(stringResource(kind.emptyTitle), stringResource(kind.emptyHint)) }
    }
}

/** The title of a daypart group in Today, with the estimated time of its open tasks. */
@Composable
private fun DaypartHeading(daypart: String, minutes: Int) {
    val colors = DingenTheme.colors
    val total = if (minutes > 0) formatDuration(minutes) else null
    val spoken = daypartName(daypart) + (total?.let { ", " + stringResource(R.string.today_daypart_total, it) } ?: "")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Space.rowX, end = Space.rowX, top = Space.s5, bottom = Space.s2)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = spoken
            },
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

/** A "⋮" button with a menu of [items]: label, icon, destructive, action. */
@Composable
fun OverflowMenu(items: List<MenuItem>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("page-menu")) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = DingenTheme.colors.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (item in items) {
                val tint = if (item.destructive) DingenTheme.colors.red else DingenTheme.colors.fg
                DropdownMenuItem(
                    text = { Text(item.label, color = tint) },
                    leadingIcon = { Icon(item.icon, contentDescription = null, tint = if (item.destructive) tint else DingenTheme.colors.muted) },
                    onClick = {
                        open = false
                        item.onClick()
                    },
                    modifier = Modifier.testTag("menu-" + item.tag),
                )
            }
        }
    }
}

data class MenuItem(val label: String, val icon: ImageVector, val tag: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** An area: its projects, then the tasks that sit directly in it. */
@Composable
fun AreaPage(area: Area, snapshot: Snapshot, actions: PageActions) {
    val containers = snapshot.containers
    val editor = actions.editor
    val projects = containers.projectsByArea[area.id] ?: emptyList()
    val all = containers.tasksByArea[area.id] ?: emptyList()
    val open = all.filter { it.status == Status.OPEN }
    val closed = all.filter { it.status != Status.OPEN }
    var showClosed by rememberSaveable(area.id) { mutableStateOf(false) }
    var dialog by rememberSaveable(area.id) { mutableStateOf<String?>(null) }
    val color = DingenTheme.colors.area[area.color] ?: DingenTheme.colors.muted
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val drag = remember(listState) { DragState(listState, scope) }
    val haptics = LocalHapticFeedback.current
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = BottomRoom) {
        item(key = "title") {
            PageTitle(
                area.title.ifBlank { stringResource(R.string.untitled) },
                icon = { AreaMark(area, color, 26.dp) },
                modifier = Modifier.clickable { dialog = "rename" },
                menu = {
                    OverflowMenu(
                        listOf(
                            MenuItem(stringResource(R.string.rename), Icons.Outlined.Edit, "rename") { dialog = "rename" },
                            MenuItem(stringResource(R.string.area_appearance), Icons.Outlined.Palette, "appearance") { dialog = "appearance" },
                            MenuItem(stringResource(R.string.new_project), Icons.Outlined.CreateNewFolder, "new-project") {
                                editor.newProject("", area.id)?.let(actions.openProject)
                            },
                            MenuItem(stringResource(R.string.area_delete), Icons.Outlined.DeleteOutline, "delete", destructive = true) { dialog = "delete" },
                        ),
                    )
                },
            )
        }
        projects(projects, snapshot, showArea = false, actions)
        if (projects.isNotEmpty() && open.isNotEmpty()) item(key = "gap") { SectionHeading("") }
        tasks(open, snapshot, RowOptions(showPlace = false), actions, drag, haptics, DropGroup("area", open, Edits.OrderField.ORDER))
        if (projects.isEmpty() && all.isEmpty()) {
            item(key = "empty") { EmptyState(stringResource(R.string.empty_area_title), stringResource(R.string.empty_area_hint)) }
        }
        completedToggle(closed.size, showClosed) { showClosed = !showClosed }
        if (showClosed) tasks(closed, snapshot, RowOptions(showPlace = false), actions, null, haptics, null, keyPrefix = "closed")
    }
    when (dialog) {
        "rename" -> TextDialog(stringResource(R.string.rename), area.title, stringResource(R.string.area_title), onSave = { editor.rename(EntityTypes.AREA, area.id, it) }, onDismiss = { dialog = null })
        "appearance" -> AreaAppearanceSheet(area.icon, area.color, area.title, onPick = { icon, c ->
            editor.change(EntityTypes.AREA, area.id, "icon" to (icon?.let { JsonPrimitive(it) } ?: Null), "color" to (c?.let { JsonPrimitive(it) } ?: Null))
        }, onDismiss = { dialog = null })
        "delete" -> ConfirmDialog(stringResource(R.string.area_delete_question), null, stringResource(R.string.delete), onConfirm = {
            actions.goBack()
            editor.deleteArea(area.id)
        }, onDismiss = { dialog = null })
    }
}

/** A project: its notes, the tasks without a heading, then each heading with its tasks. */
@Composable
fun ProjectPage(project: Project, snapshot: Snapshot, actions: PageActions) {
    val colors = DingenTheme.colors
    val editor = actions.editor
    val containers = snapshot.containers
    val all = containers.tasksByProject[project.id] ?: emptyList()
    val headings = containers.headingsByProject[project.id] ?: emptyList()
    val headingIds = headings.map { it.id }.toSet()
    val open = all.filter { it.status == Status.OPEN }
    val closed = all.filter { it.status != Status.OPEN }
    // A task whose heading is gone shows with the tasks without a heading.
    val loose = open.filter { it.headingId == null || it.headingId !in headingIds }
    var showClosed by rememberSaveable(project.id) { mutableStateOf(false) }
    var dialog by rememberSaveable(project.id) { mutableStateOf<String?>(null) }
    var headingDialog by rememberSaveable(project.id) { mutableStateOf<String?>(null) }
    val area = project.areaId?.let { snapshot.account.areasById[it] }?.takeIf { !it.deleted }
    val color = colors.area[area?.color] ?: colors.accent
    val options = RowOptions(showPlace = false)
    val completed = all.count { it.status == Status.COMPLETED }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val drag = remember(listState) { DragState(listState, scope) }
    val haptics = LocalHapticFeedback.current
    val isOpen = project.status == Status.OPEN

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = BottomRoom) {
        item(key = "title") {
            Row(verticalAlignment = androidx.compose.ui.Alignment.Top) {
                Box(Modifier.weight(1f)) {
                    Row(
                        Modifier.padding(start = Space.rowX, top = Space.s2, bottom = Space.s3),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        if (isOpen) {
                            ProgressRing(containers.progressByProject[project.id] ?: 0.0, color, size = 24.dp)
                        } else {
                            CheckCircle(project.status, someday = false, modifier = Modifier.size(24.dp))
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.size(Space.rowGap))
                        InlineText(
                            value = project.title,
                            onCommit = { editor.rename(EntityTypes.PROJECT, project.id, it) },
                            style = Type.xl,
                            placeholder = stringResource(R.string.project_untitled),
                            singleLine = false,
                            enterCommits = true,
                            modifier = Modifier.testTag("project-title"),
                        )
                    }
                }
                OverflowMenu(
                    buildList {
                        add(
                            if (isOpen) MenuItem(stringResource(R.string.project_complete), Icons.Outlined.CheckCircleOutline, "complete") { editor.toggleProject(project.id) }
                            else MenuItem(stringResource(R.string.project_reopen), Icons.Outlined.Replay, "reopen") { editor.toggleProject(project.id) },
                        )
                        add(MenuItem(stringResource(R.string.field_when), Icons.Outlined.CalendarMonth, "when") { dialog = "when" })
                        add(MenuItem(stringResource(R.string.field_deadline), Icons.Outlined.Flag, "deadline") { dialog = "deadline" })
                        if (project.deadline != null) {
                            add(MenuItem(stringResource(R.string.deadline_clear), Icons.Outlined.Flag, "deadline-clear") {
                                editor.change(EntityTypes.PROJECT, project.id, "deadline" to Null)
                            })
                        }
                        add(MenuItem(stringResource(R.string.project_move), Icons.Outlined.DriveFileMove, "move") { dialog = "move" })
                        add(MenuItem(stringResource(R.string.heading_new), Icons.Outlined.PlaylistAdd, "new-heading") { headingDialog = "new" })
                        add(MenuItem(stringResource(R.string.project_delete), Icons.Outlined.DeleteOutline, "delete", destructive = true) { dialog = "delete" })
                    },
                    modifier = Modifier.padding(top = Space.s2, end = Space.s1),
                )
            }
        }
        item(key = "meta") {
            val today = snapshot.today
            val parts = buildList {
                area?.title?.takeIf { it.isNotBlank() }?.let { add(it) }
                project.whenDate?.let { add(formatDate(it, today)) }
                if (project.whenValue == When.Someday) add(stringResource(R.string.list_someday))
                project.deadline?.let { add(stringResource(R.string.meta_deadline, formatDate(it, today))) }
                if (open.size + completed > 0) add(stringResource(R.string.project_progress, completed, open.size + completed))
            }
            if (parts.isNotEmpty()) {
                Text(
                    parts.joinToString(" · "),
                    style = Type.sm,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s2),
                )
            }
        }
        item(key = "notes") {
            InlineText(
                value = project.notes,
                onCommit = { editor.change(EntityTypes.PROJECT, project.id, "notes" to JsonPrimitive(it)) },
                style = Type.md,
                placeholder = stringResource(R.string.project_notes_placeholder),
                singleLine = false,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX).padding(bottom = Space.s3).testTag("project-notes"),
            )
        }
        tasks(loose, snapshot, options, actions, drag, haptics, DropGroup("project:none", loose, Edits.OrderField.ORDER, target = MoveTarget.ToProject(project.id, null)))
        for (heading in headings) {
            val under = open.filter { it.headingId == heading.id }
            val group = DropGroup("project:" + heading.id, under, Edits.OrderField.ORDER, target = MoveTarget.ToProject(project.id, heading.id))
            item(key = "h:" + heading.id, contentType = "heading") {
                drag.register("h:" + heading.id, group, -1)
                HeadingRow(heading, onClick = { headingDialog = heading.id })
            }
            tasks(under, snapshot, options, actions, drag, haptics, group)
        }
        if (all.isEmpty() && headings.isEmpty()) {
            item(key = "empty") { EmptyState(stringResource(R.string.empty_project_title), stringResource(R.string.empty_project_hint)) }
        }
        completedToggle(closed.size, showClosed) { showClosed = !showClosed }
        if (showClosed) tasks(closed, snapshot, options, actions, null, haptics, null, keyPrefix = "closed")
    }

    when (dialog) {
        "when" -> WhenSheet(project.whenValue, null, snapshot.today, forProject = true, onPick = { whenValue, _, close ->
            editor.change(EntityTypes.PROJECT, project.id, "when" to whenValue)
            if (close) dialog = null
        }, onDismiss = { dialog = null })
        "deadline" -> DateDialog(project.deadline, snapshot.today, onPick = {
            editor.change(EntityTypes.PROJECT, project.id, "deadline" to JsonPrimitive(it))
        }, onDismiss = { dialog = null })
        "move" -> ProjectAreaSheet(snapshot, project.areaId, onPick = { editor.moveProject(project.id, it) }, onDismiss = { dialog = null })
        "delete" -> ConfirmDialog(stringResource(R.string.project_delete_question), null, stringResource(R.string.delete), onConfirm = {
            actions.goBack()
            editor.deleteProject(project.id)
        }, onDismiss = { dialog = null })
    }
    headingDialog?.let { which ->
        val heading = headings.firstOrNull { it.id == which }
        if (which == "new") {
            TextDialog(stringResource(R.string.heading_new), "", stringResource(R.string.heading_title), onSave = {
                editor.newHeading(project.id, it)
            }, onDismiss = { headingDialog = null })
        } else if (heading != null) {
            HeadingDialog(heading, editor, onDismiss = { headingDialog = null })
        } else {
            headingDialog = null
        }
    }
}

@Composable
private fun HeadingRow(heading: Heading, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("heading-" + heading.id)) {
        SectionHeading(heading.title.ifBlank { stringResource(R.string.heading_untitled) }, strong = true)
    }
    Hairline()
}

/** Rename or delete a heading. Deleting keeps its tasks in the project. */
@Composable
private fun HeadingDialog(heading: Heading, editor: Editor, onDismiss: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        ConfirmDialog(stringResource(R.string.heading_delete_question), stringResource(R.string.heading_delete_hint), stringResource(R.string.delete), onConfirm = {
            editor.deleteHeading(heading.id)
        }, onDismiss = onDismiss)
        return
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.heading_title)) },
        text = {
            var text by rememberSaveable { mutableStateOf(heading.title) }
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("heading-field"),
            )
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { if (text.trim() != heading.title) editor.rename(EntityTypes.HEADING, heading.id, text.trim()) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("heading-save")) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.heading_delete), color = DingenTheme.colors.red) }
        },
    )
}

/** The mark of an area: its icon in its colour, or its first letter when it has the default look. */
@Composable
fun AreaMark(area: Area, color: Color, size: androidx.compose.ui.unit.Dp) {
    val icon = areaIcon(area.icon)
    if (icon != null) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size))
    } else {
        Box(Modifier.size(size), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(
                area.title.trim().take(1).uppercase().ifEmpty { "•" },
                style = Type.md.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = Type.md.fontSize.times(size.value / 20f)),
                color = color,
            )
        }
    }
}
