package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.R
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.EntityTypes
import app.dingen.core.OrderKeys
import app.dingen.core.Status

/**
 * The top bar while tasks are selected: Cancel, how many, and what can be
 * done with them (the web app's phone toolbar: Done, When, Move, Tags,
 * Delete). Assigning needs the members of a space and comes with Phase B.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(selection: Selection, onSheet: (String) -> Unit, onComplete: () -> Unit) {
    val colors = DingenTheme.colors
    TopAppBar(
        title = {
            Text(
                pluralStringResource(R.plurals.selection_count, selection.ids.size, selection.ids.size),
                style = Type.lg,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        },
        navigationIcon = {
            IconButton(onClick = selection::clear, modifier = Modifier.testTag("selection-cancel")) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
            }
        },
        actions = {
            IconButton(onClick = onComplete, modifier = Modifier.testTag("selection-done")) {
                Icon(Icons.Outlined.CheckCircleOutline, contentDescription = stringResource(R.string.selection_complete))
            }
            IconButton(onClick = { onSheet("when") }, modifier = Modifier.testTag("selection-when")) {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.field_when))
            }
            IconButton(onClick = { onSheet("move") }, modifier = Modifier.testTag("selection-move")) {
                Icon(Icons.Outlined.DriveFileMove, contentDescription = stringResource(R.string.move_title))
            }
            IconButton(onClick = { onSheet("tags") }, modifier = Modifier.testTag("selection-tags")) {
                Icon(Icons.Outlined.Sell, contentDescription = stringResource(R.string.field_tags))
            }
            if (selection.ids.size == 1) {
                // A reminder needs a date; the sheet says nothing when the task has none.
                IconButton(onClick = { onSheet("reminder") }, modifier = Modifier.testTag("selection-reminder")) {
                    Icon(Icons.Outlined.NotificationsNone, contentDescription = stringResource(R.string.field_reminder))
                }
                IconButton(onClick = { onSheet("assign") }, modifier = Modifier.testTag("selection-assign")) {
                    Icon(Icons.Outlined.PersonAddAlt, contentDescription = stringResource(R.string.assign))
                }
            }
            IconButton(onClick = { onSheet("delete") }, modifier = Modifier.testTag("selection-delete")) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.selection_delete))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.tint,
            titleContentColor = colors.fg,
            navigationIconContentColor = colors.fg,
            actionIconContentColor = colors.fg,
        ),
    )
}

/** The sheets of the selection bar. When, Move and Tags act on the open tasks among the selection. */
@Composable
fun SelectionSheets(which: String?, selection: Selection, snapshot: Snapshot, editor: Editor, onDone: () -> Unit) {
    if (which == null) return
    val account = snapshot.account
    val selected = selection.ids.mapNotNull { account.tasksById[it] }
    val open = selected.filter { it.status == Status.OPEN }
    val first = open.firstOrNull()
    when (which) {
        "when" -> if (first == null) onDone() else WhenSheet(first.whenValue, first.daypart, snapshot.today, forProject = false, onPick = { whenValue, daypart, close ->
            // With several, a later date keeps each task's own evening; Today, This Evening
            // and the Evening switch set it for all.
            editor.setWhen(open.map { it.id }, whenValue, daypart, keepOwnDaypart = open.size > 1 && !close)
            if (close) {
                onDone()
                selection.clear()
            }
        }, onDismiss = onDone)
        "move" -> if (first == null) onDone() else MoveSheet(snapshot, first.projectId, first.headingId, first.areaId, onPick = {
            editor.move(open.map { t -> t.id }, it)
            selection.clear()
        }, onDismiss = onDone)
        "tags" -> if (first == null) onDone() else TagsSheet(snapshot, open.map { it.id }, onToggle = { tagId, on ->
            editor.toggleTag(open.map { it.id }, tagId, on)
        }, onAdd = { editor.addTag(open.map { t -> t.id }, it) }, onDismiss = onDone)
        "reminder" -> if (first == null || first.whenDate == null) onDone() else ReminderSheet(
            first.reminder?.daysBefore, first.reminder?.time, app.dingen.core.Dayparts.startTime(first.daypart),
            onPick = { days, time -> editor.setReminder(first, days, time) },
            onDismiss = {
                onDone()
                selection.clear()
            },
        )
        "assign" -> if (first == null) onDone() else {
            val session by (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.dingen.android.DingenApplication).repository.session.collectAsStateWithLifecycle()
            val userId = session?.userId
            AssigneeSheet(first, snapshot, userId, editor, onDismiss = {
                onDone()
                selection.clear()
            })
        }
        "delete" -> ConfirmDialog(
            pluralStringResource(R.plurals.selection_delete_question, selected.size, selected.size),
            null,
            pluralStringResource(R.plurals.selection_delete_confirm, selected.size, selected.size),
            onConfirm = {
                editor.deleteTasks(selected.map { it.id })
                selection.clear()
            },
            onDismiss = onDone,
        )
        else -> onDone()
    }
}

