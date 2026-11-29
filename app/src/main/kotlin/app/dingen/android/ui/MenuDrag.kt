package app.dingen.android.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import kotlin.math.abs

/**
 * Long-press drag of projects and areas in the menu, as the web app's
 * sidebar: rows are keyed `p:<id>` or `a:<id>`; on release the row under
 * the dragged one's centre is where it lands ([MenuDrag.onDrop] gets the
 * dragged key, the key it was dropped on and whether below its middle).
 */
@Stable
class MenuDrag(val onDrop: (dragged: String, over: String, below: Boolean) -> Unit) {
    private val bounds = HashMap<String, Rect>()
    var dragging: String? by mutableStateOf(null)
        private set
    var offset: Float by mutableFloatStateOf(0f)
        private set
    private var moved = 0f
    private var endedAt = 0L

    fun place(key: String, rect: Rect) {
        bounds[key] = rect
    }

    fun start(key: String) {
        dragging = key
        offset = 0f
        moved = 0f
    }

    fun drag(dy: Float) {
        offset += dy
        moved += abs(dy)
    }

    fun finish() {
        val key = dragging ?: return
        endedAt = android.os.SystemClock.uptimeMillis()
        val from = bounds[key]
        dragging = null
        if (from == null || moved <= 8f) return
        val y = from.center.y + offset
        val over = bounds.entries.firstOrNull { (k, r) -> k != key && y >= r.top && y < r.bottom } ?: return
        onDrop(key, over.key, y > over.value.center.y)
    }

    /** The click that the release of a long press also makes is not one. */
    fun swallowClick(): Boolean = dragging != null || android.os.SystemClock.uptimeMillis() - endedAt < 400
}

fun Modifier.menuDraggable(drag: MenuDrag, key: String, haptics: HapticFeedback): Modifier =
    this
        .onGloballyPositioned { drag.place(key, it.boundsInRoot()) }
        .zIndex(if (drag.dragging == key) 1f else 0f)
        .graphicsLayer {
            if (drag.dragging == key) {
                translationY = drag.offset
                shadowElevation = 8f
            }
        }
        .pointerInput(key) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    drag.start(key)
                },
                onDrag = { change, amount ->
                    change.consume()
                    drag.drag(amount.y)
                },
                // The row's click handler takes the release, so it may end as a cancel.
                onDragEnd = { drag.finish() },
                onDragCancel = { drag.finish() },
            )
        }
