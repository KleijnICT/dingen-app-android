package app.dingen.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.Project
import app.dingen.core.Status
import app.dingen.core.Task
import app.dingen.core.When

/**
 * The size of the mark before a page title (entities.md §10.2): as large as
 * the title's text, at every font scale.
 */
@Composable
fun titleMarkSize(): androidx.compose.ui.unit.Dp = with(androidx.compose.ui.platform.LocalDensity.current) { Type.xl.fontSize.toDp() }

/** The page title, big, in the content (DESIGN.md: the big title stays in the content). */
@Composable
fun PageTitle(
    title: String,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    /** Quiet text after the title, such as Today's estimated time. */
    trailing: String? = null,
    trailingDescription: String? = null,
    /** A menu button at the end of the title, for the page's actions. */
    menu: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Space.rowX, end = Space.rowX, top = Space.s2, bottom = Space.s3)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(Space.rowGap))
        }
        // A title is always readable in full: it runs onto as many lines as it needs.
        Text(title, style = Type.xl, color = DingenTheme.colors.fg, modifier = if (menu != null) Modifier.weight(1f, fill = false) else Modifier)
        if (trailing != null) {
            Text(
                " · $trailing",
                style = Type.lg,
                color = DingenTheme.colors.muted,
                maxLines = 1,
                modifier = if (trailingDescription != null) Modifier.semantics { contentDescription = trailingDescription } else Modifier,
            )
        }
        if (menu != null) {
            Spacer(Modifier.weight(1f))
            menu()
        }
    }
}

/** The one style for group titles: small, strong, muted, no capitals. */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    Text(
        text,
        style = Type.section,
        color = if (strong) DingenTheme.colors.fg else DingenTheme.colors.muted,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Space.rowX, end = Space.rowX, top = Space.s5, bottom = Space.s2)
            .semantics { heading() },
    )
}

/** A short title and one sentence, both muted, nothing more. */
@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s6, vertical = Space.s7),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = Type.md.copy(fontWeight = FontWeight.SemiBold), color = DingenTheme.colors.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.size(Space.s1))
        Text(hint, style = Type.sm, color = DingenTheme.colors.muted, textAlign = TextAlign.Center)
    }
}

/**
 * The task circle: empty when open, filled with a check when completed,
 * crossed when canceled, dashed on Someday. Read-only for now.
 */
@Composable
fun CheckCircle(status: Status, someday: Boolean, modifier: Modifier = Modifier) {
    val colors = DingenTheme.colors
    Canvas(modifier.size(Space.check)) {
        val stroke = 1.5.dp.toPx()
        val radius = (size.minDimension - stroke) / 2
        when (status) {
            Status.COMPLETED -> {
                drawCircle(colors.accentFill)
                val w = size.width
                val line = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                drawLine(colors.onAccent, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.68f), line.width, StrokeCap.Round)
                drawLine(colors.onAccent, Offset(w * 0.44f, w * 0.68f), Offset(w * 0.73f, w * 0.34f), line.width, StrokeCap.Round)
            }
            Status.CANCELED -> {
                drawCircle(colors.check, radius, style = Stroke(stroke))
                val w = size.width
                val width = 1.5.dp.toPx()
                drawLine(colors.muted, Offset(w * 0.34f, w * 0.34f), Offset(w * 0.66f, w * 0.66f), width, StrokeCap.Round)
                drawLine(colors.muted, Offset(w * 0.66f, w * 0.34f), Offset(w * 0.34f, w * 0.66f), width, StrokeCap.Round)
            }
            Status.OPEN -> {
                val effect = if (someday) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())) else null
                drawCircle(colors.check, radius, style = Stroke(stroke, pathEffect = effect))
            }
        }
    }
}

/** How far a project is: a small ring that fills clockwise; [dotted] for a project on Someday. */
@Composable
fun ProgressRing(progress: Double, color: Color, modifier: Modifier = Modifier, size: Dp = Space.check, dotted: Boolean = false) {
    val track = DingenTheme.colors.check
    Canvas(modifier.size(size)) {
        val stroke = 1.5.dp.toPx()
        val inset = stroke / 2
        val dots = if (dotted) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(stroke, 2 * stroke)) else null
        drawCircle(
            if (dotted) color else track,
            (this.size.minDimension - stroke) / 2,
            style = Stroke(stroke, cap = if (dotted) androidx.compose.ui.graphics.StrokeCap.Round else androidx.compose.ui.graphics.StrokeCap.Butt, pathEffect = dots),
        )
        val gap = 3.dp.toPx()
        if (progress > 0) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = (360 * progress.coerceIn(0.0, 1.0)).toFloat(),
                useCenter = true,
                topLeft = Offset(inset + gap, inset + gap),
                size = Size(this.size.width - 2 * (inset + gap), this.size.height - 2 * (inset + gap)),
            )
        }
    }
}

