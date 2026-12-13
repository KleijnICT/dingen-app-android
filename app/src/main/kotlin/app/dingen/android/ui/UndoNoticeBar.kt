package app.dingen.android.ui

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.dingen.android.R
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Type
import kotlinx.coroutines.delay

/**
 * The notice after an action on a selection (entities.md §11): "9 taken
 * afgevinkt · Ongedaan maken". It stays 8 s, counted only while the app is in
 * front and nobody holds it (a finger on it, or the focus in it), also when
 * the user goes to another list. It goes with Undo, the close button, a
 * swipe, when its time is up, or when a newer one replaces it.
 */
@Composable
fun UndoNoticeBar(onUndo: () -> Unit) {
    val notice by UndoNotices.notice.collectAsStateWithLifecycle()
    val current = notice ?: return
    key(current.id) { NoticeRow(current, onUndo) }
}

@Composable
private fun NoticeRow(notice: UndoNotice, onUndo: () -> Unit) {
    val colors = DingenTheme.colors
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val inFront = state.isAtLeast(Lifecycle.State.RESUMED)
    var pressed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val left = remember { longArrayOf(UndoNotices.SHOW_MS) }
    LaunchedEffect(inFront, pressed, focused) {
        if (!inFront || pressed || focused) return@LaunchedEffect
        val started = SystemClock.uptimeMillis()
        try {
            delay(left[0])
            UndoNotices.dismiss(notice.id)
        } finally {
            left[0] = (left[0] - (SystemClock.uptimeMillis() - started)).coerceAtLeast(0)
        }
    }
    val swipe = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue != SwipeToDismissBoxValue.Settled) UndoNotices.dismiss(notice.id)
    }
    val text = stringResource(
        when (notice.kind) {
            BulkKind.COMPLETED -> R.string.undo_completed
            BulkKind.CANCELED -> R.string.undo_canceled
            BulkKind.REOPENED -> R.string.undo_reopened
            BulkKind.DELETED -> R.string.undo_deleted
            BulkKind.MOVED -> R.string.undo_moved
            BulkKind.RESCHEDULED -> R.string.undo_rescheduled
        },
        notice.count,
    )
    SwipeToDismissBox(
        state = swipe,
        backgroundContent = {},
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pressed = true
                    waitForUpOrCancellation(PointerEventPass.Initial)
                    pressed = false
                }
            }
            .onFocusChanged { focused = it.hasFocus }
            .testTag("undo-notice"),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.fg,
            contentColor = colors.bg,
            shadowElevation = 6.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text,
                    style = Type.md,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = onUndo, modifier = Modifier.testTag("undo")) {
                    Text(stringResource(R.string.undo), color = colors.bg, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                IconButton(onClick = { UndoNotices.dismiss(notice.id) }, modifier = Modifier.testTag("undo-close")) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.undo_dismiss))
                }
            }
        }
    }
}
