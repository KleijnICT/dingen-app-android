package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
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
import androidx.compose.material.icons.outlined.Group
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.compositeOver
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
import app.dingen.core.string
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.launch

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
    val openRoute: (String) -> Unit,
    val editor: Editor,
    val selection: Selection,
    val goBack: () -> Unit,
    val linger: Lingering,
    val filter: PageFilter,
    val prefs: app.dingen.android.data.DevicePrefs,
    /** Asks before a drop takes tasks into another project or area (hand round D1). */
    val askMove: (MoveQuestion) -> Unit = { it.apply() },
    /** Enter in the title of a new task: the next new task in the same place (entities.md §6.3). */
    val nextNewTask: (Task) -> Unit = {},
)

/** A drop that would move [tasks] to [target]: [apply] does it, after the user said yes. */
class MoveQuestion(val tasks: List<Task>, val target: MoveTarget, val apply: () -> Unit)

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
    holdReopened: Boolean = false,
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
            onToggle = {
                // A task that is checked off stays in place for a moment, and
                // so does one that is put back within that time. In the
                // Logbook a reopened task stays a moment as well.
                if (task.status == Status.OPEN || holdReopened || task.id in actions.linger.ids) actions.linger.hold(task.id)
                actions.editor.toggleTask(task.id)
            },
            modifier = Modifier
                .dragged(if (group != null) drag else null, key)
                .longPressDrag(
                    if (group != null) drag else null,
                    key,
                    haptics,
                    select = {
                        val add = !selection.contains(task.id)
                        if (add) selection.toggle(task.id)
                        add
                    },
                    unselect = { if (selection.contains(task.id)) selection.toggle(task.id) },
                    onLongPress = { selection.toggle(task.id) },
                    onDrop = { drop ->
                        // A selected task drags the selected ones of its group along.
                        val moving = if (selection.contains(task.id)) group!!.row.filter { selection.contains(it.id) }.map { it.id } else listOf(task.id)
                        val other = drop.group.key != group!!.key
                        val target = if (other) drop.group.target else null
                        val place = {
                            actions.editor.place(
                                drop.group.row, moving, drop.index, drop.group.field,
                                daypart = drop.group.daypart, today = drop.group.today,
                                target = target,
                            )
                        }
                        // Into another project or area: ask first; Cancel leaves everything where it was.
                        val movingTasks = moving.mapNotNull { snapshot.account.tasksById[it] }
                        if (target != null && Grouping.leaving(movingTasks, target).isNotEmpty()) {
                            actions.askMove(MoveQuestion(movingTasks, target) { place() })
                        } else {
                            place()
                        }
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

/** The tag filter, then the duration filter (Today, Anytime) and the area filter (Today). */
private fun keep(task: Task, tagId: String?, maxMinutes: Int?, areaId: String?, account: app.dingen.core.Account): Boolean =
    (tagId == null || tagId in task.tagIds) &&
        // A lingering task is completed; the filters still let it be.
        (maxMinutes == null || app.dingen.core.Durations.fits(task.duration, maxMinutes)) &&
        (areaId == null || Grouping.areaOf(task, account) == areaId)

/** One of the six lists, in the order conformance/views.json pins. */
@Composable
fun ListPage(kind: ListKind, snapshot: Snapshot, actions: PageActions) {
    val lists = snapshot.lists
    val account = snapshot.account
    val color = kind.color(DingenTheme.colors)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val drag = remember(listState) { DragState(listState, scope) }
    val haptics = LocalHapticFeedback.current
    val prefs = actions.prefs
    val lingering = actions.linger.ids
    val tagId = actions.filter.tagId
    val maxMinutes = if (kind == ListKind.TODAY || kind == ListKind.ANYTIME) prefs.durationFilter(kind.key) else null
    val areaId = if (kind == ListKind.TODAY) prefs.todayArea?.takeIf { account.areasById[it]?.deleted == false } else null

    val upcomingHeld = if (kind != ListKind.UPCOMING) emptyList() else {
        lingeredItems("upcoming", lists.tasks.upcoming, lingering, id = { it.item.id }) { old ->
            account.tasksById[old.item.id]?.takeIf { !it.deleted }?.let { old.copy(item = it) }
        }
    }
    // The list's own tasks, with the ones just checked off kept in place.
    val base: List<Task> = when (kind) {
        ListKind.INBOX -> lingered("inbox", lists.tasks.inbox, account, lingering)
        ListKind.TODAY -> lingered("today", lists.tasks.today, account, lingering)
        ListKind.UPCOMING -> upcomingHeld.map { it.item }
        ListKind.ANYTIME -> lingered("anytime", lists.tasks.anytime, account, lingering)
        ListKind.SOMEDAY -> lingered("someday", lists.tasks.someday, account, lingering)
        // By time of completion, which the click changes: a lingering task is held where it stood.
        ListKind.LOGBOOK -> lingered("logbook", lists.tasks.logbook, account, lingering, pin = true)
    }
    val presentTags = base.filter { it.status == Status.OPEN }.flatMap { it.tagIds }.toSet()
    val shown = base.filter { keep(it, tagId, maxMinutes, areaId, account) }
    // Appointments from the calendar feeds, in Today and Upcoming.
    val calendars = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication).calendars
    val calendarDays by calendars.days.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(snapshot.today) {
        if (calendarDays.from.isNotEmpty() && calendarDays.from != snapshot.today) calendars.refresh()
    }
    val events = eventsForArea(calendarDays, areaId) { id -> account.areasById[id]?.deleted == false }
    // "New in Today": tasks that came into Today by themselves since the day it was last dismissed.
    val repository = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication).repository
    val user by repository.user.collectAsStateWithLifecycle()
    val seenHere by repository.todaySeenHere.collectAsStateWithLifecycle()
    // Dismissed here counts at once, also offline and after a restart.
    val seen = app.dingen.android.data.TodaySeen.later(user?.string("todaySeenOn"), seenHere)
    val newIds = if (kind == ListKind.TODAY && (user != null || seenHere != null)) {
        app.dingen.core.TodayRules.newInToday(lists.tasks.today, { snapshot.whenSetOn[it] }, snapshot.today, seen)
            .mapTo(HashSet()) { it.id }
    } else {
        emptySet()
    }
    val newScope = rememberCoroutineScope()
    // The Logbook's activity (api.md 4.3).
    var logKind by rememberSaveable { mutableStateOf("all") }
    var logActor by rememberSaveable { mutableStateOf<String?>(null) }
    var logPeriod by rememberSaveable { mutableStateOf("all") }
    val activity = remember { ActivityState() }
    val agentsRepo = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication).agents
    val members by agentsRepo.members.collectAsStateWithLifecycle()
    val lastSynced by repository.lastSyncedAt.collectAsStateWithLifecycle()
    val sessionNow by repository.session.collectAsStateWithLifecycle()
    val me = sessionNow?.userId?.let { "user:$it" }
    // Stand-alone there is no activity log (it is the server's): only the completed items.
    val standalone = LocalStandalone.current
    if (standalone && logKind != "completed") logKind = "completed"
    if (kind == ListKind.LOGBOOK && !standalone) {
        androidx.compose.runtime.LaunchedEffect(Unit) { agentsRepo.refresh() }
        // The first page again after a sync, so the newest lines show.
        androidx.compose.runtime.LaunchedEffect(logKind, logActor, logPeriod, lastSynced) {
            if (logKind != "completed") activity.load(repository, logKind, logActor, logPeriod, snapshot.today, more = false)
        }
    }
    val calendarById = calendarDays.calendars.associateBy { it.id }
    val shownIds = shown.mapTo(HashSet()) { it.id }
    // The Logbook's days; a lingering task keeps the day it stood under.
    val logDaysLast = remember { arrayOf<Map<String, String>>(emptyMap()) }
    val logDays = if (kind != ListKind.LOGBOOK) emptyMap() else Linger.days(logDaysLast[0], shown, lingering) { localDateOf(it.completedAt) ?: "" }
    logDaysLast[0] = logDays

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = BottomRoom) {
        item(key = "title") {
            val total = if (kind == ListKind.TODAY) TodayGroups.openMinutes(shown) else 0
            PageTitle(
                stringResource(kind.title),
                icon = { Icon(kind.icon, contentDescription = null, tint = color, modifier = Modifier.size(titleMarkSize())) },
                trailing = if (total > 0) formatDuration(total) else null,
                trailingDescription = if (total > 0) stringResource(R.string.today_total, formatDuration(total)) else null,
            )
        }
        item(key = "filters") {
            FilterBar(
                snapshot = snapshot,
                tags = presentTags,
                tagId = tagId,
                onTag = { actions.filter.tagId = it },
                duration = if (kind == ListKind.TODAY || kind == ListKind.ANYTIME) maxMinutes to { m: Int? -> prefs.setDurationFilter(kind.key, m) } else null,
                areas = if (kind == ListKind.TODAY) {
                    (base.mapNotNull { Grouping.areaOf(it, account) } + lists.projects.today.mapNotNull { it.areaId } + listOfNotNull(areaId)).toSet()
                } else {
                    null
                },
                areaId = areaId,
                onArea = { prefs.chooseTodayArea(it) },
                byProject = if (kind == ListKind.TODAY) prefs.todayByProject else null,
                onByProject = { prefs.chooseTodayByProject(it) },
            )
        }
        if (newIds.isNotEmpty()) {
            item(key = "new-in-today") {
                // As the web's .today-new-banner: Today's yellow mixed 9% into
                // the surface, a 28% border and a yellow dot.
                val colors = DingenTheme.colors
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = Space.rowX, end = Space.rowX, top = Space.s1, bottom = Space.s3)
                        .background(colors.today.copy(alpha = 0.09f).compositeOver(colors.surface), shape)
                        .border(1.dp, colors.today.copy(alpha = 0.28f), shape)
                        .padding(start = Space.s3, end = Space.s2, top = Space.s1, bottom = Space.s1)
                        .testTag("today-new-banner"),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Box(Modifier.padding(end = Space.s2).size(8.dp).background(colors.today, androidx.compose.foundation.shape.CircleShape))
                    Text(
                        androidx.compose.ui.res.pluralStringResource(R.plurals.today_new, newIds.size, newIds.size),
                        style = Type.sm,
                        color = DingenTheme.colors.fg,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { repository.dismissNewInToday(snapshot.today) }, modifier = Modifier.testTag("today-new-ok")) { Text(stringResource(R.string.today_new_ok)) }
                }
            }
        }
        var empty = false
        when (kind) {
            ListKind.INBOX -> {
                empty = shown.isEmpty()
                tasks(shown, snapshot, RowOptions(showPlace = false), actions, drag, haptics, DropGroup("inbox", shown, Edits.OrderField.ORDER))
            }
            ListKind.TODAY -> {
                val projects = lists.projects.today.filter { areaId == null || it.areaId == areaId }
                empty = shown.isEmpty() && projects.isEmpty()
                // As in Things: the calendar events of the day together at the
                // top, then the projects, then the tasks of the day, then one
                // section "This Evening" (entities.md 6.2). A drag between the two
                // plans the task for today, for the evening or for the day.
                val dayEvents = app.dingen.core.TodayRules.eventsOnDay(events, snapshot.today)
                if (dayEvents.isNotEmpty()) empty = false
                items(dayEvents.size, key = { "e:today:" + dayEvents[it].id }, contentType = { "event" }) { i ->
                    EventRow(dayEvents[i], snapshot.today, calendarById[dayEvents[i].calendarId])
                }
                projects(projects, snapshot, showArea = true, actions)
                val sections = TodayGroups.of(shown)
                val dragging = drag.draggingKey != null
                for (slot in TodayGroups.SLOTS) {
                    val evening = slot == TodayGroups.EVENING
                    val group = if (evening) sections.evening else sections.day
                    // This Evening only shows with a task in it, or as a place to drop while dragging.
                    if (evening && !TodayGroups.showsEvening(group.size, dragging)) continue
                    val daypart = if (evening) app.dingen.core.Dayparts.EVENING else null
                    val dropGroup = DropGroup("today:$slot", group, Edits.OrderField.TODAY, today = true, daypart = daypart)
                    if (evening) {
                        item(key = "daypart:$slot", contentType = "heading") {
                            // The heading is a drop place too: the top of its group.
                            drag.register("daypart:$slot", dropGroup, -1)
                            EveningHeading(TodayGroups.openMinutes(group))
                        }
                    }
                    val options = RowOptions(showDaypart = false, hideDate = snapshot.today, newIds = newIds)
                    if (!prefs.todayByProject) {
                        // Earlier dates are shown, today's own date is not.
                        tasks(group, snapshot, options, actions, drag, haptics, dropGroup)
                    } else {
                        // By project: within each of the two, the tasks grouped by
                        // where they live, each in its project's or area's own order.
                        val sorted = app.dingen.core.OrderKeys.sorted(group, { it.order }, { it.id })
                        for (g in Grouping.byContainer(sorted, snapshot.containers)) {
                            containerHeading(g, snapshot, actions, keyPrefix = "$slot:")
                            val byOrder = DropGroup("today:$slot:" + g.key, g.tasks, Edits.OrderField.ORDER, today = true, daypart = daypart, target = g.target)
                            tasks(g.tasks, snapshot, options.copy(showPlace = false), actions, drag, haptics, byOrder, keyPrefix = "$slot:")
                        }
                    }
                }
            }
            ListKind.UPCOMING -> {
                val upcoming = upcomingHeld.filter { it.item.id in shownIds }
                // Days with appointments from tomorrow on show too; today's are in Today.
                val tomorrow = app.dingen.core.Dates.addDays(snapshot.today, 1)
                val eventDays = if (calendarDays.to.isEmpty()) emptyList() else {
                    generateSequence(tomorrow) { app.dingen.core.Dates.addDays(it, 1) }.takeWhile { it <= calendarDays.to }
                        .filter { d -> events.any { it.startDate <= d && d <= it.endDate } }.toList()
                }
                empty = upcoming.isEmpty() && lists.projects.upcoming.isEmpty() && eventDays.isEmpty()
                val days = (upcoming.map { it.date } + lists.projects.upcoming.map { it.date } + eventDays).distinct().sorted()
                for (day in days) {
                    item(key = "day:$day", contentType = "heading") { SectionHeading(formatDayHeading(day, snapshot.today), strong = true) }
                    val dayEvents = app.dingen.core.TodayRules.eventsOnDay(events, day)
                    items(dayEvents.size, key = { "e:$day:" + dayEvents[it].id }, contentType = { "event" }) { i ->
                        EventRow(dayEvents[i], day, calendarById[dayEvents[i].calendarId])
                    }
                    projects(lists.projects.upcoming.filter { it.date == day }.map { it.item }, snapshot, showArea = true, actions, keyPrefix = day)
                    // A task shown on its deadline's day keeps its own date in the row.
                    val dayTasks = upcoming.filter { it.date == day }.map { it.item }
                    tasks(dayTasks, snapshot, RowOptions(hideDate = day), actions, null, haptics, null, keyPrefix = day)
                }
            }
            ListKind.ANYTIME, ListKind.SOMEDAY -> {
                val projects = if (kind == ListKind.SOMEDAY) lists.projects.someday else emptyList()
                empty = shown.isEmpty() && projects.isEmpty()
                if (projects.isNotEmpty()) {
                    item(key = "projects", contentType = "heading") { SectionHeading(stringResource(R.string.section_projects)) }
                    projects(projects, snapshot, showArea = true, actions)
                }
                // Grouped by project and area, in the order of the menu.
                for (g in Grouping.byContainer(shown, snapshot.containers)) {
                    containerHeading(g, snapshot, actions)
                    tasks(g.tasks, snapshot, RowOptions(showPlace = false), actions, drag, haptics, DropGroup(kind.key + ":" + g.key, g.tasks, Edits.OrderField.ORDER, target = g.target))
                }
            }
            ListKind.LOGBOOK -> {
                // As in the web app: what you and your agents did; "Completed" shows the completed items.
                if (!standalone) item(key = "activity-filters") {
                    ActivityFilterBar(
                        logKind, { logKind = it }, logActor, { logActor = it }, logPeriod, { logPeriod = it },
                        me = me, members = members,
                    )
                }
                if (logKind != "completed") {
                    activityLines(
                        activity, snapshot, me, members,
                        onOpen = { line ->
                            when (line.entityType) {
                                "task" -> if (account.tasksById[line.entityId]?.deleted == false) actions.openTask(line.entityId)
                                "project" -> if (account.projectsById[line.entityId]?.deleted == false) actions.openProject(line.entityId)
                                "area" -> if (account.areasById[line.entityId]?.deleted == false) actions.openArea(line.entityId)
                                "heading" -> account.headingsById[line.entityId]?.projectId?.let(actions.openProject)
                            }
                        },
                        onMore = { newScope.launch { activity.load(repository, logKind, logActor, logPeriod, snapshot.today, more = true) } },
                        onRetry = { newScope.launch { activity.load(repository, logKind, logActor, logPeriod, snapshot.today, more = false) } },
                        filtered = logKind != "all" || logActor != null || logPeriod != "all",
                    )
                } else {
                    empty = shown.isEmpty() && lists.projects.logbook.isEmpty()
                    // Per day of completion, newest first; projects with their day.
                    val days = (shown.map { logDays[it.id] ?: "" } + lists.projects.logbook.map { localDateOf(it.completedAt) ?: "" }).distinct()
                        .sortedDescending()
                    for (day in days) {
                        item(key = "done:$day", contentType = "heading") {
                            SectionHeading(if (day.isEmpty()) stringResource(R.string.status_completed) else formatDayHeading(day, snapshot.today), strong = true)
                        }
                        projects(lists.projects.logbook.filter { (localDateOf(it.completedAt) ?: "") == day }, snapshot, showArea = true, actions, keyPrefix = "done:$day")
                        tasks(
                            shown.filter { (logDays[it.id] ?: "") == day }, snapshot, RowOptions(showDate = false), actions, null, haptics, null,
                            keyPrefix = "done:$day", holdReopened = true,
                        )
                    }
                }
            }
        }
        if (empty) item(key = "empty") { EmptyState(stringResource(kind.emptyTitle), stringResource(kind.emptyHint)) }
    }
}

