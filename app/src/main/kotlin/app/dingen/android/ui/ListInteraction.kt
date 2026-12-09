package app.dingen.android.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import app.dingen.core.Edits
import app.dingen.core.MoveTarget
import app.dingen.core.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A row of tasks that can be reordered by drag: the tasks in their order,
 * which key orders them, and what landing in it means for a task from
 * another group (a daypart in Today, a heading in a project).
 */
data class DropGroup(
    val key: String,
    val row: List<Task>,
    val field: Edits.OrderField,
    /** Today: landing here also plans the task for today in [daypart]. */
    val today: Boolean = false,
    val daypart: String? = null,
    /** Where a task from another group goes when it lands here; null: only within the group. */
    val target: MoveTarget? = null,
)

/** Where a drag ended: the group and the index among its rows (the dragged ones counted). */
data class Drop(val group: DropGroup, val index: Int)

/**
 * Long-press drag for a lazy list. Rows register their group while they are
 * composed; while a row is dragged it follows the finger, and on release
 * [onDrop] gets where it landed. A long press that does not move is a
 * selection instead ([onLongPress]).
 */
@Stable
class DragState(val list: LazyListState, private val scope: CoroutineScope) {
    private val groups = HashMap<Any, Pair<DropGroup, Int>>()

    var draggingKey: Any? by mutableStateOf(null)
        private set
    var offset: Float by mutableFloatStateOf(0f)
        private set
    private var moved = 0f

    /** Called while composing a row: its lazy key, its group and its index in the group. */
    fun register(key: Any, group: DropGroup, index: Int) {
        groups[key] = group to index
    }

    private fun info(key: Any): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    fun start(key: Any) {
        draggingKey = key
        offset = 0f
        moved = 0f
    }

    fun drag(dy: Float) {
        offset += dy
        moved += abs(dy)
        val item = draggingKey?.let { info(it) } ?: return
        // Scroll when the row comes near an edge of the list.
        val top = item.offset + offset
        val bottom = top + item.size
        val edge = 64f
        val step = when {
            top < list.layoutInfo.viewportStartOffset + edge -> -24f
            bottom > list.layoutInfo.viewportEndOffset - edge -> 24f
            else -> 0f
        }
        if (step != 0f) {
            scope.launch {
                val consumed = list.scrollBy(step)
                offset += consumed
            }
        }
    }

    /** Ends the drag: the drop place, or null when nothing moved or it ended outside a group. */
    fun end(): Drop? {
        val key = draggingKey ?: return null
        val wasMoved = moved > 8f
        val item = info(key)
        val from = groups[key]?.first
        val result = if (!wasMoved || item == null || from == null) {
            null
        } else {
            val center = item.offset + offset + item.size / 2f
            val over = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key != key && center >= it.offset && center < it.offset + it.size && groups[it.key] != null }
            when {
                over == null -> null
                else -> {
                    val (group, overIndex) = groups.getValue(over.key)
                    if (group.key != from.key && group.target == null && !group.today) {
                        null
                    } else {
                        // The index counts the rows above the drop place, the dragged one included.
                        val below = center > over.offset + over.size / 2f
                        Drop(group, (if (below) overIndex + 1 else overIndex).coerceAtLeast(0))
                    }
                }
            }
        }
        draggingKey = null
        offset = 0f
        return result
    }

    fun wasLongPressOnly(): Boolean = moved <= 8f

    /** True once the finger moved far enough to make the long press a drag. */
    fun isMoving(): Boolean = moved > 8f

    private var longPressEndedAt = 0L

    /**
     * True right after a long press or a drag ended: the row's own click
     * handler may still see the release as a tap, which must not count.
     */
    fun swallowClick(): Boolean = draggingKey != null || android.os.SystemClock.uptimeMillis() - longPressEndedAt < 400

    internal fun markEnded() {
        longPressEndedAt = android.os.SystemClock.uptimeMillis()
    }

    fun cancel() {
        draggingKey = null
        offset = 0f
    }

    fun groupOf(key: Any): DropGroup? = groups[key]?.first
}

/** The look of a row while it is dragged: lifted above the others, following the finger. */
fun Modifier.dragged(state: DragState?, key: Any): Modifier =
    if (state == null) {
        this
    } else {
        this
            .zIndex(if (state.draggingKey == key) 1f else 0f)
            .graphicsLayer {
                if (state.draggingKey == key) {
                    translationY = state.offset
                    shadowElevation = 8f
                    alpha = 0.96f
                }
            }
    }

