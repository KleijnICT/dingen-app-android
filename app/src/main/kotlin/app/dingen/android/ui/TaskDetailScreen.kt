package app.dingen.android.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.ui.platform.toClipEntry
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.ChecklistItem
import app.dingen.core.Dayparts
import app.dingen.core.Status
import app.dingen.core.Task
import app.dingen.core.When

/**
 * Text that is edited in place and written when the field loses focus,
 * when the keyboard's action is pressed, or when the page goes away: one
 * change per edit, not per letter. A change from elsewhere shows when the
 * field is not being edited.
 */
@Composable
fun InlineText(
    value: String,
    onCommit: (String) -> Unit,
    style: TextStyle,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    color: Color = DingenTheme.colors.fg,
    textDecoration: TextDecoration? = null,
    /** A title: it wraps, but Enter ends the edit instead of starting a new line. */
    enterCommits: Boolean = singleLine,
    /** Instead of only ending the edit, Enter hands over the text (a new task's title, entities.md §6.3). */
    onEnter: ((String) -> Unit)? = null,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
) {
    var text by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(text)
    val commit by rememberUpdatedState(onCommit)
    val original by rememberUpdatedState(value)
    val focusManager = LocalFocusManager.current
    fun save() {
        if (latest != original) commit(latest)
    }
    DisposableEffect(Unit) { onDispose { if (latest != original) commit(latest) } }
    // A pause in typing writes too: a sheet or another window can open
    // without this field losing focus.
    LaunchedEffect(text) {
        if (text != original) {
            delay(1000)
            save()
        }
    }
    Box(modifier) {
        BasicTextField(
            value = text,
            onValueChange = {
                if (enterCommits && it.contains('\n')) {
                    if (typedEnter(text, it)) {
                        text = it.replace("\n", "")
                        if (onEnter != null) onEnter(text) else focusManager.clearFocus()
                    } else {
                        // A pasted line break becomes a space.
                        text = it.replace("\n", " ")
                    }
                } else {
                    text = it
                }
            },
            textStyle = style.copy(color = color, textDecoration = textDecoration),
            singleLine = singleLine,
            cursorBrush = SolidColor(DingenTheme.colors.accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (enterCommits) ImeAction.Done else ImeAction.Default,
            ),
            keyboardActions = KeyboardActions(onDone = {
                if (onEnter != null) {
                    onEnter(latest)
                } else {
                    save()
                    focusManager.clearFocus()
                }
            }),
            modifier = Modifier
                .fillMaxWidth()
                .let { m -> focusRequester?.let { m.focusRequester(it) } ?: m }
                .onFocusChanged {
                    if (focused && !it.isFocused) save()
                    focused = it.isFocused
                },
        )
        if (text.isEmpty()) Text(placeholder, style = style, color = DingenTheme.colors.muted)
    }
}

/** True when [after] is [before] with one line break typed into it: Enter, not a paste. */
internal fun typedEnter(before: String, after: String): Boolean =
    after.length == before.length + 1 && after.count { it == '\n' } == 1 && after.replace("\n", "") == before