/** The title of a group of tasks by project or area; it opens that project or area. */
private fun LazyListScope.containerHeading(group: ContainerGroup, snapshot: Snapshot, actions: PageActions, keyPrefix: String = "") {
    if (group.key == "none") return
    item(key = keyPrefix + "g:" + group.key, contentType = "heading") {
        val account = snapshot.account
        val title = group.projectId?.let { account.projectsById[it]?.title?.ifBlank { stringResource(R.string.project_untitled) } }
            ?: group.areaId?.let { account.areasById[it]?.title?.ifBlank { stringResource(R.string.untitled) } }
            ?: ""
        val colors = DingenTheme.colors
        val project = group.projectId?.let { account.projectsById[it] }
        val area = (project?.areaId ?: group.areaId)?.let { account.areasById[it] }?.takeIf { !it.deleted }
        // As in the menu: an area with its icon in its colour, a project with
        // its progress ring in the colour of its area.
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    if (group.projectId != null) actions.openProject(group.projectId) else group.areaId?.let(actions.openArea)
                }
                .padding(start = Space.rowX, end = Space.rowX, top = Space.s5, bottom = Space.s2)
                .semantics { heading() }
                .testTag("group-heading"),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            if (group.projectId != null) {
                ProgressRing(
                    snapshot.containers.progressByProject[group.projectId] ?: 0.0,
                    colors.area[area?.color] ?: colors.accent,
                    size = 16.dp,
                    dotted = project?.whenValue == app.dingen.core.When.Someday,
                )
            } else if (area != null) {
                AreaMark(area, colors.area[area.color] ?: colors.muted, 16.dp)
            }
            Spacer(Modifier.width(Space.s2))
            Text(title, style = Type.section, color = colors.fg, modifier = Modifier.weight(1f))
        }
    }
}