/**
 * Long press: the moment it registers, with the finger still down, the row
 * is selected ([select] returns true when it added the row) and the phone
 * ticks, so the selection shows before the finger lifts. When the finger
 * then moves, the long press becomes a drag: a row selected by this press
 * is unselected again ([unselect]) and it is dragged as before; [onDrop]
 * gets the drop place. Released without moving, a row that was already
 * selected is unselected ([onLongPress]).
 */
fun Modifier.longPressDrag(
    state: DragState?,
    key: Any,
    haptics: HapticFeedback,
    select: () -> Boolean,
    unselect: () -> Unit,
    onLongPress: () -> Unit,
    onDrop: (Drop) -> Unit,
): Modifier =
    if (state == null) {
        this
    } else {
        this.pointerInput(key) {
            var added = false
            val end = {
                val provisional = added
                added = false
                finish(state, onLongPress = { if (!provisional) onLongPress() }, onDrop)
            }
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.start(key)
                    added = select()
                },
                onDrag = { change, amount ->
                    change.consume()
                    state.drag(amount.y)
                    if (added && state.isMoving()) {
                        added = false
                        unselect()
                    }
                },
                // The row's own click handler takes the release, which the
                // detector then reports as a cancel: both end the gesture.
                onDragEnd = { end() },
                onDragCancel = { end() },
            )
        }
    }

/** The tasks selected on the current page. A long press starts a selection; taps then add and remove. */
@Stable
class Selection {
    var ids: List<String> by mutableStateOf(emptyList())
        private set

    val active: Boolean get() = ids.isNotEmpty()

    fun contains(id: String): Boolean = id in ids

    fun toggle(id: String) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun clear() {
        ids = emptyList()
    }

    /** Drops what is no longer there (deleted, or moved out of sight by sync). */
    fun keepOnly(present: Set<String>) {
        if (ids.any { it !in present }) ids = ids.filter { it in present }
    }
}

private fun finish(state: DragState, onLongPress: () -> Unit, onDrop: (Drop) -> Unit) {
    if (state.draggingKey == null) return
    state.markEnded()
    val longPressOnly = state.wasLongPressOnly()
    val drop = state.end()
    if (longPressOnly) onLongPress() else drop?.let(onDrop)
}

/**
 * A task whose checkbox was just clicked stays in its place for
 * [CHECKED_LINGER_MS], so the action registers and can be undone: the
 * checkbox again within that time puts it back, in place. Every click
 * starts that task's time anew, and every task has its own.
 */
@Stable
class Lingering(private val scope: CoroutineScope, private val ms: Long = CHECKED_LINGER_MS) {
    var ids: Set<String> by mutableStateOf(emptySet())
        private set
    private val timers = HashMap<String, kotlinx.coroutines.Job>()

    fun hold(id: String) {
        timers.remove(id)?.cancel()
        ids = ids + id
        timers[id] = scope.launch {
            kotlinx.coroutines.delay(ms)
            timers.remove(id)
            ids = ids - id
        }
    }
}

/** What the current page filters on; a new task made there takes the tag. */
@Stable
class PageFilter {
    var tagId: String? by mutableStateOf(null)
}

private class Last<T>(var value: T)

/**
 * [items] with the lingering ones kept where they stood, as they are
 * [now] (see [Linger.keep]). Remembers what the list showed last per [key].
 */
@androidx.compose.runtime.Composable
fun <T> lingeredItems(key: String, items: List<T>, lingering: Set<String>, pin: Boolean = false, id: (T) -> String, now: (T) -> T?): List<T> {
    val previous = androidx.compose.runtime.remember(key) { Last<List<T>>(emptyList()) }
    val result = Linger.keep(previous.value, items, lingering, pin, id, now)
    previous.value = result
    return result
}

/** [tasks] with the lingering ones that just left it put back where they were, as they are now. */
@androidx.compose.runtime.Composable
fun lingered(key: String, tasks: List<Task>, account: app.dingen.core.Account, lingering: Set<String>, pin: Boolean = false): List<Task> =
    lingeredItems(key, tasks, lingering, pin, { it.id }) { old -> account.tasksById[old.id]?.takeIf { !it.deleted } }