/** One line of the task page: an icon, what it is, and its value; tap to change it. */
@Composable
private fun Field(
    icon: ImageVector,
    label: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: Color = DingenTheme.colors.fg,
    onClear: (() -> Unit)? = null,
) {
    val colors = DingenTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = Space.rowX, vertical = Space.s2)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Space.rowGap))
        Text(label, style = Type.sm, color = colors.muted, modifier = Modifier.width(96.dp))
        Text(value ?: "", style = Type.md, color = valueColor, modifier = Modifier.weight(1f))
        if (onClear != null && value != null) {
            val clear = stringResource(R.string.clear)
            IconButton(onClick = onClear, modifier = Modifier.size(32.dp).semantics { contentDescription = "$clear $label" }) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = colors.muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Which sheet of the task page is open. */
private enum class TaskSheet { WHEN, DEADLINE, DURATION, REMINDER, REPEAT, MOVE, TAGS, ASSIGNEE }

/**
 * A task as a page that edits in place: title, notes, when, reminder,
 * deadline, duration, repeat, list, tags and checklist. The fields without
 * a value sit under "Add", as in the web app's task panel.
 */
@Composable
fun TaskDetail(
    task: Task,
    snapshot: Snapshot,
    userId: String?,
    editor: Editor,
    onOpenProject: (String) -> Unit,
    onClose: () -> Unit,
    /** Just made with the New task button: Notes, When and List open, the title focused (entities.md §6.3). */
    isNew: Boolean = false,
    /** Enter in a new task's title: save it and open the next new task in the same place. */
    onNext: () -> Unit = {},
) {
    val colors = DingenTheme.colors
    val titleFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(task.id, isNew) { if (isNew) runCatching { titleFocus.requestFocus() } }
    val today = snapshot.today
    val done = task.status != Status.OPEN
    val template = task.templateId?.let { snapshot.account.tasksById[it] }?.takeIf { !it.deleted }
    val checklist = snapshot.containers.checklistByTask[task.id]
    var sheet by rememberSaveable(task.id) { mutableStateOf<TaskSheet?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showAdd by rememberSaveable(task.id) { mutableStateOf(false) }
    var addingItem by rememberSaveable(task.id) { mutableStateOf(false) }
    val ids = listOf(task.id)
    val dingenApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication
    val agents by dingenApp.agents.agents.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { dingenApp.agents.refresh() }
    val hasAgents = agents.isNotEmpty()
    val clipboard = androidx.compose.ui.platform.LocalClipboard.current
    val linkScope = androidx.compose.runtime.rememberCoroutineScope()

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Space.rowX, end = Space.s1, top = Space.s2, bottom = Space.s2),
            verticalAlignment = Alignment.Top,
        ) {
            CheckButton(task, onToggle = { editor.toggleTask(task.id) }, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(Space.rowGap))
            InlineText(
                value = task.title,
                onCommit = { editor.setTitle(task.id, it) },
                style = Type.lg.copy(fontSize = Type.xl.fontSize.times(0.8f), lineHeight = Type.xl.lineHeight.times(0.85f)),
                placeholder = stringResource(R.string.task_title_placeholder),
                singleLine = false,
                enterCommits = true,
                color = if (done) colors.muted else colors.fg,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                onEnter = if (isNew) { text ->
                    // Enter in an empty title closes; with a title the next new task opens.
                    if (text.isBlank()) {
                        onClose()
                    } else {
                        editor.setTitle(task.id, text)
                        onNext()
                    }
                } else null,
                focusRequester = titleFocus,
                modifier = Modifier.weight(1f).padding(top = 2.dp).testTag("task-title"),
            )
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.testTag("task-menu")) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = colors.muted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.task_copy_link)) },
                        leadingIcon = { Icon(Icons.Outlined.Link, null) },
                        onClick = {
                            menu = false
                            val server = dingenApp.repository.session.value?.serverUrl ?: return@DropdownMenuItem
                            linkScope.launch { clipboard.setClipEntry(android.content.ClipData.newPlainText("Dingen", TaskLinks.webLink(server, task.id)).toClipEntry()) }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.task_duplicate)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = {
                            menu = false
                            editor.duplicateTask(task.id)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.task_convert)) },
                        leadingIcon = { Icon(Icons.Outlined.Transform, null) },
                        onClick = {
                            menu = false
                            editor.convertToProject(task.id)?.let(onOpenProject)
                        },
                        modifier = Modifier.testTag("task-convert"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete), color = colors.red) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = colors.red) },
                        onClick = {
                            menu = false
                            confirmDelete = true
                        },
                        modifier = Modifier.testTag("task-delete"),
                    )
                }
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

        InlineText(
            value = task.notes,
            onCommit = { editor.setNotes(task.id, it) },
            style = Type.md,
            placeholder = stringResource(R.string.field_notes),
            singleLine = false,
            modifier = Modifier.fillMaxWidth().padding(start = Space.rowX + Space.check + Space.rowGap, end = Space.rowX, bottom = Space.s3).testTag("task-notes"),
        )

        NotesLinks(task.notes)

        val whenText = when (val w = task.whenValue) {
            When.Inbox -> stringResource(R.string.list_inbox)
            When.Anytime -> stringResource(R.string.list_anytime)
            When.Someday -> stringResource(R.string.list_someday)
            // "Today", "This Evening", "Friday · evening".
            is When.OnDate -> when {
                w.date <= today -> stringResource(if (task.daypart != null) R.string.when_evening else R.string.date_today)
                else -> listOfNotNull(formatDate(w.date, today), task.daypart?.let { eveningMark() }).joinToString(" · ")
            }
        }
        Field(Icons.Outlined.CalendarToday, stringResource(R.string.field_when), whenText, { sheet = TaskSheet.WHEN }, Modifier.testTag("field-when"))
        val reminder = task.reminder?.takeIf { task.whenDate != null }
        if (reminder != null) {
            Field(Icons.Outlined.NotificationsNone, stringResource(R.string.field_reminder), formatReminder(reminder), { sheet = TaskSheet.REMINDER },
                onClear = { editor.setReminder(task, null, null) })
        }
        task.deadline?.let {
            Field(
                Icons.Outlined.Flag,
                stringResource(R.string.field_deadline),
                formatDate(it, today),
                { sheet = TaskSheet.DEADLINE },
                valueColor = if (!done && it <= today) colors.red else colors.fg,
                onClear = { editor.setDeadline(task.id, null) },
            )
        }
        task.duration?.let {
            Field(Icons.Outlined.Timer, stringResource(R.string.field_duration), formatDuration(it), { sheet = TaskSheet.DURATION },
                onClear = { editor.setDuration(ids, null) })
        }
        template?.repeat?.let { Field(Icons.Outlined.Repeat, stringResource(R.string.field_repeat), formatRepeat(it, today), { sheet = TaskSheet.REPEAT }) }
        val place = placeName(task, snapshot)
        // A new task shows List even while it has none, ready to be filled in.
        if (place != null || isNew) Field(Icons.Outlined.Folder, stringResource(R.string.field_place), place, { sheet = TaskSheet.MOVE }, Modifier.testTag("field-place"))
        val tags = task.tagIds.mapNotNull { snapshot.account.tagsById[it]?.takeIf { tag -> !tag.deleted }?.title }
        if (tags.isNotEmpty()) Field(Icons.Outlined.Sell, stringResource(R.string.field_tags), tags.joinToString(", ") { "#$it" }, { sheet = TaskSheet.TAGS })
        task.assigneeId?.let { assignee ->
            Field(Icons.Outlined.PersonOutline, stringResource(R.string.field_assignee), assigneeName(assignee, userId), { sheet = TaskSheet.ASSIGNEE },
                onClear = { editor.setAssignee(task.id, null) })
        }

        // The fields without a value, behind one quiet "Add".
        val missing = buildList {
            if (reminder == null && task.whenDate != null) add(Triple(R.string.field_reminder, Icons.Outlined.NotificationsNone, TaskSheet.REMINDER))
            if (task.deadline == null) add(Triple(R.string.field_deadline, Icons.Outlined.Flag, TaskSheet.DEADLINE))
            if (task.duration == null) add(Triple(R.string.field_duration, Icons.Outlined.Timer, TaskSheet.DURATION))
            if (template == null && !done) add(Triple(R.string.field_repeat, Icons.Outlined.Repeat, TaskSheet.REPEAT))
            if (task.projectId == null && task.areaId == null && !isNew) add(Triple(R.string.field_place, Icons.Outlined.Folder, TaskSheet.MOVE))
            if (tags.isEmpty()) add(Triple(R.string.field_tags, Icons.Outlined.Sell, TaskSheet.TAGS))
            // Assigning is offered when there are agents (the web app's `useful`).
            if (task.assigneeId == null && hasAgents) add(Triple(R.string.field_assignee, Icons.Outlined.PersonOutline, TaskSheet.ASSIGNEE))
        }
        val hasChecklist = checklist != null && checklist.total > 0
        if (missing.isNotEmpty() || !hasChecklist) {
            if (!showAdd) {
                Field(Icons.Outlined.Add, stringResource(R.string.add), null, { showAdd = true }, Modifier.testTag("field-add"))
            } else {
                for ((label, icon, target) in missing) {
                    Field(icon, stringResource(label), null, { sheet = target }, Modifier.testTag("add-" + target.name.lowercase()))
                }
                if (!hasChecklist) Field(Icons.Outlined.Add, stringResource(R.string.field_checklist), null, { addingItem = true }, Modifier.testTag("add-checklist"))
            }
        }

        if (hasChecklist || addingItem) {
            SectionHeading(
                stringResource(R.string.field_checklist) +
                    if (checklist != null && checklist.total > 0) "  " + stringResource(R.string.checklist_progress, checklist.done, checklist.total) else "",
            )
            checklist?.items?.forEachIndexed { index, item -> ChecklistRow(item, index, checklist.items.size, editor) }
            NewChecklistItem(focus = addingItem, onAdd = { editor.addChecklistItem(task.id, it) })
        }
        Spacer(Modifier.height(Space.s7))
    }

    when (sheet) {
        TaskSheet.WHEN -> WhenSheet(task.whenValue, task.daypart, today, forProject = false, onPick = { whenValue, daypart, close ->
            editor.setWhen(ids, whenValue, daypart)
            if (close) sheet = null
        }, onDismiss = { sheet = null })
        TaskSheet.DEADLINE -> DateDialog(task.deadline, today, onPick = { editor.setDeadline(task.id, it) }, onDismiss = { sheet = null })
        TaskSheet.DURATION -> DurationSheet(task.duration, onPick = { editor.setDuration(ids, it) }, onDismiss = { sheet = null })
        TaskSheet.REMINDER -> ReminderSheet(
            task.reminder?.daysBefore, task.reminder?.time, Dayparts.startTime(task.daypart),
            onPick = { days, time -> editor.setReminder(task, days, time) }, onDismiss = { sheet = null },
        )
        TaskSheet.REPEAT -> RepeatSheet(
            template?.repeat, today,
            onSave = { editor.setRepeat(task.id, it) },
            onStop = if (template != null) ({ editor.stopRepeat(task.id) }) else null,
            onDismiss = { sheet = null },
        )
        TaskSheet.MOVE -> MoveSheet(snapshot, task.projectId, task.headingId, task.areaId, onPick = { editor.move(ids, it) }, onDismiss = { sheet = null })
        TaskSheet.ASSIGNEE -> AssigneeSheet(task, snapshot, userId, editor, onDismiss = { sheet = null })
        TaskSheet.TAGS -> TagsSheet(snapshot, ids, onToggle = { tagId, on -> editor.toggleTag(ids, tagId, on) }, onAdd = { editor.addTag(ids, it) }, onDismiss = { sheet = null })
        null -> Unit
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.task_delete_question),
            text = null,
            confirm = stringResource(R.string.delete),
            onConfirm = {
                onClose()
                editor.deleteTasks(ids)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The task circle as a button: completes an open task, reopens a closed one. */
@Composable
fun CheckButton(task: Task, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(if (task.status == Status.OPEN) R.string.task_mark_done else R.string.task_mark_open)
    Box(
        modifier
            .size(Space.check + 12.dp)
            .padding(0.dp)
            .clickable(role = Role.Checkbox, onClickLabel = label, onClick = onToggle)
            .semantics { contentDescription = label }
            .testTag("check-" + task.id),
        contentAlignment = Alignment.TopStart,
    ) {
        CheckCircle(task.status, someday = task.whenValue == When.Someday)
    }
}

@Composable
private fun ChecklistRow(item: ChecklistItem, index: Int, count: Int, editor: Editor) {
    val colors = DingenTheme.colors
    var menu by remember { mutableStateOf(false) }
    val doneText = stringResource(R.string.state_done)
    val openText = stringResource(R.string.state_open)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Space.rowX, end = Space.s1)
            .heightIn(min = 40.dp)
            .semantics { stateDescription = if (item.done) doneText else openText },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val label = stringResource(if (item.done) R.string.checklist_mark_open else R.string.checklist_mark_done)
        Box(
            Modifier
                .size(28.dp)
                .clickable(role = Role.Checkbox, onClickLabel = label) { editor.setChecklistDone(item.id, !item.done) }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            CheckCircle(if (item.done) Status.COMPLETED else Status.OPEN, someday = false, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(Space.s2))
        InlineText(
            value = item.title,
            onCommit = { if (it.isBlank()) editor.removeChecklistItem(item.id) else editor.renameChecklistItem(item.id, it) },
            style = Type.md,
            placeholder = stringResource(R.string.checklist_item),
            // A long item runs onto more lines; Enter still ends the edit.
            singleLine = false,
            enterCommits = true,
            color = if (item.done) colors.muted else colors.fg,
            textDecoration = if (item.done) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more), tint = colors.muted, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (index > 0) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, onClick = {
                        menu = false
                        editor.moveChecklistItem(item.id, index - 1)
                    })
                }
                if (index < count - 1) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, onClick = {
                        menu = false
                        editor.moveChecklistItem(item.id, index + 1)
                    })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.checklist_remove), color = colors.red) }, onClick = {
                    menu = false
                    editor.removeChecklistItem(item.id)
                })
            }
        }
    }
}