@Composable
private fun MetaIcon(icon: ImageVector, tint: Color) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
}

@Composable
private fun MetaText(text: String, color: Color = DingenTheme.colors.muted) {
    Text(text, style = Type.xs, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** What a row shows besides the title. */
data class RowOptions(
    /** The date is left out where the list already says it (Today, a day in Upcoming). */
    val showDate: Boolean = true,
    /** The project or area is left out on the page of that project or area. */
    val showPlace: Boolean = true,
    /** The evening mark is left out in Today, where the section already says it. */
    val showDaypart: Boolean = true,
    /** A date the list already says (today in Today, the day in Upcoming): left out when the task has it. */
    val hideDate: String? = null,
    /** Tasks that are new in Today get a dot. */
    val newIds: Set<String> = emptySet(),
)

/**
 * A task in a list: the circle, the title and one quiet line with its date,
 * daypart, deadline, duration, tags and checklist progress.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TaskRow(
    task: Task,
    snapshot: Snapshot,
    options: RowOptions,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onToggle: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = DingenTheme.colors
    val done = task.status != Status.OPEN
    val today = snapshot.today
    val checklist = snapshot.containers.checklistByTask[task.id]
    val place = if (options.showPlace) placeName(task, snapshot) else null
    val date = task.whenDate?.takeIf { options.showDate && it != options.hideDate }
    val deadline = task.deadline
    val tags = task.tagIds.mapNotNull { snapshot.account.tagsById[it]?.takeIf { tag -> !tag.deleted }?.title }
    val title = task.title.ifBlank { stringResource(R.string.untitled) }

    // One spoken line for the whole row.
    val state = when (task.status) {
        Status.OPEN -> stringResource(R.string.state_open)
        Status.COMPLETED -> stringResource(R.string.state_done)
        Status.CANCELED -> stringResource(R.string.state_canceled)
    }
    val spoken = buildList {
        add(title)
        add(state)
        date?.let { add(formatDate(it, today)) }
        if (task.daypart != null && task.whenDate != null) add(eveningMark())
        deadline?.let { add(stringResource(R.string.meta_deadline, formatDate(it, today))) }
        task.duration?.let { add(formatDuration(it)) }
        if (task.templateId != null) add(stringResource(R.string.meta_repeats))
        if (checklist != null && checklist.total > 0) add(stringResource(R.string.meta_checklist, checklist.done, checklist.total))
        addAll(tags)
        place?.let { add(it) }
    }.joinToString(", ")

    val selectedText = stringResource(R.string.state_selected)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) colors.tint else colors.bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Space.rowX, vertical = Space.s2)
            .semantics { if (selected) stateDescription = selectedText }
            .testTag("task-row"),
        verticalAlignment = Alignment.Top,
    ) {
        if (onToggle != null) {
            CheckButton(task, onToggle, modifier = Modifier.padding(top = 1.dp))
        } else {
            CheckCircle(task.status, someday = task.whenValue == When.Someday, modifier = Modifier.padding(top = 1.dp))
        }
        Spacer(Modifier.width(if (onToggle != null) Space.rowGap - 12.dp else Space.rowGap))
        val isNew = task.id in options.newIds
        val newText = stringResource(R.string.today_new_dot)
        Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = if (isNew) "$spoken, $newText" else spoken }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isNew) {
                    Box(Modifier.padding(end = Space.s1).size(8.dp).background(colors.today, androidx.compose.foundation.shape.CircleShape))
                }
                Text(
                    title,
                    style = Type.md,
                    color = if (done) colors.muted else colors.fg,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val daypart = task.daypart?.takeIf { task.whenDate != null && options.showDaypart }
            val hasMeta = date != null || daypart != null || deadline != null ||
                task.duration != null || task.templateId != null || task.reminder != null ||
                (checklist != null && checklist.total > 0) || tags.isNotEmpty() || place != null ||
                (task.assigneeId != null && task.assigneeId != LocalMembers.current.me)
            if (hasMeta) {
                FlowRow(
                    modifier = Modifier.padding(top = Space.s0),
                    horizontalArrangement = Arrangement.spacedBy(Space.s2),
                    verticalArrangement = Arrangement.spacedBy(Space.s0),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (date != null) MetaText(formatDate(date, today))
                    if (daypart != null) {
                        // The small evening mark: a moon and "evening".
                        MetaIcon(Icons.Outlined.DarkMode, colors.evening)
                        MetaText(eveningMark(), color = colors.evening)
                    }
                    if (deadline != null) {
                        // The one red: a deadline that has come.
                        val late = !done && deadline <= today
                        val tint = if (late) colors.red else colors.muted
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MetaIcon(Icons.Outlined.Flag, tint)
                            Spacer(Modifier.width(Space.s0))
                            MetaText(formatDate(deadline, today), tint)
                        }
                    }
                    task.duration?.let { MetaText(formatDuration(it)) }
                    if (task.templateId != null) MetaIcon(Icons.Outlined.Repeat, colors.muted)
                    if (task.reminder != null && task.whenDate != null) MetaIcon(Icons.Outlined.NotificationsNone, colors.muted)
                    if (checklist != null && checklist.total > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MetaIcon(Icons.Outlined.Checklist, colors.muted)
                            Spacer(Modifier.width(Space.s0))
                            MetaText(stringResource(R.string.checklist_progress, checklist.done, checklist.total))
                        }
                    }
                    task.assigneeId?.let { AssigneeMark(it) }
                    for (tag in tags) MetaText("#$tag")
                    if (place != null) MetaText(place)
                }
            }
        }
    }
}

/** Where a task lives: its project (with heading), or its area. */
@Composable
fun placeName(task: Task, snapshot: Snapshot): String? {
    val account = snapshot.account
    val project = task.projectId?.let { account.projectsById[it] }
    if (project != null) {
        val heading = task.headingId?.let { account.headingsById[it] }?.takeIf { !it.deleted }
        val name = project.title.ifBlank { stringResource(R.string.untitled) }
        return if (heading != null && heading.title.isNotBlank()) "$name › ${heading.title}" else name
    }
    return task.areaId?.let { account.areasById[it] }?.title?.ifBlank { stringResource(R.string.untitled) }
}

/** A project in a list: its progress ring, its title and a quiet line. */
@Composable
fun ProjectRow(project: Project, snapshot: Snapshot, showArea: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DingenTheme.colors
    val done = project.status != Status.OPEN
    val today = snapshot.today
    val area = project.areaId?.let { snapshot.account.areasById[it] }
    val color = colors.area[area?.color] ?: colors.accent
    val title = project.title.ifBlank { stringResource(R.string.untitled) }
    val deadline = project.deadline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Space.rowX, vertical = Space.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            CheckCircle(project.status, someday = false)
        } else {
            ProgressRing(snapshot.containers.progressByProject[project.id] ?: 0.0, color)
        }
        Spacer(Modifier.width(Space.rowGap))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = Type.md.copy(fontWeight = FontWeight.Medium),
                color = if (done) colors.muted else colors.fg,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val areaName = area?.title?.takeIf { showArea && it.isNotBlank() }
            if (areaName != null || deadline != null) {
                Row(
                    Modifier.padding(top = Space.s0),
                    horizontalArrangement = Arrangement.spacedBy(Space.s2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (deadline != null) {
                        val tint = if (!done && deadline <= today) colors.red else colors.muted
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MetaIcon(Icons.Outlined.Flag, tint)
                            Spacer(Modifier.width(Space.s0))
                            MetaText(formatDate(deadline, today), tint)
                        }
                    }
                    if (areaName != null) MetaText(areaName)
                }
            }
        }
    }
}

/** A hairline between groups. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.rowX),
    ) {
        androidx.compose.material3.HorizontalDivider(color = DingenTheme.colors.line, thickness = 1.dp)
    }
}

/**
 * The app icon next to the name "Dingen" (the web app's AppMark): in the
 * menu's head and on the sign-in screen. Decorative: the name beside it
 * says what it is.
 */
@Composable
fun AppMark(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_app_mark),
        contentDescription = null,
        modifier = modifier.size(size).testTag("app-mark"),
    )
}
