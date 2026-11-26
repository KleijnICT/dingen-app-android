package app.dingen.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.Durations
import app.dingen.core.Status
import app.dingen.core.Task
import app.dingen.core.When

/** One line of the detail page: an icon, what it is, and its value. */
@Composable
private fun Field(icon: ImageVector, label: String, value: String, valueColor: Color = DingenTheme.colors.fg) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.rowX, vertical = Space.s2)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = DingenTheme.colors.muted, modifier = Modifier.padding(top = 2.dp).size(18.dp))
        Spacer(Modifier.width(Space.rowGap))
        Text(label, style = Type.sm, color = DingenTheme.colors.muted, modifier = Modifier.width(96.dp).padding(top = 1.dp))
        Text(value, style = Type.md, color = valueColor, modifier = Modifier.weight(1f))
    }
}

/**
 * A task, read-only: everything the task carries, laid out as a page.
 * Editing comes with step 4.
 */
@Composable
fun TaskDetail(task: Task, snapshot: Snapshot, userId: String?) {
    val colors = DingenTheme.colors
    val today = snapshot.today
    val done = task.status != Status.OPEN
    val template = task.templateId?.let { snapshot.account.tasksById[it] }?.takeIf { !it.deleted }
    val checklist = snapshot.containers.checklistByTask[task.id]

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Space.rowX, end = Space.rowX, top = Space.s2, bottom = Space.s3),
            verticalAlignment = Alignment.Top,
        ) {
            CheckCircle(task.status, someday = task.whenValue == When.Someday, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.width(Space.rowGap))
            SelectionContainer {
                Text(
                    task.title.ifBlank { stringResource(R.string.untitled) },
                    style = Type.lg.copy(fontSize = Type.xl.fontSize.times(0.8f), lineHeight = Type.xl.lineHeight.times(0.85f)),
                    color = if (done) colors.muted else colors.fg,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
            }
        }
        if (done) {
            val date = localDateOf(task.completedAt)
            val text = when {
                task.status == Status.COMPLETED && date != null -> stringResource(R.string.status_completed_on, formatDate(date, today))
                task.status == Status.COMPLETED -> stringResource(R.string.status_completed)
                date != null -> stringResource(R.string.status_canceled_on, formatDate(date, today))
                else -> stringResource(R.string.status_canceled)
            }
            Text(text, style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX).padding(bottom = Space.s2))
        }

        val whenText = when (val w = task.whenValue) {
            When.Inbox -> stringResource(R.string.list_inbox)
            When.Anytime -> stringResource(R.string.list_anytime)
            When.Someday -> stringResource(R.string.list_someday)
            is When.OnDate -> listOfNotNull(formatDate(w.date, today), task.daypart?.let { daypartName(it) }).joinToString(" · ")
        }
        Field(Icons.Outlined.CalendarToday, stringResource(R.string.field_when), whenText)
        task.deadline?.let {
            Field(
                Icons.Outlined.Flag,
                stringResource(R.string.field_deadline),
                formatDate(it, today),
                valueColor = if (!done && it <= today) colors.red else colors.fg,
            )
        }
        task.duration?.let { Field(Icons.Outlined.Timer, stringResource(R.string.field_duration), Durations.format(it)) }
        task.reminder?.takeIf { task.whenDate != null }?.let {
            Field(Icons.Outlined.NotificationsNone, stringResource(R.string.field_reminder), formatReminder(it))
        }
        template?.repeat?.let { Field(Icons.Outlined.Repeat, stringResource(R.string.field_repeat), formatRepeat(it, today)) }
        placeName(task, snapshot)?.let { Field(Icons.Outlined.Folder, stringResource(R.string.field_place), it) }
        val tags = task.tagIds.mapNotNull { snapshot.account.tagsById[it]?.takeIf { tag -> !tag.deleted }?.title }
        if (tags.isNotEmpty()) Field(Icons.Outlined.Sell, stringResource(R.string.field_tags), tags.joinToString(", "))
        task.assigneeId?.let { assignee ->
            val name = when {
                userId != null && assignee == "user:$userId" -> stringResource(R.string.assignee_me)
                assignee.startsWith("agent:") -> stringResource(R.string.assignee_agent)
                else -> stringResource(R.string.assignee_someone)
            }
            Field(Icons.Outlined.PersonOutline, stringResource(R.string.field_assignee), name)
        }

        if (checklist != null && checklist.total > 0) {
            SectionHeading(stringResource(R.string.field_checklist) + "  " + stringResource(R.string.checklist_progress, checklist.done, checklist.total))
            val doneText = stringResource(R.string.state_done)
            val openText = stringResource(R.string.state_open)
            for (item in checklist.items) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.rowX, vertical = Space.s2)
                        .semantics(mergeDescendants = true) { stateDescription = if (item.done) doneText else openText },
                    verticalAlignment = Alignment.Top,
                ) {
                    CheckCircle(if (item.done) Status.COMPLETED else Status.OPEN, someday = false, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                    Spacer(Modifier.width(Space.rowGap))
                    Text(
                        item.title,
                        style = Type.md,
                        color = if (item.done) colors.muted else colors.fg,
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    )
                }
            }
        }

        if (task.notes.isNotBlank()) {
            SectionHeading(stringResource(R.string.field_notes))
            SelectionContainer {
                Text(task.notes, style = Type.md, color = colors.fg, modifier = Modifier.padding(horizontal = Space.rowX))
            }
        }
        Spacer(Modifier.height(Space.s7))
    }
}