/** The empty line under the checklist: type and press Enter to add an item, and the next. */
@Composable
private fun NewChecklistItem(focus: Boolean, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(focus) { if (focus) requester.requestFocus() }
    Row(
        Modifier.fillMaxWidth().padding(start = Space.rowX, end = Space.rowX).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Add, contentDescription = null, tint = DingenTheme.colors.muted, modifier = Modifier.size(28.dp).padding(5.dp))
        Spacer(Modifier.width(Space.s2))
        Box(Modifier.weight(1f)) {
            BasicTextField(
                value = text,
                onValueChange = {
                    if (typedEnter(text, it)) {
                        // Enter adds the item, as the keyboard's Done does.
                        if (text.isNotBlank()) onAdd(text.trim())
                        text = ""
                    } else {
                        text = it.replace("\n", " ")
                    }
                },
                textStyle = Type.md.copy(color = DingenTheme.colors.fg),
                // A long item runs onto more lines while it is typed.
                singleLine = false,
                cursorBrush = SolidColor(DingenTheme.colors.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (text.isNotBlank()) onAdd(text.trim())
                    text = ""
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(requester).testTag("checklist-new"),
            )
            if (text.isEmpty()) Text(stringResource(R.string.checklist_add), style = Type.md, color = DingenTheme.colors.muted)
        }
    }
}

/** The links in notes, each opening in the browser (the notes themselves are edited as text). */
@Composable
fun NotesLinks(notes: String) {
    val links = remember(notes) { Links.find(notes) }
    if (links.isEmpty()) return
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    for ((text, href) in links) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { runCatching { uriHandler.openUri(href) } }
                .heightIn(min = 40.dp)
                .padding(start = Space.rowX + Space.check + Space.rowGap, end = Space.rowX),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = DingenTheme.colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(Space.s2))
            Text(text, style = Type.sm, color = DingenTheme.colors.accent, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}
