package app.dingen.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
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

/** One button of the selection bar. */
private class BarAction(val tag: String, val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** The buttons of the selection bar that have a fixed place (entities.md §11); Complete stands apart. */
internal enum class BarButton { WHEN, MOVE, TAGS, ASSIGN, DELETE }

/**
 * How the selection bar uses its width: the buttons that show, those in ⋮
 * (both in bar order), whether ⋮ shows, and whether the title is the full
 * text ("2 selected") or only the number.
 */
internal data class BarPlan(val shown: List<BarButton>, val more: List<BarButton>, val menu: Boolean, val fullTitle: Boolean)

/**
 * The selection bar of entities.md §11, the same on every platform and at
 * every width: When, Move, Tags, Assign, Delete, ⋮, then after a gap of 16 dp
 * Complete, so a slip of the finger never completes the selection. Short of
 * room, Assign, Tags, Move and Delete go into ⋮ in that order; When and
 * Complete always stay. The close button and the title come first.
 */
internal object SelectionBarLayout {
    /** An icon button. */
    const val BUTTON = 48f

    /** The close button with the bar's padding at both ends and the gap before the title. */
    const val FIXED = 4f + BUTTON + 4f + 4f

    /** The gap before Complete. */
    const val GAP = 16f

    val ORDER = listOf(BarButton.WHEN, BarButton.MOVE, BarButton.TAGS, BarButton.ASSIGN, BarButton.DELETE)

    /** Which go into ⋮ first when there is no room. */
    val OVERFLOW = listOf(BarButton.ASSIGN, BarButton.TAGS, BarButton.MOVE, BarButton.DELETE)

    /**
     * The buttons in the bar and in ⋮ for [slots] places, ⋮ itself taking one
     * when it shows. [extras]: other actions that are always in ⋮ (a reminder).
     */
    fun split(present: List<BarButton>, slots: Int, extras: Boolean): Pair<List<BarButton>, List<BarButton>> {
        val ordered = ORDER.filter { it in present }
        if (ordered.size <= if (extras) slots - 1 else slots) return ordered to emptyList()
        val keep = slots - 1
        val out = mutableSetOf<BarButton>()
        for (b in OVERFLOW) {
            if (ordered.size - out.size <= keep) break
            if (b in ordered) out += b
        }
        return ordered.filter { it !in out } to ordered.filter { it in out }
    }

    /** All widths in dp. The title keeps room for at least the number. */
    fun plan(width: Float, present: List<BarButton>, extras: Boolean, fullTitle: Float, numberTitle: Float): BarPlan {
        val room = width - FIXED - GAP - BUTTON
        val slots = kotlin.math.floor((room - numberTitle) / BUTTON).toInt().coerceAtLeast(0)
        val (shown, more) = split(present, slots, extras)
        val menu = extras || more.isNotEmpty()
        val titleRoom = room - (shown.size + if (menu) 1 else 0) * BUTTON
        return BarPlan(shown, more, menu, fullTitle <= titleRoom)
    }
}

/**
 * The top bar while tasks are selected: Cancel, how many, and what can be
 * done with them, in the order of [SelectionBarLayout].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(selection: Selection, onSheet: (String) -> Unit, onComplete: () -> Unit) {
    val colors = DingenTheme.colors
    val count = selection.ids.size
    val actions = mapOf(
        BarButton.WHEN to BarAction("selection-when", Icons.Outlined.CalendarMonth, stringResource(R.string.field_when)) { onSheet("when") },
        BarButton.MOVE to BarAction("selection-move", Icons.Outlined.DriveFileMove, stringResource(R.string.move_title)) { onSheet("move") },
        BarButton.TAGS to BarAction("selection-tags", Icons.Outlined.Sell, stringResource(R.string.field_tags)) { onSheet("tags") },
        BarButton.ASSIGN to BarAction("selection-assign", Icons.Outlined.PersonAddAlt, stringResource(R.string.assign)) { onSheet("assign") },
        BarButton.DELETE to BarAction("selection-delete", Icons.Outlined.DeleteOutline, stringResource(R.string.selection_delete)) { onSheet("delete") },
    )
    // This app assigns and sets a reminder for one task at a time: with
    // several selected it has no Assign, and the reminder is an other action in ⋮.
    // Stand-alone there is nobody to assign to (standalone.md §3).
    val present = if (count == 1 && !LocalStandalone.current) SelectionBarLayout.ORDER else SelectionBarLayout.ORDER - BarButton.ASSIGN
    val extras = buildList {
        if (count == 1) add(BarAction("selection-reminder", Icons.Outlined.NotificationsNone, stringResource(R.string.field_reminder)) { onSheet("reminder") })
    }
    val full = pluralStringResource(R.plurals.selection_count, count, count)
    val number = count.toString()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    androidx.compose.material3.Surface(color = colors.tint, contentColor = colors.fg) {
        BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)) {
            val widthOf = { text: String -> with(density) { measurer.measure(text, Type.lg).size.width.toDp().value } }
            val plan = SelectionBarLayout.plan(maxWidth.value, present, extras.isNotEmpty(), widthOf(full), widthOf(number))
            var menu by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp).testTag("selection-bar"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = selection::clear, modifier = Modifier.testTag("selection-cancel")) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
                }
                Text(
                    if (plan.fullTitle) full else number,
                    style = Type.lg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                    modifier = Modifier.weight(1f).padding(start = 4.dp).testTag("selection-title")
                        .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = full },
                )
                for (button in plan.shown) {
                    val action = actions.getValue(button)
                    IconButton(onClick = action.onClick, modifier = Modifier.testTag(action.tag)) {
                        Icon(action.icon, contentDescription = action.label)
                    }
                }
                if (plan.menu) {
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.testTag("selection-more")) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            for (action in plan.more.map(actions::getValue) + extras) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(action.label) },
                                    leadingIcon = { Icon(action.icon, contentDescription = null) },
                                    onClick = {
                                        menu = false
                                        action.onClick()
                                    },
                                    modifier = Modifier.testTag(action.tag),
                                )
                            }
                        }
                    }
                }
                // Complete stands apart, last: never next to When.
                Spacer(Modifier.width(SelectionBarLayout.GAP.dp))
                IconButton(onClick = onComplete, modifier = Modifier.testTag("selection-done")) {
                    Icon(Icons.Outlined.CheckCircleOutline, contentDescription = stringResource(R.string.selection_complete))
                }
            }
        }
    }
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