/** Tags: rename and delete, with the number of open tasks that carry each. */
@Composable
fun TagsPage(snapshot: Snapshot, editor: Editor) {
    val colors = DingenTheme.colors
    val account = snapshot.account
    // The shared rules of conformance/tag-tree.json.
    val nodes = app.dingen.core.TagTree.tree(account.tags)
    val tags = nodes.map { it.tag }
    val counts = app.dingen.core.TagTree.openTaskCounts(account.tasks)
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var moving by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    val takenText = stringResource(R.string.tag_name_taken)
    val context = androidx.compose.ui.platform.LocalContext.current
    LazyColumn(Modifier.fillMaxSize()) {
        item { PageTitle(stringResource(R.string.tags_title)) }
        item {
            androidx.compose.material3.OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(stringResource(R.string.tag_new)) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                    when (app.dingen.core.TagTree.nameIssue(account.tags, null, draft) { null }) {
                        null -> {
                            editor.newTag(draft)
                            draft = ""
                        }
                        "taken" -> android.widget.Toast.makeText(context, takenText, android.widget.Toast.LENGTH_SHORT).show()
                        else -> Unit
                    }
                }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.rowX, vertical = Space.s2).testTag("tag-new"),
            )
        }
        if (tags.isEmpty()) item { EmptyState(stringResource(R.string.tags_empty_title), stringResource(R.string.tags_empty_hint)) }
        items(tags.size, key = { tags[it].id }) { index ->
            val tag = tags[index]
            val depth = nodes[index].depth
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { renaming = tag.id }
                    .heightIn(min = 48.dp)
                    .padding(start = Space.rowX + (depth * 20).dp, end = Space.s1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Sell, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.rowGap))
                Text(tag.title, style = Type.md, color = colors.fg, modifier = Modifier.weight(1f))
                counts[tag.id]?.let { Text(it.toString(), style = Type.sm, color = colors.muted) }
                IconButton(onClick = { moving = tag.id }) { Icon(Icons.Outlined.DriveFileMove, contentDescription = stringResource(R.string.tag_move_under), tint = colors.muted) }
                IconButton(onClick = { renaming = tag.id }) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.rename), tint = colors.muted) }
                IconButton(onClick = { deleting = tag.id }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.delete), tint = colors.muted) }
            }
        }
    }
    renaming?.let { id ->
        val tag = account.tagsById[id] ?: return@let
        val taken = takenText
        TextDialog(stringResource(R.string.rename), tag.title, stringResource(R.string.tag_title), onSave = {
            // The space of a tag is not known here, so a name counts as taken
            // when any other tag has it (tag-tree.json: unknown space = every space).
            when (app.dingen.core.TagTree.nameIssue(account.tags, id, it) { null }) {
                null -> editor.rename(EntityTypes.TAG, id, it)
                "taken" -> android.widget.Toast.makeText(context, taken, android.widget.Toast.LENGTH_SHORT).show()
                else -> Unit
            }
        }, onDismiss = { renaming = null })
    }
    deleting?.let { id ->
        val hasChildren = account.tags.any { !it.deleted && it.parentId == id }
        ConfirmDialog(stringResource(R.string.tag_delete_question), stringResource(if (hasChildren) R.string.tag_delete_parent_hint else R.string.tag_delete_hint), stringResource(R.string.delete), onConfirm = {
            editor.deleteTag(id)
        }, onDismiss = { deleting = null })
    }
    moving?.let { id ->
        val tag = account.tagsById[id] ?: return@let
        // Not under itself or its own tags (tag-tree.json validParents).
        val parents = app.dingen.core.TagTree.validParents(account.tags, id) { null }
        Sheet(stringResource(R.string.tag_move_under), onDismiss = { moving = null }) {
            SheetRow(stringResource(R.string.tag_top_level), {
                moving = null
                editor.change(EntityTypes.TAG, id, "parentId" to kotlinx.serialization.json.JsonNull)
            }, selected = tag.parentId == null)
            for (node in parents) {
                SheetRow(node.tag.title, {
                    moving = null
                    editor.change(EntityTypes.TAG, id, "parentId" to kotlinx.serialization.json.JsonPrimitive(node.tag.id))
                }, selected = tag.parentId == node.tag.id, indent = node.depth)
            }
        }
    }
}