/** The title of This Evening in Today, with a moon and the estimated time of its open tasks. */
@Composable
private fun EveningHeading(minutes: Int) {
    val colors = DingenTheme.colors
    val total = if (minutes > 0) formatDuration(minutes) else null
    val title = stringResource(R.string.when_evening)
    val spoken = title + (total?.let { ", " + stringResource(R.string.today_daypart_total, it) } ?: "")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Space.rowX, end = Space.rowX, top = Space.s5, bottom = Space.s2)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = spoken
            }
            .testTag("this-evening"),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.DarkMode, contentDescription = null, tint = colors.evening, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(Space.s2))
        Text(title, style = Type.section, color = colors.evening, modifier = Modifier.weight(1f))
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
    val tagId = actions.filter.tagId
    val openAll = lingered("area:" + area.id, all.filter { it.status == Status.OPEN }, snapshot.account, actions.linger.ids)
    val presentTags = openAll.filter { it.status == Status.OPEN }.flatMap { it.tagIds }.toSet()
    val open = openAll.filter { tagId == null || tagId in it.tagIds }
    val closed = all.filter { it.status != Status.OPEN && it.id !in actions.linger.ids && (tagId == null || tagId in it.tagIds) }
    val showClosed = "area:" + area.id in actions.prefs.shownCompleted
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
                icon = { AreaMark(area, color, titleMarkSize()) },
                modifier = Modifier.clickable { dialog = "rename" },
                menu = {
                    OverflowMenu(
                        listOfNotNull(
                            MenuItem(stringResource(R.string.rename), Icons.Outlined.Edit, "rename") { dialog = "rename" },
                            MenuItem(stringResource(R.string.area_appearance), Icons.Outlined.Palette, "appearance") { dialog = "appearance" },
                            MenuItem(stringResource(R.string.new_project), Icons.Outlined.CreateNewFolder, "new-project") {
                                editor.newProject("", area.id)?.let(actions.openProject)
                            },
                            MenuItem(stringResource(R.string.review_every_menu), Icons.Outlined.Replay, "review-every") { dialog = "review-every" },
                            MenuItem(stringResource(R.string.members_title), Icons.Outlined.Group, "members") { dialog = "members" }.takeIf { !LocalStandalone.current },
                            MenuItem(stringResource(R.string.area_delete), Icons.Outlined.DeleteOutline, "delete", destructive = true) { dialog = "delete" },
                        ),
                    )
                },
            )
        }
        item(key = "filters") { FilterBar(snapshot, presentTags, tagId, onTag = { actions.filter.tagId = it }) }
        projects(projects, snapshot, showArea = false, actions)
        if (projects.isNotEmpty() && open.isNotEmpty()) item(key = "gap") { SectionHeading("") }
        tasks(open, snapshot, RowOptions(showPlace = false), actions, drag, haptics, DropGroup("area", open, Edits.OrderField.ORDER))
        if (projects.isEmpty() && all.isEmpty()) {
            item(key = "empty") { EmptyState(stringResource(R.string.empty_area_title), stringResource(R.string.empty_area_hint)) }
        }
        completedToggle(closed.size, showClosed) { actions.prefs.toggleCompleted("area:" + area.id) }
        if (showClosed) tasks(closed, snapshot, RowOptions(showPlace = false), actions, null, haptics, null, keyPrefix = "closed")
    }
    when (dialog) {
        "rename" -> TextDialog(stringResource(R.string.rename), area.title, stringResource(R.string.area_title), onSave = { editor.rename(EntityTypes.AREA, area.id, it) }, onDismiss = { dialog = null })
        "appearance" -> AreaAppearanceSheet(area.icon, area.color, area.title, onPick = { icon, c ->
            editor.change(EntityTypes.AREA, area.id, "icon" to (icon?.let { JsonPrimitive(it) } ?: Null), "color" to (c?.let { JsonPrimitive(it) } ?: Null))
        }, onDismiss = { dialog = null })
        "members" -> MembersSheet("area", area.id, snapshot, onDismiss = { dialog = null })
        "review-every" -> ReviewEverySheet(EntityTypes.AREA, area.id, area.reviewedAt, area.reviewEvery, snapshot.today, editor, onDismiss = { dialog = null })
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
    val tagId = actions.filter.tagId
    val openAll = lingered("project:" + project.id, all.filter { it.status == Status.OPEN }, snapshot.account, actions.linger.ids)
    val presentTags = openAll.filter { it.status == Status.OPEN }.flatMap { it.tagIds }.toSet()
    val open = openAll.filter { tagId == null || tagId in it.tagIds }
    val closed = all.filter { it.status != Status.OPEN && it.id !in actions.linger.ids && (tagId == null || tagId in it.tagIds) }
    // A task whose heading is gone shows with the tasks without a heading.
    val loose = open.filter { it.headingId == null || it.headingId !in headingIds }
    val showClosed = "project:" + project.id in actions.prefs.shownCompleted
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
                            ProgressRing(containers.progressByProject[project.id] ?: 0.0, color, size = titleMarkSize(), dotted = project.whenValue == app.dingen.core.When.Someday)
                        } else {
                            CheckCircle(project.status, someday = false, modifier = Modifier.size(titleMarkSize()))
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
                        add(MenuItem(stringResource(R.string.review_every_menu), Icons.Outlined.Replay, "review-every") { dialog = "review-every" })
                        if (!LocalStandalone.current) add(MenuItem(stringResource(R.string.members_title), Icons.Outlined.Group, "members") { dialog = "members" })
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
            NotesLinks(project.notes)
        }
        item(key = "filters") { FilterBar(snapshot, presentTags, tagId, onTag = { actions.filter.tagId = it }) }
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
        completedToggle(closed.size, showClosed) { actions.prefs.toggleCompleted("project:" + project.id) }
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
        "members" -> MembersSheet("project", project.id, snapshot, onDismiss = { dialog = null })
        "review-every" -> ReviewEverySheet(EntityTypes.PROJECT, project.id, project.reviewedAt, project.reviewEvery, snapshot.today, editor, onDismiss = { dialog = null })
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
